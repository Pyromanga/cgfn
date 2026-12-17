package dev.flowtap.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
                        CondEditor(s.cond.copy(type = CondType.IMAGE), { upd(s.copy(cond = it)) }, onlyImage = true)
                        TimeoutFields(s, upd)
                        PostDelay(s, upd)
                    }
                    StepType.WAIT_COND -> {
                        CondEditor(s.cond, { upd(s.copy(cond = it)) })
                        TimeoutFields(s, upd)
                        PostDelay(s, upd)
                    }
                    StepType.WAIT -> PostDelay(s, upd, "Dauer (ms)")
                    StepType.IF, StepType.WHILE -> CondEditor(s.cond, { upd(s.copy(cond = it)) })
                    StepType.LOOP -> NumField("Anzahl (0 = endlos)", s.count.toLong(), { upd(s.copy(count = it.toInt())) }, Modifier.fillMaxWidth())
                    StepType.SET_VAR, StepType.ADD_VAR -> {
                        TextF("Variablenname", s.name, { upd(s.copy(name = it)) }, Modifier.fillMaxWidth())
                        NumField("Wert", s.value.toLong(), { upd(s.copy(value = it.toInt())) }, Modifier.fillMaxWidth())
                    }
                    StepType.OCR_TO_VAR -> {
                        TextF("Variablenname", s.name, { upd(s.copy(name = it)) }, Modifier.fillMaxWidth())
                        RegionEditor(s.cond.region) { upd(s.copy(cond = s.cond.copy(region = it))) }
                    }
                    StepType.CALL -> {
                        Text("Script waehlen:")
                        Store.scripts.collectAsState().value.forEach { sc ->
                            Chip(sc.name, s.text == sc.id) { upd(s.copy(text = sc.id)) }
                        }
                    }
                    StepType.LAUNCH_APP -> {
                        TextF("Paketname", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                        TextButton(onClick = { appPick = true }) { Text("Aus App-Liste waehlen") }
                        PostDelay(s, upd, "Danach warten (ms)")
                    }
                    StepType.LOG -> TextF("Text ({variable} moeglich)", s.text, { upd(s.copy(text = it)) }, Modifier.fillMaxWidth())
                    StepType.BACK, StepType.HOME -> PostDelay(s, upd)
                    StepType.BREAK, StepType.STOP -> Text("Keine Einstellungen.")
                }
            }
        }
    )
    if (appPick) AppPickerDialog({ upd(s.copy(text = it)); appPick = false }, { appPick = false })
}

@Composable
fun AddStepDialog(onPick: (StepType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schritt hinzufuegen") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
                onCopy = { onChange(steps.toMutableList().also { it.add(i + 1, s.copy(id = newId())) }) }
            )
        }
        OutlinedButton(onClick = { add = true }, Modifier.padding(top = 4.dp)) { Text("+ Schritt") }
    }
    if (add) AddStepDialog({ onChange(steps + defaultStep(it)); add = false }, { add = false })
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
    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(Modifier.padding(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s.enabled, { onChange(s.copy(enabled = it)) })
                Column(Modifier.weight(1f).clickable { edit = true }) {
                    Text(s.type.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    Text(s.describe(), style = MaterialTheme.typography.bodyMedium)
                }
                Mini("↑", idx > 0) { onMove(-1) }
                Mini("↓", idx < n - 1) { onMove(1) }
                Mini("⧉") { onCopy() }
                Mini("✕") { onDelete() }
            }
            when (s.type) {
                StepType.IF -> {
                    Nested("Dann:") { StepList(s.body) { onChange(s.copy(body = it)) } }
                    Nested("Sonst:") { StepList(s.elseBody) { onChange(s.copy(elseBody = it)) } }
                }
                StepType.LOOP, StepType.WHILE -> Nested("Innerhalb:") { StepList(s.body) { onChange(s.copy(body = it)) } }
                else -> {}
            }
        }
    }
    if (edit) StepEditDialog(s, { onChange(it); edit = false }, { edit = false })
}
