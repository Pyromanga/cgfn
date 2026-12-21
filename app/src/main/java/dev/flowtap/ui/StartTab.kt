package dev.flowtap.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.engine.RunLog
import dev.flowtap.service.CaptureService
import dev.flowtap.service.FlowAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StartTab(requestProjection: () -> Unit, openHelp: () -> Unit) {
    val ctx = LocalContext.current
    var accOn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            accOn = FlowAccessibilityService.instance != null
            delay(1000)
        }
    }
    val projOn by CaptureService.active.collectAsState()
    val useProj by Store.useProjection.collectAsState()
    val scale by Store.uiScale.collectAsState()
    val speak by Store.speak.collectAsState()
    val vol by Store.volumeStart.collectAsState()
    val log by RunLog.lines.collectAsState()
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { Store.exportAll(it) } }
                .onSuccess { Toast.makeText(ctx, "Backup gespeichert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    TabColumn {
        ScreenTitle("FlowTap", "Tippe, erkenne, wiederhole. Ohne Root.")

        Panel(accent = if (accOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDot(accOn)
                Text(if (accOn) "Flyover ist bereit" else "Bedienungshilfe ist aus", style = MaterialTheme.typography.titleMedium)
            }
            if (accOn) {
                Text("Der FT-Punkt schwebt ueber deinem Bildschirm. Tippe ihn an, um das Menue zu oeffnen.", style = MaterialTheme.typography.bodyMedium)
                SoftButton("Flyover ein- oder ausblenden") { FlowAccessibilityService.instance?.overlay?.toggleVisible() }
            } else {
                Text(
                    "FlowTap braucht die Bedienungshilfe, um zu tippen und den Bildschirm zu lesen. Schalte \"FlowTap\" in den Einstellungen ein.",
                    style = MaterialTheme.typography.bodyMedium
                )
                BigButton("Einstellungen oeffnen") { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                Text(
                    "Schalter ausgegraut? In der App-Info oben rechts (drei Punkte) \"Eingeschraenkte Einstellungen zulassen\" waehlen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
                TextButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text("App-Info oeffnen") }
            }
        }

        Panel {
            Text("Bildschirm erfassen", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Ohne Dialog (ca. 3 Bilder/s)", !useProj) { Store.setProjection(false) }
                Chip("Schnell (MediaProjection)", useProj) { Store.setProjection(true) }
            }
            if (useProj) {
                Text(if (projOn) "Erfassung laeuft." else "Nicht gestartet. FlowTap nimmt dann automatisch den Bedienungshilfe-Screenshot, es ist keine Freigabe noetig.", style = MaterialTheme.typography.bodyMedium)
                SoftButton(if (projOn) "Erfassung stoppen" else "Erfassung starten") {
                    if (projOn) CaptureService.stop(ctx) else requestProjection()
                }
            } else {
                Text("Nutzt den Screenshot der Bedienungshilfe. Nichts weiter noetig.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }

        Panel {
            Text("Flyover & Bedienung", style = MaterialTheme.typography.titleMedium)
            Text("Groesse", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Normal" to 1.0f, "Gross" to 1.3f, "Sehr gross" to 1.6f).forEach { p ->
                    Chip(p.first, kotlin.math.abs(scale - p.second) < 0.15f) {
                        Store.setUiScale(p.second)
                        FlowAccessibilityService.instance?.overlay?.rebuild()
                    }
                }
            }
            SwitchRow("Sprachausgabe bei Start und Ende", speak) { Store.setSpeak(it) }
            SwitchRow("Beide Lautstaerke-Tasten starten/stoppen", vol) { Store.setVolumeStart(it) }
            Text(
                "Tipp: Fuege die Kachel \"FlowTap\" zu den Schnelleinstellungen hinzu. Dann geht Start/Stop ohne Flyover.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
        }

        Panel {
            Text("Sichern", style = MaterialTheme.typography.titleMedium)
            Text("Alle Flows, Bausteine und Bilder als eine ZIP-Datei.", style = MaterialTheme.typography.bodyMedium)
            SoftButton("Backup speichern") { backupLauncher.launch("flowtap-backup.zip") }
        }

        Panel {
            Text("Live-Vorschau", style = MaterialTheme.typography.titleMedium)
            Text("Zeigt waehrend des Laufs, was als Naechstes passiert: nummerierte Kreise mit Ring, Suchbereiche und Wellen beim Tippen.", style = MaterialTheme.typography.bodyMedium)
            val lm by Store.liveMode.collectAsState()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Aus", lm == 0) { Store.setLiveMode(0) }
                Chip("In den Pausen", lm == 1) { Store.setLiveMode(1) }
                Chip("Immer", lm == 2) { Store.setLiveMode(2) }
            }
            Text("\"Immer\" blendet sich fuer jeden Screenshot kurz aus, damit die Kreise die Erkennung nicht stoeren. Das kann flackern.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }

        ExplorePanel()

        RunsPanel()

        SelfTestPanel()

        Panel {
            Text("Fehler melden", style = MaterialTheme.typography.titleMedium)
            Text("Kopiert Version, Handy, Einstellungen und das Protokoll. Fuege es in den Chat ein, dann sehe ich, was passiert ist.", style = MaterialTheme.typography.bodyMedium)
            SoftButton("Diagnose kopieren") {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val ver = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
                val txt = buildString {
                    appendLine("FlowTap $ver, ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    appendLine("Bedienungshilfe: ${if (accOn) "an" else "aus"}, Erfassung: ${if (useProj) "MediaProjection ($projOn)" else "Screenshot"}, Flyover-Groesse: $scale")
                    appendLine("Flows: ${Store.scripts.value.size}, Bilder: ${Store.listTemplates().size}, Analysen: ${Store.analyses.value.size}")
                    appendLine("--- Protokoll ---")
                    appendLine(log.takeLast(40).joinToString("\n"))
                }
                cm.setPrimaryClip(android.content.ClipData.newPlainText("FlowTap Diagnose", txt))
                Toast.makeText(ctx, "Diagnose kopiert", Toast.LENGTH_SHORT).show()
            }
        }

        Panel(onClick = openHelp) {
            Text("Neu hier?", style = MaterialTheme.typography.titleMedium)
            Text("Im Tab Hilfe wird jeder Knopf erklaert, mit Beispielen zum Nachbauen.", style = MaterialTheme.typography.bodyMedium)
        }

        if (log.isNotEmpty()) {
            SectionTitle("Protokoll") { TextButton(onClick = { RunLog.clear() }) { Text("Leeren") } }
            Panel { Text(log.takeLast(25).joinToString("\n"), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(value, onChange)
    }
}

@Composable
fun TabColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

@Composable
private fun SelfTestPanel() {
    var results by remember { mutableStateOf<List<dev.flowtap.engine.SelfTest.Result>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Panel {
        Text("Selbsttest Bilderkennung", style = MaterialTheme.typography.titleMedium)
        Text(
            "Prueft mit erfundenen Bildschirmen, ob die Selbstheilung Buttons findet, die verschoben, groesser, kleiner oder anders gefaerbt sind, und ob sie falsche Buttons ablehnt.",
            style = MaterialTheme.typography.bodyMedium
        )
        SoftButton(if (busy) "Laeuft ..." else "Test starten") {
            if (!busy) {
                busy = true
                scope.launch {
                    results = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { dev.flowtap.engine.SelfTest.run() }
                    busy = false
                }
            }
        }
        results?.let { list ->
            val good = list.count { it.ok }
            Text("$good von ${list.size} bestanden", style = MaterialTheme.typography.titleSmall,
                color = if (good == list.size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            list.forEach { r ->
                Text((if (r.ok) "✓ " else "✗ ") + r.name + " (" + r.expect + "): " + r.detail, style = MaterialTheme.typography.bodySmall,
                    color = if (r.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun RunsPanel() {
    val ctx = LocalContext.current
    val running by dev.flowtap.service.Runner.running.collectAsState()
    val runs = remember(running) { dev.flowtap.engine.RunRecorder.list().take(5) }
    Panel {
        Text("Letzte Laeufe", style = MaterialTheme.typography.titleMedium)
        if (runs.isNotEmpty()) SoftButton("Letzten Lauf als ZIP teilen") { dev.flowtap.engine.RunRecorder.shareLatestZip(ctx) }
        if (runs.isEmpty()) Text("Noch keiner. Nach jedem Lauf liegt hier ein Protokoll mit Zeitachse und Bildern der Fehlerstellen.", style = MaterialTheme.typography.bodyMedium)
        runs.forEach { r ->
            val ok = r.result.startsWith("Fertig") || r.result.startsWith("Beendet")
            Text(
                r.title.ifBlank { "Flow" } + "  " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(r.at)),
                style = MaterialTheme.typography.titleSmall
            )
            Text(r.result.take(90).ifBlank { "-" }, style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("Teilen (Text)") { dev.flowtap.engine.RunRecorder.share(ctx, r.id, false) }
                SoftButton("Mit Bildern") { dev.flowtap.engine.RunRecorder.share(ctx, r.id, true) }
            }
        }
    }
}

@Composable
private fun ExplorePanel() {
    val ctx = LocalContext.current
    val running by dev.flowtap.engine.Explorer.running.collectAsState()
    val items = remember(running) { dev.flowtap.engine.Explorer.list(ctx).take(3) }
    Panel(accent = MaterialTheme.colorScheme.tertiary) {
        Text("Erkunden", style = MaterialTheme.typography.titleMedium)
        Text(
            "FlowTap tippt sich selbst durch die Menues deines Spiels, zeigt vorher, was es antippt, und fragt dich nur, wenn es nicht weiterkommt. " +
                "Starten: Spiel oeffnen > FT-Punkt > 🧭 Erkunden. Danach hier das ZIP teilen.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (running) SoftButton("Erkundung stoppen") { dev.flowtap.engine.Explorer.halt() }
        items.forEach { e ->
            Text(
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(e.at)) + "  " + e.summary,
                style = MaterialTheme.typography.titleSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("ZIP teilen") { dev.flowtap.engine.Explorer.share(ctx, e.id) }
                SoftButton("Report kopieren") {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Erkundung", dev.flowtap.engine.Explorer.report(ctx, e.id)))
                    Toast.makeText(ctx, "Report kopiert", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
