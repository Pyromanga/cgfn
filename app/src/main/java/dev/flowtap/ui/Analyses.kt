package dev.flowtap.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.engine.*
import dev.flowtap.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private fun ElKind.color() = Color(AiExport.kindArgb(this))

@Composable
fun AnalysesList(onOpen: (String) -> Unit) {
    val list by Store.analyses.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isEmpty()) {
            Panel {
                Text("Noch keine Analyse", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Oeffne die App, die du verstehen oder automatisieren willst, tippe im Flyover auf \"📸 Analyse\" und komm hierher zurueck. " +
                        "Du siehst dann deinen Screenshot mit nummerierten Rahmen: Markiere, was klickbar ist und was nur Anzeige ist. Daraus baust du einen Flow, oder du schickst alles an eine KI.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        list.forEach { a ->
            Panel(onClick = { onOpen(a.id) }) {
                Text(a.name, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("${a.elements.size} Elemente")
                    val c = a.elements.count { it.kind == ElKind.CLICK }
                    if (c > 0) Pill("$c klickbar", ElKind.CLICK.color())
                    val d = a.elements.count { it.kind == ElKind.DISPLAY }
                    if (d > 0) Pill("$d Anzeige", ElKind.DISPLAY.color())
                }
                Text(
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(a.created)) +
                        if (a.pkg.isNotEmpty()) "  " + a.pkg else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
fun AnalysisScreen(id: String, onBack: () -> Unit, onEdit: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list by Store.analyses.collectAsState()
    val a = list.firstOrNull { it.id == id }
    val shot = remember(id) { Store.loadScreenshot(id) }
    if (a == null || shot == null) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Analyse nicht gefunden.")
            Button(onClick = onBack) { Text("Zurueck") }
        }
        return
    }
    var sel by remember { mutableStateOf<String?>(null) }
    var draw by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val upd: (Analysis) -> Unit = { Store.saveAnalysis(it) }
    val updEl: (Element) -> Unit = { e -> upd(a.copy(elements = a.elements.map { if (it.id == e.id) e else it })) }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { AiExport.zip(a, shot, it) } }
                .onSuccess { Toast.makeText(ctx, "ZIP gespeichert", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Fehler: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←") }
            key(a.id) { TextF("Name", a.name, { upd(a.copy(name = it)) }, Modifier.weight(1f)) }
            TextButton(onClick = { confirmDelete = true }) { Text("🗑") }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (draw) "Zeichnen: an" else "Rahmen zeichnen", draw) { draw = !draw }
            ElKind.values().filter { it != ElKind.SUGGEST }.forEach { k -> Pill(k.glyph + " " + k.label, k.color()) }
        }
        Text(
            if (draw) "Ziehe einen Rahmen ueber ein Ding, das noch nicht markiert ist." else "Tippe ein Kaestchen an. Dann: innen ziehen = verschieben, weisse Ecken ziehen = Groesse aendern.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )

        val ratio = shot.width.toFloat() / shot.height
        Box(Modifier.fillMaxWidth().aspectRatio(ratio)) {
            Image(shot.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            var live by remember { mutableStateOf<Pair<String, Region>?>(null) }
            val selEl = a.elements.firstOrNull { it.id == sel }
            var dragA by remember { mutableStateOf<Offset?>(null) }
            var dragB by remember { mutableStateOf<Offset?>(null) }
            Canvas(
                Modifier.matchParentSize()
                    .then(
                        if (selEl != null && !draw) Modifier.regionDrag(
                            live?.takeIf { it.first == selEl.id }?.second ?: selEl.region, false,
                            { live = selEl.id to it },
                            { live?.let { (i, r) -> Store.analysis(id)?.let { cur -> Store.saveAnalysis(cur.copy(elements = cur.elements.map { e -> if (e.id == i) e.copy(region = r, template = "") else e })) } }; live = null }
                        ) else Modifier
                    )
                    .pointerInput(a.elements, draw) {
                        if (!draw) detectTapGestures { p ->
                            val rx = p.x / size.width; val ry = p.y / size.height
                            sel = a.elements.filter { rx >= it.region.x && rx <= it.region.x + it.region.w && ry >= it.region.y && ry <= it.region.y + it.region.h }
                                .minByOrNull { it.region.w * it.region.h }?.id
                        }
                    }
                    .pointerInput(draw) {
                        if (draw) detectDragGestures(
                            onDragStart = { dragA = it; dragB = it },
                            onDrag = { ch, _ -> dragB = ch.position },
                            onDragEnd = {
                                val p = dragA; val q = dragB
                                dragA = null; dragB = null
                                if (p != null && q != null) {
                                    val x1 = minOf(p.x, q.x) / size.width; val y1 = minOf(p.y, q.y) / size.height
                                    val x2 = maxOf(p.x, q.x) / size.width; val y2 = maxOf(p.y, q.y) / size.height
                                    if (x2 - x1 > 0.02f && y2 - y1 > 0.01f) {
                                        val r = Region(x1.coerceIn(0f, 1f), y1.coerceIn(0f, 1f), (x2 - x1).coerceAtMost(1f - x1), (y2 - y1).coerceAtMost(1f - y1))
                                        val nid = "E" + ((a.elements.mapNotNull { it.id.drop(1).toIntOrNull() }.maxOrNull() ?: 0) + 1)
                                        upd(a.copy(elements = a.elements + Element(id = nid, kind = ElKind.CLICK, region = r, source = "manual")))
                                        sel = nid
                                        scope.launch {
                                            val t = withContext(Dispatchers.Default) { runCatching { Ocr.read(Vision.crop(shot, r)).trim().replace('\n', ' ') }.getOrDefault("") }
                                            val cur = Store.analysis(id)
                                            val el = cur?.elements?.firstOrNull { it.id == nid }
                                            if (cur != null && el != null && t.isNotEmpty()) Store.saveAnalysis(cur.copy(elements = cur.elements.map { if (it.id == nid) it.copy(ocr = t, label = it.label.ifBlank { t.take(40) }) else it }))
                                        }
                                    }
                                }
                            },
                            onDragCancel = { dragA = null; dragB = null }
                        )
                    }
            ) {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size.width / 26f; isFakeBoldText = true; color = android.graphics.Color.BLACK
                }
                a.elements.forEach { e0 ->
                    val e = live?.takeIf { it.first == e0.id }?.let { e0.copy(region = it.second) } ?: e0
                    val col = e.kind.color()
                    val selected = e.id == sel
                    val tl = Offset(e.region.x * size.width, e.region.y * size.height)
                    val sz = Size(e.region.w * size.width, e.region.h * size.height)
                    drawRect(col.copy(alpha = if (selected) 0.30f else if (e.kind == ElKind.IGNORE) 0.04f else 0.10f), tl, sz)
                    drawRect(col, tl, sz, style = Stroke(width = if (selected) 5f else 2.5f))
                    val tw = paint.measureText(e.id) + 10f
                    drawRect(col, Offset(tl.x, (tl.y - paint.textSize).coerceAtLeast(0f)), Size(tw, paint.textSize * 1.1f))
                    drawContext.canvas.nativeCanvas.drawText(e.id, tl.x + 5f, (tl.y - paint.textSize).coerceAtLeast(0f) + paint.textSize * 0.9f, paint)
                    if (selected && !draw) {
                        val hs = 26f
                        listOf(tl, Offset(tl.x + sz.width, tl.y), Offset(tl.x, tl.y + sz.height), Offset(tl.x + sz.width, tl.y + sz.height)).forEach {
                            drawRect(Color.White, Offset(it.x - hs / 2, it.y - hs / 2), Size(hs, hs))
                            drawRect(col, Offset(it.x - hs / 2, it.y - hs / 2), Size(hs, hs), style = Stroke(3f))
                        }
                    }
                }
                val p = dragA; val q = dragB
                if (p != null && q != null) drawRect(Color.White, Offset(minOf(p.x, q.x), minOf(p.y, q.y)), Size(kotlin.math.abs(q.x - p.x), kotlin.math.abs(q.y - p.y)), style = Stroke(4f))
            }
        }

        val el = a.elements.firstOrNull { it.id == sel }
        if (el != null) {
            key(el.id) {
                Panel(accent = el.kind.color()) {
                    Text("${el.id} · ${el.kind.label}", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ElKind.values().forEach { k -> Chip(k.glyph + " " + k.label, el.kind == k) { updEl(el.copy(kind = k)) } }
                    }
                    TextF("Name (z.B. Anmelden-Knopf)", el.label, { updEl(el.copy(label = it)) }, Modifier.fillMaxWidth())
                    TextF("Notiz fuer die KI (optional)", el.note, { updEl(el.copy(note = it)) }, Modifier.fillMaxWidth())
                    if (el.kind == ElKind.CLICK) {
                        SwitchRow("Nur tippen, falls sichtbar", el.optional) { updEl(el.copy(optional = it, watch = if (it) false else el.watch)) }
                        SwitchRow("Immer abfangen (Pop-up, im Hintergrund)", el.watch) { updEl(el.copy(watch = it, optional = if (it) false else el.optional)) }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("auto" to "Erkennung: Auto", "text" to "per Text", "image" to "per Bild").forEach { (k, l) -> Chip(l, el.by == k) { updEl(el.copy(by = k)) } }
                        }
                    }
                    if (el.ocr.isNotBlank()) Text("Gelesener Text: " + el.ocr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { upd(a.copy(elements = a.elements.filter { it.id != el.id })); sel = null }) { Text("Rahmen entfernen") }
                        TextButton(onClick = { sel = null }) { Text("Fertig") }
                    }
                }
            }
        } else {
            Panel {
                Text("Wofuer ist welcher Rahmen?", style = MaterialTheme.typography.titleSmall)
                Text("👆 Klickbar: wird getippt. 📊 Anzeige: Zahl oder Text, den du lesen willst. 🖼 Bild/Symbol: soll erscheinen. ⌨ Eingabefeld: Text eintippen. Grau = noch nicht eingeordnet.", style = MaterialTheme.typography.bodySmall)
            }
        }

        key(a.id) { TextF("Ziel oder Frage an die KI (optional)", a.note, { upd(a.copy(note = it)) }, Modifier.fillMaxWidth()) }

        SectionTitle("Daraus machen")
        BigButton("Flow bauen", Modifier.fillMaxWidth()) {
            val (script, na) = AnalysisFlow.build(a, shot)
            if (script.steps.isEmpty()) {
                Toast.makeText(ctx, "Ordne erst Elemente ein: Klickbar, Anzeige, Bild oder Eingabefeld.", Toast.LENGTH_LONG).show()
            } else {
                Store.saveAnalysis(na)
                Store.save(script); Store.setCurrent(script.id)
                onEdit(script.id)
            }
        }
        SectionTitle("An eine KI geben")
        Text(
            "Der Text allein ist winzig und enthaelt alle Elemente mit Position, Namen und Notizen. Fuer die meisten Faelle reicht er. Ein kleines Bild hilft, wenn Symbole ohne Text wichtig sind. Pruefe vorher, dass nichts Privates zu sehen ist.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
        val kb = remember(a.elements, a.note, a.name) {
            AiExport.Mode.values().associateWith { AiExport.approxKb(a, shot, it) }
        }
        BigButton("Nur Text (${kb[AiExport.Mode.TEXT]} KB)", Modifier.fillMaxWidth()) { AiExport.share(ctx, a, shot, AiExport.Mode.TEXT) }
        SoftButton("Text + kleines Bild (ca. ${kb[AiExport.Mode.SMALL]} KB)", Modifier.fillMaxWidth()) { AiExport.share(ctx, a, shot, AiExport.Mode.SMALL) }
        SoftButton("Volle Bilder (mehrere MB)", Modifier.fillMaxWidth()) { AiExport.share(ctx, a, shot, AiExport.Mode.FULL) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SoftButton("Auftrag kopieren", Modifier.weight(1f)) {
                AiExport.copyPrompt(ctx, a)
                Toast.makeText(ctx, "Kopiert", Toast.LENGTH_SHORT).show()
            }
            SoftButton("Als ZIP", Modifier.weight(1f)) { zipLauncher.launch("flowtap-analyse.zip") }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Analyse loeschen?") },
            text = { Text(a.name) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; Store.deleteAnalysis(id); onBack() }) { Text("Loeschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } }
        )
    }
}

@Composable
fun PasteAiDialog(onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    val clip = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("KI-Antwort einfuegen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fuege die ganze Antwort der KI ein. FlowTap sucht das JSON darin.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(text, { text = it; err = "" }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp), label = { Text("Antwort") })
                TextButton(onClick = { text = clip.getText()?.text.orEmpty() }) { Text("Aus Zwischenablage") }
                if (err.isNotEmpty()) Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AiImport.parse(text).onSuccess { s ->
                    Store.save(s); Store.setCurrent(s.id)
                    val miss = AiImport.missingTemplates(s)
                    if (miss > 0) Store.get(s.id)?.let { Store.save(it.copy(description = "Achtung: $miss Bild(er) fehlen. Bitte neu aufnehmen.")) }
                    onCreated(s.id)
                }.onFailure { err = "Das hat nicht geklappt: " + (it.message ?: "unbekannter Fehler") }
            }) { Text("Flow anlegen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
