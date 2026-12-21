package dev.flowtap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.engine.Explorer
import dev.flowtap.service.Runner

/**
 * Bestaetigen statt Basteln: Die Erkundung liefert Bilder von Elementen, die etwas bewirkt haben.
 * Der Mensch sagt nur "Ja, das ist X" - dann entsteht Bild + Baustein. Danach: testen, "funktioniert" oder nicht.
 */
@Composable
fun SuggestionsList() {
    val ctx = LocalContext.current
    val runs = remember { Explorer.list(ctx) }
    val run = runs.firstOrNull()?.id
    if (run == null) {
        Column(Modifier.padding(16.dp)) {
            Panel {
                Text("Noch keine Vorschlaege", style = MaterialTheme.typography.titleMedium)
                Text("Starte im Spiel \"🔍 HUD erfassen\" (findet alle Knoepfe und Anzeigen ohne zu tippen) oder \"🧭 Erkunden\". Du sagst nur: Knopf, Anzeige oder Nein.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }
    val sugs = remember(run) { Explorer.suggestions(ctx, run) }
    val dec = remember(run) { mutableStateMapOf<String, String>().apply { putAll(Explorer.decisions(ctx, run)) } }
        val open = sugs.filter { dec[it.id] == null || dec[it.id]!!.startsWith("ja:") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Letzte Erkundung: ${open.size} Vorschlaege. Knopf, nur Anzeige (z.B. Leben) oder Muell?", style = MaterialTheme.typography.bodyMedium) }
        items(open, key = { it.id }) { s ->
            var name by remember(s.id) { mutableStateOf(s.name) }
            val state = dec[s.id]
            val mid = state?.takeIf { it.startsWith("ja:") }?.removePrefix("ja:")
            Panel(accent = if (mid != null) MaterialTheme.colorScheme.primary else null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Explorer.suggestionImage(ctx, run, s.id)?.let { Image(it.asImageBitmap(), null, Modifier.size(84.dp), contentScale = ContentScale.Fit) }
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text(if (s.kind == "hud") "Gefunden im HUD-Scan" else "Fuehrt von ${s.from} zu ${s.to}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (state == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton("Ja, Knopf") {
                            val id = Explorer.accept(ctx, run, s, name.ifBlank { s.name })
                            if (id != null) { Explorer.decide(ctx, run, s.id, "ja:$id"); dec[s.id] = "ja:$id" }
                        }
                        SoftButton("Nur Anzeige") {
                            val id = Explorer.accept(ctx, run, s, name.ifBlank { s.name }, display = true)
                            if (id != null) { Explorer.decide(ctx, run, s.id, "ja:$id"); dec[s.id] = "ja:$id" }
                        }
                        SoftButton("Nein") { Explorer.decide(ctx, run, s.id, "nein"); dec[s.id] = "nein" }
                    }
                } else if (mid != null) {
                    Text("Baustein angelegt (Flows > Bausteine). Teste ihn: Spiel im Vordergrund, dann Test.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftButton("▶ Testen (3 s)") { Store.get(mid)?.let { Runner.start(it, null, 3000) } }
                        SoftButton("👍 funktioniert") {
                            Store.get(mid)?.let { Store.save(it.copy(description = it.description.replace("Noch nicht bestaetigt.", "✔ Bestaetigt."))) }
                            Explorer.decide(ctx, run, s.id, "bestaetigt"); dec[s.id] = "bestaetigt"
                        }
                        SoftButton("👎") { Store.get(mid)?.let { Store.delete(it.id) }; Explorer.decide(ctx, run, s.id, "nein"); dec[s.id] = "nein" }
                    }
                }
            }
        }
    }
}
