package dev.flowtap.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import dev.flowtap.service.Pending
import dev.flowtap.service.PendingKind
import dev.flowtap.service.PendingReq
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.flowtap.model.Region
import dev.flowtap.model.Step
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale

/** Zwischenablage fuer Schritte (auch ueber Scripts hinweg) */
object StepClip {
    val step = MutableStateFlow<Step?>(null)
}

/** Id des Scripts, das gerade im Editor offen ist (fuer "im Spiel neu waehlen" und Baustein-Liste) */
val LocalScriptId = compositionLocalOf { "" }

@Composable
fun RepickRow(scriptId: String, targetId: String, label: String, opts: List<Pair<String, PendingKind>>, beforeStart: () -> Unit) {
    val ctx = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Direkt im Spiel neu waehlen:", style = MaterialTheme.typography.labelLarge)
        Text(
            "Speichert und zeigt im Flyover einen Knopf mit 🎯. Wechsle ins Spiel, tippe darauf und waehle.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            opts.forEach { o ->
                Chip(o.first, false) {
                    beforeStart()
                    Pending.req.value = PendingReq(scriptId, targetId, o.second, o.first + ": " + label.take(24))
                    Toast.makeText(ctx, "Wechsle ins Spiel und tippe im Flyover auf 🎯", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable { onClick() }
    ) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun Mini(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        Modifier.then(if (enabled) Modifier.clickable { onClick() } else Modifier).padding(horizontal = 9.dp, vertical = 6.dp),
        color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        style = MaterialTheme.typography.titleMedium
    )
}

@Composable
fun NumField(label: String, value: Long, onValue: (Long) -> Unit, modifier: Modifier = Modifier) {
    var t by remember { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = t,
        onValueChange = { t = it; it.toLongOrNull()?.let(onValue) },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

/** Eingabe in Prozent (0..100), gespeichert als 0..1 */
@Composable
fun PctField(label: String, value: Float, onValue: (Float) -> Unit, modifier: Modifier = Modifier) {
    var t by remember { mutableStateOf(String.format(Locale.US, "%.1f", value * 100)) }
    OutlinedTextField(
        value = t,
        onValueChange = { t = it; it.replace(',', '.').toFloatOrNull()?.let { v -> onValue((v / 100f).coerceIn(0f, 1f)) } },
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
fun TextF(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier) {
    var t by remember { mutableStateOf(value) }
    OutlinedTextField(value = t, onValueChange = { t = it; onValue(it) }, label = { Text(label) }, singleLine = true, modifier = modifier)
}

@Composable
fun RegionEditor(r: Region, onChange: (Region) -> Unit) {
    var gen by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Suchbereich", style = MaterialTheme.typography.labelLarge)
            Chip("Ganzer Bildschirm", r.isFull) { gen++; onChange(Region.FULL) }
        }
        val frame = remember { dev.flowtap.data.Store.loadLastFrame() }
        if (frame != null) {
            var live by remember { mutableStateOf<Region?>(null) }
            RegionPreview(frame, live ?: r, { live = it }, { live?.let { onChange(it) }; live = null; gen++ })
        } else {
            Text(
                "Tipp: Mach im Flyover einmal \"Bild\", \"Text\" oder \"Analyse\". Dann siehst du hier deinen Bildschirm und den Bereich darauf.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
            )
        }
        key(gen) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PctField("X %", r.x, { onChange(r.copy(x = it)) }, Modifier.weight(1f))
                PctField("Y %", r.y, { onChange(r.copy(y = it)) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PctField("Breite %", r.w, { onChange(r.copy(w = it)) }, Modifier.weight(1f))
                PctField("Hoehe %", r.h, { onChange(r.copy(h = it)) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun AppPickerDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(i, 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .sortedBy { it.first.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App waehlen") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps) { a ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(a.second) }.padding(8.dp)) {
                        Text(a.first)
                        Text(a.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    )
}
