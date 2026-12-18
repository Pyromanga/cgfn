package dev.flowtap.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import dev.flowtap.model.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.asImageBitmap
import dev.flowtap.service.CaptureService
import dev.flowtap.service.FlowAccessibilityService
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(onEdit: (String) -> Unit, requestProjection: () -> Unit) {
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
    val scripts by Store.scripts.collectAsState()
    val current by Store.currentScriptId.collectAsState()
    val log by RunLog.lines.collectAsState()

    var exportId by remember { mutableStateOf("") }
    var deleteId by remember { mutableStateOf("") }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { Store.exportAll(it) } }
                .onSuccess { Toast.makeText(ctx, "Backup gespeichert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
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
                .onSuccess { Toast.makeText(ctx, "$it Script(s) importiert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("FlowTap", style = MaterialTheme.typography.headlineMedium)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("1. Bedienungshilfe (Tippen + Flyover)", style = MaterialTheme.typography.titleMedium)
                Text(if (accOn) "Aktiv - das Flyover schwebt ueber dem Bildschirm." else "Noch nicht aktiv.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Einstellungen") }
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                    }) { Text("App-Info") }
                }
                Text(
                    "Ausgegraut? In der App-Info oben rechts (drei Punkte) \"Eingeschraenkte Einstellungen zulassen\" waehlen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
                if (accOn) {
                    OutlinedButton(onClick = { FlowAccessibilityService.instance?.overlay?.toggleVisible() }) { Text("Flyover ein-/ausblenden") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("2. Bildschirm erfassen", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Ohne Dialog (Android 11+, ~3 FPS)", !useProj) { Store.setProjection(false) }
                    Chip("Schnell (MediaProjection)", useProj) { Store.setProjection(true) }
                }
                if (useProj) {
                    Text(if (projOn) "Erfassung laeuft." else "Erfassung nicht gestartet.")
                    Button(onClick = { if (projOn) CaptureService.stop(ctx) else requestProjection() }) {
                        Text(if (projOn) "Erfassung stoppen" else "Erfassung starten")
                    }
                } else {
                    Text("Nutzt den Screenshot der Bedienungshilfe. Nichts weiter noetig.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val scale by Store.uiScale.collectAsState()
        val speak by Store.speak.collectAsState()
        val vol by Store.volumeStart.collectAsState()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("3. Bedienung", style = MaterialTheme.typography.titleMedium)
                Text("Groesse des Flyovers")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Normal" to 1.0f, "Gross" to 1.3f, "Sehr gross" to 1.6f).forEach { p ->
                        Chip(p.first, kotlin.math.abs(scale - p.second) < 0.15f) {
                            Store.setUiScale(p.second)
                            FlowAccessibilityService.instance?.overlay?.rebuild()
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(speak, { Store.setSpeak(it) }); Text("Sprachausgabe (Start/Ende)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(vol, { Store.setVolumeStart(it) }); Text("Beide Lautstaerke-Tasten = Start/Stop (Stop geht immer)")
                }
                Text(
                    "Tipp: Fuege die Kachel \"FlowTap\" zu den Schnelleinstellungen hinzu - Start/Stop ohne Flyover.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
                OutlinedButton(onClick = { backupLauncher.launch("flowtap-backup.zip") }) { Text("Backup aller Scripts + Bilder") }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Scripts", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Import") }
            Button(onClick = {
                val s = Script(name = "Script ${scripts.count { !it.module } + 1}")
                Store.save(s); Store.setCurrent(s.id); onEdit(s.id)
            }) { Text("+ Neu") }
            OutlinedButton(onClick = {
                val s = Script(name = "Baustein ${scripts.count { it.module } + 1}", module = true)
                Store.save(s); Store.setCurrent(s.id); onEdit(s.id)
            }) { Text("+ 🧩") }
        }
        if (scripts.isEmpty()) Text("Noch nichts da. Erstelle ein Script oder nimm eins im Flyover auf (\"Rec\").")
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
        val exp: (Script) -> Unit = { s -> exportId = s.id; exportLauncher.launch(s.name.ifBlank { "script" } + ".flowtap.zip") }
        scripts.filter { !it.module }.forEach { s -> ScriptCard(s, s.id == current, onEdit, { exp(s) }, { deleteId = s.id }) }
        if (scripts.any { it.module }) {
            Text("🧩 Bausteine", style = MaterialTheme.typography.titleLarge)
            Text("Wiederverwendbare Teil-Flows. In jedem Script per \"+ Schritt\" einfuegbar.", style = MaterialTheme.typography.bodySmall)
            scripts.filter { it.module }.forEach { s -> ScriptCard(s, s.id == current, onEdit, { exp(s) }, { deleteId = s.id }) }
        }

        ImageLibrary(scripts)

        if (log.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Log", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { RunLog.clear() }) { Text("Leeren") }
            }
            Text(log.takeLast(25).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
        }
    }

    if (deleteId.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteId = "" },
            title = { Text("Script loeschen?") },
            text = { Text(Store.get(deleteId)?.name ?: "") },
            confirmButton = { TextButton(onClick = { Store.delete(deleteId); deleteId = "" }) { Text("Loeschen") } },
            dismissButton = { TextButton(onClick = { deleteId = "" }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun ImageLibrary(scripts: List<Script>) {
    var open by remember { mutableStateOf(false) }
    var ids by remember(open, scripts) { mutableStateOf(Store.listTemplates()) }
    var cropId by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableStateOf(0) }
    val used = remember(scripts) { scripts.flatMap { s -> s.allConds().flatMap { it.templateIds() } }.groupingBy { it }.eachCount() }
    ImageCropHost(cropId) { cropId = null; rev++ }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(
                (if (open) "▾ " else "▸ ") + "Bilder (${ids.size})",
                Modifier.fillMaxWidth().clickable { open = !open },
                style = MaterialTheme.typography.titleMedium
            )
            if (open) {
                if (ids.isEmpty()) Text("Noch keine Bilder.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    key(rev) { ids.forEach { id ->
                        val n = used[id] ?: 0
                        Column(Modifier.padding(4.dp)) {
                            Store.template(id)?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp).clickable { cropId = id }) }
                            TextButton(onClick = { cropId = id }) { Text("✂ Zuschneiden") }
                            Text(if (n == 0) "unbenutzt" else "${n}x genutzt", style = MaterialTheme.typography.bodySmall)
                            if (n == 0) TextButton(onClick = { Store.deleteTemplate(id); ids = Store.listTemplates() }) { Text("Loeschen") }
                        }
                    } }
                }
            }
        }
    }
}

@Composable
private fun ImageCropHost(cropId: String?, onClose: () -> Unit) {
    if (cropId != null) ImageCropDialog(cropId, onClose)
}

@Composable
private fun ScriptCard(s: Script, isCurrent: Boolean, onEdit: (String) -> Unit, onExport: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text((if (s.module) "🧩 " else "") + s.name + if (isCurrent) "  (aktiv im Flyover)" else "", style = MaterialTheme.typography.titleMedium)
            if (s.description.isNotEmpty()) Text(s.description, style = MaterialTheme.typography.bodySmall)
            val runs = Store.runs(s.id)
            if (runs > 0) Text("Laeufe: $runs, Gesamtzeit ${Store.runMs(s.id) / 60000} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            Text(
                "${s.steps.size} Schritte, ${s.watchers.size} Watcher" + if (s.targetPackage.isNotEmpty()) " - ${s.targetPackage}" else "",
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onEdit(s.id) }) { Text("Bearbeiten") }
                TextButton(onClick = { Store.setCurrent(s.id) }) { Text("Waehlen") }
                TextButton(onClick = { Store.duplicate(s.id) }) { Text("Kopie") }
                TextButton(onClick = onExport) { Text("Export") }
                TextButton(onClick = onDelete) { Text("Loeschen") }
            }
        }
    }
}
