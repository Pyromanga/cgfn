package dev.flowtap.ui

import androidx.compose.foundation.background
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.model.*
import dev.flowtap.service.PendingKind
import dev.flowtap.service.Runner

@Composable
private fun PostDelay(s: Step, onChange: (Step) -> Unit, label: String = "Danach warten (ms)") {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        NumField(label, s.ms, { onChange(s.copy(ms = it)) }, Modifier.weight(1f))
        NumField("+ zufaellig bis", s.randMs, { onChange(s.copy(randMs = it)) }, Modifier.weight(1f))
    }
}

@Composable
private fun PosFields(xl: String, yl: String, x: Float, y: Float, onX: (Float) -> Unit, onY: (Float) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PctField(xl, x, onX, Modifier.weight(1f))
        PctField(yl, y, onY, Modifier.weight(1f))
    }
}

@Composable
private fun TimeoutFields(s: Step, onChange: (Step) -> Unit) {
    NumField("Max. Suchzeit (ms, 0 = nur einmal pruefen)", s.timeoutMs, { onChange(s.copy(timeoutMs = it)) }, Modifier.fillMaxWidth())
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(s.stopOnTimeout, { onChange(s.copy(stopOnTimeout = it)) })
        Text("Script beenden, wenn nichts gefunden")
    }
}

fun condOpts(c: Cond): List<Pair<String, PendingKind>> = when (c.type) {
    CondType.IMAGE -> listOf("Bild neu aufnehmen" to PendingKind.NEWIMAGE, "Suchbereich neu ziehen" to PendingKind.AREA)
    CondType.TEXT -> listOf("Text-Bereich neu ziehen" to PendingKind.AREA)
    CondType.PIXEL -> listOf("Pixel-Punkt neu waehlen" to PendingKind.PIXEL)
    else -> emptyList()
}

@Composable
private fun RepickSection(s: Step, save: () -> Unit) {
    val sid = LocalScriptId.current
    val opts: List<Pair<String, PendingKind>> = when (s.type) {
        StepType.TAP, StepType.LONG_PRESS, StepType.PINCH -> listOf("Punkt neu setzen" to PendingKind.POINT)
        StepType.COMBO -> listOf("Halte-Punkt neu setzen" to PendingKind.POINT)
        StepType.SWIPE -> listOf("Wisch-Linie neu ziehen" to PendingKind.SWIPE)
        StepType.OCR_TO_VAR, StepType.SNAP_TEXT -> listOf("Bereich neu ziehen" to PendingKind.AREA)
        StepType.TAP_NEW -> listOf("Aufheben-Knopf neu setzen" to PendingKind.POINT, "Bereich neu ziehen" to PendingKind.AREA)
        StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE -> condOpts(s.cond)
        else -> emptyList()
    }
    if (opts.isNotEmpty() && sid.isNotEmpty()) RepickRow(sid, s.id, s.describe(), opts, save)
}

@Composable
private fun TestSection(s: Step, save: () -> Unit) {
    val sid = LocalScriptId.current
    val ctx = LocalContext.current
    if (sid.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Testen (3 s Vorlauf - danach schnell ins Spiel wechseln):", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("▶ Nur dieser Schritt", false) {
                save()
                Store.get(sid)?.let { Runner.start(it, listOf(s), delayMs = 3000) }
                Toast.makeText(ctx, "Start in 3 s - wechsle ins Spiel", Toast.LENGTH_LONG).show()
            }
            if (Store.get(sid)?.steps?.any { it.id == s.id } == true) {
                Chip("▶ Ab hier bis Ende", false) {
                    save()
                    Store.get(sid)?.let { sc ->
                        val i = sc.steps.indexOfFirst { it.id == s.id }
                        if (i >= 0) Runner.start(sc, sc.steps.drop(i), delayMs = 3000)
                    }
                    Toast.makeText(ctx, "Start in 3 s - wechsle ins Spiel", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
fun StepEditDialog(step: Step, onSave: (Step) -> Unit, onDismiss: () -> Unit) {
    var s by remember { mutableStateOf(step) }
    var appPick by remember { mutableStateOf(false) }
    val upd: (Step) -> Unit = { s = it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.type.label) },
        confirmButton = { TextButton(onClick = { onSave(s) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (s.type) {
                    StepType.TAP -> {
                        PosFields("X %", "Y %", s.x, s.y, { upd(s.copy(x = it)) }, { upd(s.copy(y = it)) })
                        PostDelay(s, upd)
                    }
                    StepType.COMBO -> {
                        PosFields("Halten X % (-1 = nicht halten)", "Halten Y %", s.x, s.y, { upd(s.copy(x = it)) }, { upd(s.copy(y = it)) })
                        PosFields("Tippen X %", "Tippen Y %", s.x2, s.y2, { upd(s.copy(x2 = it)) }, { upd(s.copy(y2 = it)) })
                        NumField("Dauer gesamt (ms)", s.holdMs, { upd(s.copy(holdMs = it)) }, Modifier.fillMaxWidth())
                        NumField("Anzahl Tipps", s.count.toLong(), { upd(s.copy(count = it.toInt().coerceIn(1, 19))) }, Modifier.fillMaxWidth())
                        PostDelay(s, upd)
                    }
                    StepType.LONG_PRESS -> {
                        PosFields("X %", "Y %", s.x, s.y, { upd(s.copy(x = it)) }, { upd(s.copy(y = it)) })
                        NumField("Haltedauer (ms)", s.holdMs, { upd(s.copy(holdMs = it)) }, Modifier.fillMaxWidth())
                        PostDelay(s, upd)
                    }
                    StepType.SWIPE -> {
                        PosFields("Start X %", "Start Y %", s.x, s.y, { upd(s.copy(x = it)) }, { upd(s.copy(y = it)) })
                        PosFields("Ende X %", "Ende Y %", s.x2, s.y2, { upd(s.copy(x2 = it)) }, { upd(s.copy(y2 = it)) })
                        NumField("Dauer (ms)", s.holdMs, { upd(s.copy(holdMs = it)) }, Modifier.fillMaxWidth())
                        PostDelay(s, upd)
                    }
                    StepType.TAP_IMAGE -> {
                        CondEditor(s.cond, { upd(s.copy(cond = it)) }, allowed = listOf(CondType.IMAGE, CondType.TEXT, CondType.NODE, CondType.PIXEL))
                        TimeoutFields(s, upd)
                        PostDelay(s, upd)
                    }
                    StepType.WAIT_COND -> {
                        CondEditor(s.cond, { upd(s.copy(cond = it)) })
                        TimeoutFields(s, upd)
                        PostDelay(s, upd)
                    }
                    StepType.WAIT -> PostDelay(s, upd, "Dauer (ms)")
                    StepType.IF -> CondEditor(s.cond, { upd(s.copy(cond = it)) })
                    StepType.WHILE -> {
                        CondEditor(s.cond, { upd(s.copy(cond = it)) })
                        NumField("Pause zwischen Durchlaeufen (ms)", s.pauseMs, { upd(s.copy(pauseMs = it)) }, Modifier.fillMaxWidth())
                        NumField("Zufaellig dazu bis (ms)", s.pauseRandMs, { upd(s.copy(pauseRandMs = it)) }, Modifier.fillMaxWidth())
                    }
                    StepType.LOOP -> {
                        NumField("Anzahl (0 = endlos)", s.count.toLong(), { upd(s.copy(count = it.toInt())) }, Modifier.fillMaxWidth())
                        NumField("Pause zwischen Durchlaeufen (ms)", s.pauseMs, { upd(s.copy(pauseMs = it)) }, Modifier.fillMaxWidth())
                        NumField("Zufaellig dazu bis (ms)", s.pauseRandMs, { upd(s.copy(pauseRandMs = it)) }, Modifier.fillMaxWidth())
                        Text("Beispiel: 50 Durchlaeufe, 3000 ms Pause, bis 1000 ms zufaellig = 3 bis 4 s zwischen den Runden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    StepType.SET_VAR, StepType.ADD_VAR -> {
                        TextF("Variablenname", s.name, { upd(s.copy(name = it)) }, Modifier.fillMaxWidth())
                        NumField("Wert", s.value.toLong(), { upd(s.copy(value = it.toInt())) }, Modifier.fillMaxWidth())
                    }
                    StepType.OCR_TO_VAR -> {
                        TextF("Variablenname", s.name, { upd(s.copy(name = it)) }, Modifier.fillMaxWidth())
                        RegionEditor(s.cond.region) { upd(s.copy(cond = s.cond.copy(region = it))) }
                    }
                    StepType.SNAP_TEXT -> RegionEditor(s.cond.region) { upd(s.copy(cond = s.cond.copy(region = it))) }
                    StepType.TAP_NEW -> {
                        RegionEditor(s.cond.region) { upd(s.copy(cond = s.cond.copy(region = it))) }
                        TextF("Ignorieren (Woerter, Komma)", s.cond.text, { upd(s.copy(cond = s.cond.copy(text = it))) }, Modifier.fillMaxWidth())
                        NumField("Max. Treffer", s.count.toLong(), { upd(s.copy(count = it.toInt().coerceIn(1, 20))) }, Modifier.fillMaxWidth())
                    }
                    StepType.CALL -> {
                        Text("Baustein / Script waehlen:")
                        Store.scripts.collectAsState().value.sortedByDescending { it.module }.forEach { sc ->
                            Chip((if (sc.module) "🧩 " else "") + sc.name, s.text == sc.id) { upd(s.copy(text = sc.id)) }
                        }
                    }
                    StepType.ENSURE -> {
                        Text("Diese Bedingung muss gelten:", style = MaterialTheme.typography.labelLarge)
                        CondEditor(s.cond, { upd(s.copy(cond = it)) })
                        NumField("Max. Versuche", s.count.toLong(), { upd(s.copy(count = it.toInt().coerceAtLeast(1))) }, Modifier.fillMaxWidth())
                        TimeoutFields(s, upd)
                        Text(
                            "Die Aktionen fuer den Fall \"Bedingung nicht erfuellt\" fuegst du in der Schrittliste unter diesem Schritt ein.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                        )
                    }
                    StepType.LAUNCH_APP -> {
                        TextF("Paketname", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                        TextButton(onClick = { appPick = true }) { Text("Aus App-Liste waehlen") }
                        PostDelay(s, upd, "Danach warten (ms)")
                    }
                    StepType.TYPE_TEXT -> {
                        TextF("Text", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                        Text("Das Eingabefeld muss vorher aktiv sein (z.B. per Tippen-Schritt davor).", style = MaterialTheme.typography.bodySmall)
                        PostDelay(s, upd)
                    }
                    StepType.PINCH -> {
                        PosFields("Mitte X %", "Mitte Y %", s.x, s.y, { upd(s.copy(x = it)) }, { upd(s.copy(y = it)) })
                        PosFields("Start-Abstand % (Breite)", "End-Abstand % (Breite)", s.x2, s.y2, { upd(s.copy(x2 = it)) }, { upd(s.copy(y2 = it)) })
                        Text("Start groesser als Ende = zusammenziehen, sonst auseinanderziehen.", style = MaterialTheme.typography.bodySmall)
                        NumField("Dauer (ms)", s.holdMs, { upd(s.copy(holdMs = it)) }, Modifier.fillMaxWidth())
                        PostDelay(s, upd)
                    }
                    StepType.LOG -> TextF("Text ({variable} moeglich)", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                    StepType.BACK, StepType.HOME -> PostDelay(s, upd)
                    StepType.BREAK, StepType.STOP, StepType.RETURN, StepType.INV_CLEAN -> Text("Keine Einstellungen.")
                    StepType.SHOP_SCAN -> {
                        NumField("Max. Shops (0 = alle)", s.count.toLong(), { upd(s.copy(count = it.toInt())) }, Modifier.fillMaxWidth())
                        Text("Optionen: w=40 h=40 (Feld in Schritten ab Start, Ost/Sued), g=3 (Bahnabstand), nomap = ohne Kartenbild.", style = MaterialTheme.typography.bodySmall)
                        TextF("Optionen", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                    }
                }
                RepickSection(s) { onSave(s) }
                TestSection(s) { onSave(s) }
            }
        }
    )
    if (appPick) AppPickerDialog({ upd(s.copy(text = it)); appPick = false }, { appPick = false })
}

@Composable
fun AddStepDialog(modules: List<Script>, onPick: (StepType) -> Unit, onPickModule: (Script) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schritt hinzufuegen") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (modules.isNotEmpty()) {
                    Text("Deine Bausteine", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    modules.forEach { m ->
                        Column(Modifier.fillMaxWidth().clickable { onPickModule(m) }.padding(vertical = 8.dp)) {
                            Text("🧩 " + m.name, style = MaterialTheme.typography.titleSmall)
                            if (m.description.isNotEmpty()) Text(m.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    Text("Grundbausteine", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 8.dp))
                }
                StepType.values().forEach { t ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(t) }.padding(vertical = 8.dp)) {
                        Text(t.label, style = MaterialTheme.typography.titleSmall)
                        if (t.hint.isNotEmpty()) Text(t.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    )
}

/** Rekursive Schrittliste - Wenn/Schleifen enthalten wieder StepLists. */
@Composable
fun StepList(steps: List<Step>, onChange: (List<Step>) -> Unit) {
    var add by remember { mutableStateOf(false) }
    val all by Store.scripts.collectAsState()
    val sid = LocalScriptId.current
    val modules = all.filter { it.module && it.id != sid }
    Column {
        steps.forEachIndexed { i, s ->
            StepCard(
                s, i, steps.size,
                onChange = { n -> onChange(steps.toMutableList().also { it[i] = n }) },
                onMove = { d ->
                    val j = i + d
                    if (j in steps.indices) onChange(steps.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t })
                },
                onDelete = { onChange(steps.filterIndexed { k, _ -> k != i }) },
                onCopy = { onChange(steps.toMutableList().also { it.add(i + 1, s.withNewIds()) }) }
            )
        }
        val clip by StepClip.step.collectAsState()
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { add = true }) { Text("+ Schritt") }
            val c = clip
            if (c != null) OutlinedButton(onClick = { onChange(steps + c.withNewIds()) }) { Text("Einfuegen") }
        }
    }
    if (add) AddStepDialog(
        modules,
        { onChange(steps + defaultStep(it)); add = false },
        { onChange(steps + Step(type = StepType.CALL, text = it.id, ms = 300)); add = false },
        { add = false }
    )
}

@Composable
private fun Nested(label: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Box(Modifier.padding(start = 10.dp).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)).padding(4.dp)) { content() }
    }
}

@Composable
fun StepCard(s: Step, idx: Int, n: Int, onChange: (Step) -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit, onCopy: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val cur by Runner.currentStepId.collectAsState()
    val active = cur == s.id
    val cat = StepMeta.cat(s.type)
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlyphBadge(StepMeta.glyph(s.type), if (s.enabled) cat.color else MaterialTheme.colorScheme.outline)
                Column(Modifier.weight(1f).clickable { edit = true }) {
                    Text(s.type.label, style = MaterialTheme.typography.labelMedium, color = if (s.enabled) cat.color else MaterialTheme.colorScheme.outline)
                    Text(s.describe(), style = MaterialTheme.typography.bodyMedium)
                    if (s.note.isNotEmpty()) Text(s.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
                Switch(s.enabled, { onChange(s.copy(enabled = it)) })
                Box {
                    TextButton(onClick = { menu = true }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Bearbeiten") }, onClick = { menu = false; edit = true })
                        if (idx > 0) DropdownMenuItem(text = { Text("Nach oben") }, onClick = { menu = false; onMove(-1) })
                        if (idx < n - 1) DropdownMenuItem(text = { Text("Nach unten") }, onClick = { menu = false; onMove(1) })
                        DropdownMenuItem(text = { Text("In Zwischenablage") }, onClick = { menu = false; StepClip.step.value = s })
                        DropdownMenuItem(text = { Text("Duplizieren") }, onClick = { menu = false; onCopy() })
                        DropdownMenuItem(text = { Text("Loeschen") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            when (s.type) {
                StepType.IF -> {
                    Nested("Dann:") { StepList(s.body) { onChange(s.copy(body = it)) } }
                    Nested("Sonst:") { StepList(s.elseBody) { onChange(s.copy(elseBody = it)) } }
                }
                StepType.ENSURE -> Nested("Falls nicht erfuellt, ausfuehren:") { StepList(s.body) { onChange(s.copy(body = it)) } }
                StepType.LOOP, StepType.WHILE -> Nested("Innerhalb:") { StepList(s.body) { onChange(s.copy(body = it)) } }
                else -> {}
            }
        }
    }
    if (edit) StepEditDialog(s, { onChange(it); edit = false }, { edit = false })
}
