package dev.flowtap.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.model.*

@Composable
fun EditorScreen(id: String, onBack: () -> Unit) {
    val scripts by Store.scripts.collectAsState()
    val script = scripts.firstOrNull { it.id == id }
    if (script == null) {
        Column(Modifier.padding(16.dp)) { Text("Script nicht gefunden."); Button(onClick = onBack) { Text("Zurueck") } }
        return
    }
    var tab by remember { mutableStateOf(0) }
    val history = remember(id) { mutableStateListOf<Script>() }
    val upd: (Script) -> Unit = { n ->
        if (n.steps != script.steps || n.watchers != script.watchers) {
            history.add(script)
            if (history.size > 30) history.removeAt(0)
        }
        Store.save(n)
    }
    var name by remember(id) { mutableStateOf(script.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("\"${script.name}\" loeschen?") },
            text = { Text("Das Script wird entfernt. Bilder bleiben in der Bilder-Verwaltung erhalten.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; Store.delete(id); onBack() }) { Text("Loeschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } }
        )
    }

    CompositionLocalProvider(LocalScriptId provides id) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←") }
            TextButton(onClick = { Store.save(history.removeAt(history.lastIndex)) }, enabled = history.isNotEmpty()) { Text("↶") }
            TextButton(onClick = { confirmDelete = true }) { Text("🗑") }
            OutlinedTextField(
                name, { name = it; upd(script.copy(name = it)) }, singleLine = true,
                label = { Text("Name") }, modifier = Modifier.weight(1f)
            )
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Schritte") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Watcher") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Optionen") })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
            when (tab) {
                0 -> {
                    if (script.steps.isEmpty()) {
                        Text(
                            "Tipp: Im Flyover (schwebender FT-Punkt) im Spiel Schritte aufnehmen - hier feinjustieren.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                        )
                    }
                    StepList(script.steps) { upd(script.copy(steps = it)) }
                }
                1 -> WatcherTab(script, upd)
                else -> OptionsTab(script, upd)
            }
        }
    }
    }
}

@Composable
private fun WatcherTab(script: Script, upd: (Script) -> Unit) {
    Text(
        "Watcher sind Hintergrund-Regeln: Sie werden waehrend des Laufs regelmaessig geprueft (z.B. \"Wenn Werbe-X sichtbar -> tippen\").",
        style = MaterialTheme.typography.bodySmall
    )
    script.watchers.forEachIndexed { i, w ->
        fun set(n: Watcher) = upd(script.copy(watchers = script.watchers.toMutableList().also { it[i] = n }))
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(w.enabled, { set(w.copy(enabled = it)) })
                    TextF("Name", w.name, { set(w.copy(name = it)) }, Modifier.weight(1f))
                    Mini("✕") { upd(script.copy(watchers = script.watchers.filterIndexed { k, _ -> k != i })) }
                }
                Text("Wenn:", style = MaterialTheme.typography.labelLarge)
                CondEditor(w.cond, { set(w.copy(cond = it)) })
                val sid = LocalScriptId.current
                val opts = condOpts(w.cond)
                if (opts.isNotEmpty()) RepickRow(sid, w.id, "Watcher " + w.name, opts) {}
                NumField("Pause nach Ausloesen (ms)", w.cooldownMs, { set(w.copy(cooldownMs = it)) }, Modifier.fillMaxWidth())
                Text("Dann:", style = MaterialTheme.typography.labelLarge)
                StepList(w.steps) { set(w.copy(steps = it)) }
            }
        }
    }
    OutlinedButton(onClick = { upd(script.copy(watchers = script.watchers + Watcher())) }) { Text("+ Watcher") }
}

@Composable
private fun OptionsTab(script: Script, upd: (Script) -> Unit) {
    var appPick by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Baustein", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(script.module, { upd(script.copy(module = it)) })
            Text("Als wiederverwendbaren Baustein markieren")
        }
        TextF("Beschreibung (z.B. \"Inventar oeffnen\")", script.description, { upd(script.copy(description = it)) }, Modifier.fillMaxWidth())
        Text("Humanizer", style = MaterialTheme.typography.titleMedium)
        NumField("Tap-Versatz zufaellig +/- Pixel", script.jitterPx.toLong(), { upd(script.copy(jitterPx = it.toInt().coerceIn(0, 100))) }, Modifier.fillMaxWidth())
        NumField("Zeit-Jitter +/- Prozent", script.timingJitterPct.toLong(), { upd(script.copy(timingJitterPct = it.toInt().coerceIn(0, 100))) }, Modifier.fillMaxWidth())
        Text("Erkennung & Limits", style = MaterialTheme.typography.titleMedium)
        NumField("Such-Intervall (ms)", script.pollMs, { upd(script.copy(pollMs = it.coerceAtLeast(50))) }, Modifier.fillMaxWidth())
        NumField("Max. Laufzeit in Sekunden (0 = unbegrenzt)", script.maxRuntimeSec.toLong(), { upd(script.copy(maxRuntimeSec = it.toInt().coerceAtLeast(0))) }, Modifier.fillMaxWidth())
        Text("Haengt-Erkennung", style = MaterialTheme.typography.titleMedium)
        Text("Aendert sich der Bildschirm so lange nicht, wird der gewaehlte Baustein ausgefuehrt (oder das Script gestoppt). 0 = aus.", style = MaterialTheme.typography.bodySmall)
        NumField("Sekunden ohne Bildaenderung", script.stuckSec.toLong(), { upd(script.copy(stuckSec = it.toInt().coerceAtLeast(0))) }, Modifier.fillMaxWidth())
        val mods = Store.scripts.collectAsState().value.filter { it.module && it.id != script.id }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Nur stoppen", script.stuckModule.isEmpty()) { upd(script.copy(stuckModule = "")) }
            mods.forEach { m -> Chip("🧩 " + m.name, script.stuckModule == m.id) { upd(script.copy(stuckModule = m.id)) } }
        }
        Text("Auto-Auswahl", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(script.selfHeal, { upd(script.copy(selfHeal = it)) }); Text("Selbstheilung (Bild nicht gefunden: andere Position, Groesse, Farbe probieren)")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(script.autoStart, { upd(script.copy(autoStart = it)) })
            Text("Automatisch starten, wenn die App oeffnet (5 s Vorlauf)")
        }
        Text("Ist hier eine App eingetragen, waehlt das Flyover dieses Script automatisch, sobald die App im Vordergrund ist.", style = MaterialTheme.typography.bodySmall)
        key(script.targetPackage) { TextF("Paketname der App", script.targetPackage, { upd(script.copy(targetPackage = it)) }, Modifier.fillMaxWidth()) }
        TextButton(onClick = { appPick = true }) { Text("Aus App-Liste waehlen") }
    }
    if (appPick) AppPickerDialog({ upd(script.copy(targetPackage = it)); appPick = false }, { appPick = false })
}
