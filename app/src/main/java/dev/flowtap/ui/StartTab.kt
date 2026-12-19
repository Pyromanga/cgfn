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
                Text(if (projOn) "Erfassung laeuft." else "Erfassung noch nicht gestartet.", style = MaterialTheme.typography.bodyMedium)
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
