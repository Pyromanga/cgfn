package dev.flowtap.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.model.*

@Composable
fun FlowsTab(onEdit: (String) -> Unit, onPasteAi: () -> Unit) {
    val ctx = LocalContext.current
    val scripts by Store.scripts.collectAsState()
    val current by Store.currentScriptId.collectAsState()
    var exportId by remember { mutableStateOf("") }
    var deleteId by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val s = Store.get(exportId)
        if (uri != null && s != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { Store.export(s, it) } }
                .onSuccess { Toast.makeText(ctx, "Exportiert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openInputStream(uri)?.use { Store.import(it) } ?: 0 }
                .onSuccess { Toast.makeText(ctx, "$it Flow(s) importiert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val exp: (Script) -> Unit = { s -> exportId = s.id; exportLauncher.launch(s.name.ifBlank { "flow" } + ".flowtap.zip") }

    TabColumn {
        ScreenTitle("Flows", "Deine Ablaeufe und wiederverwendbare Bausteine.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton("Neuer Flow", Modifier.weight(1f)) {
                val s = Script(name = "Flow ${scripts.count { !it.module } + 1}")
                Store.save(s); Store.setCurrent(s.id); onEdit(s.id)
            }
            SoftButton("🧩 Baustein", Modifier.weight(1f)) {
                val s = Script(name = "Baustein ${scripts.count { it.module } + 1}", module = true)
                Store.save(s); Store.setCurrent(s.id); onEdit(s.id)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SoftButton("Importieren", Modifier.weight(1f)) { importLauncher.launch(arrayOf("*/*")) }
            SoftButton("KI-Antwort einfuegen", Modifier.weight(1f), onPasteAi)
        }

        if (scripts.isEmpty()) {
            Panel {
                Text("Noch nichts da", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Lege einen Flow an, nimm einen im Flyover mit Rec auf oder starte mit der Vorlage \"App starten + Login\".",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        TextButton(onClick = {
            val login = Script(
                name = "Login", module = true, description = "Wartet auf den Login-Button und tippt ihn",
                steps = listOf(Step(type = StepType.TAP_IMAGE, cond = Cond(type = CondType.IMAGE), timeoutMs = 20000, ms = 1500))
            )
            val flow = Script(
                name = "App starten + Login",
                steps = listOf(
                    Step(type = StepType.LAUNCH_APP, ms = 5000),
                    Step(type = StepType.CALL, text = login.id, ms = 500),
                    Step(type = StepType.LOG, text = "Login erledigt")
                )
            )
            Store.save(login); Store.save(flow); Store.setCurrent(flow.id)
            Toast.makeText(ctx, "Tippe auf \"App starten\" und waehle die App. Im Baustein \"Login\" nimmst du das Bild unter \"Direkt im Spiel neu waehlen\" auf.", Toast.LENGTH_LONG).show()
            onEdit(flow.id)
        }) { Text("Vorlage: App starten + Login anlegen") }

        var tplOpen by remember { mutableStateOf(false) }
        TextButton(onClick = { tplOpen = !tplOpen }) { Text(if (tplOpen) "Spiele-Vorlagen ausblenden" else "Spiele-Vorlagen anzeigen") }
        if (tplOpen) dev.flowtap.data.Templates.all.forEach { t ->
            Panel {
                Text(t.title, style = MaterialTheme.typography.titleMedium)
                Text(t.info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SoftButton("Vorlage anlegen") {
                    val s = dev.flowtap.data.Templates.create(t)
                    if (s != null) onEdit(s.id) else Toast.makeText(ctx, "Vorlage konnte nicht angelegt werden", Toast.LENGTH_LONG).show()
                }
            }
        }

        scripts.filter { !it.module }.forEach { s -> ScriptCard(ctx, s, s.id == current, onEdit, { exp(s) }, { deleteId = s.id }) }
        if (scripts.any { it.module }) {
            SectionTitle("🧩 Bausteine")
            Text("Teil-Flows, die du in jedem Flow per \"Schritt hinzufuegen\" einsetzen kannst.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            scripts.filter { it.module }.forEach { s -> ScriptCard(ctx, s, s.id == current, onEdit, { exp(s) }, { deleteId = s.id }) }
        }
    }

    if (deleteId.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteId = "" },
            title = { Text("Flow loeschen?") },
            text = { Text(Store.get(deleteId)?.name ?: "") },
            confirmButton = { TextButton(onClick = { Store.delete(deleteId); deleteId = "" }) { Text("Loeschen") } },
            dismissButton = { TextButton(onClick = { deleteId = "" }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun ScriptCard(ctx: android.content.Context, s: Script, isCurrent: Boolean, onEdit: (String) -> Unit, onExport: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Panel(accent = if (isCurrent) MaterialTheme.colorScheme.primary else null, onClick = { onEdit(s.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text((if (s.module) "🧩 " else "") + s.name, style = MaterialTheme.typography.titleMedium)
                if (s.description.isNotEmpty()) Text(s.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Im Flyover waehlen") }, onClick = { menu = false; Store.setCurrent(s.id) })
                    DropdownMenuItem(text = { Text("Kopie anlegen") }, onClick = { menu = false; Store.duplicate(s.id) })
                    DropdownMenuItem(text = { Text("Als Text fuer KI kopieren") }, onClick = {
                        menu = false
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("FlowTap Flow", dev.flowtap.engine.AiExport.flowPrompt(s)))
                        Toast.makeText(ctx, "Kopiert. Ersetze \"(hier eintragen)\" durch deinen Wunsch.", Toast.LENGTH_LONG).show()
                    })
                    DropdownMenuItem(text = { Text("Exportieren") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Loeschen") }, onClick = { menu = false; onDelete() })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("${s.steps.size} Schritte")
            if (s.watchers.isNotEmpty()) Pill("${s.watchers.size} Watcher", MaterialTheme.colorScheme.tertiary)
            if (isCurrent) Pill("im Flyover", MaterialTheme.colorScheme.primary)
            val runs = Store.runs(s.id)
            if (runs > 0) Pill("$runs Laeufe, ${Store.runMs(s.id) / 60000} min", MaterialTheme.colorScheme.secondary)
        }
        if (s.targetPackage.isNotEmpty()) Text(s.targetPackage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}
