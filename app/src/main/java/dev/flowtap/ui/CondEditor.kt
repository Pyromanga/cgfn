package dev.flowtap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.model.Cond
import dev.flowtap.model.CondType
import dev.flowtap.model.templateIds

private fun toggleTemplate(c: Cond, id: String): Cond {
    val all = c.templateIds().toMutableList()
    if (id in all) all.remove(id) else all.add(id)
    return c.copy(template = all.firstOrNull() ?: "", extra = all.drop(1))
}

@Composable
fun CondEditor(c: Cond, onChange: (Cond) -> Unit, allowed: List<CondType> = CondType.values().toList()) {
    var appPick by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (allowed.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                allowed.forEach { t -> Chip(t.label, c.type == t) { onChange(c.copy(type = t)) } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(c.negate, { onChange(c.copy(negate = it)) })
            Text("Umkehren (NICHT)")
        }
        when (c.type) {
            CondType.IMAGE -> {
                val ids = remember { Store.listTemplates() }
                if (ids.isEmpty()) {
                    Text("Noch keine Bilder. Im Flyover mit \"Bild\" aufnehmen.", style = MaterialTheme.typography.bodySmall)
                }
                Text("Mehrere Bilder antippen: gilt, wenn irgendeines davon gefunden wird.", style = MaterialTheme.typography.bodySmall)
                key(rev) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    ids.forEach { id ->
                        val bmp = Store.template(id)
                        val sel = id in c.templateIds()
                        Box(
                            Modifier.padding(3.dp)
                                .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else Color.Gray)
                                .clickable { onChange(toggleTemplate(c, id)) }
                        ) {
                            if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(64.dp))
                        }
                    }
                }
                }
                if (c.template.isNotBlank()) {
                    TextButton(onClick = { crop = c.template }) { Text("✂ Gewaehltes Bild zuschneiden") }
                }
                Text("Trefferschwelle %.2f".format(c.threshold))
                Slider(c.threshold, { onChange(c.copy(threshold = it)) }, valueRange = 0.5f..1f)
                RegionEditor(c.region) { onChange(c.copy(region = it)) }
            }
            CondType.PIXEL -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PctField("X %", c.x, { onChange(c.copy(x = it)) }, Modifier.weight(1f))
                    PctField("Y %", c.y, { onChange(c.copy(y = it)) }, Modifier.weight(1f))
                }
                var hex by remember { mutableStateOf("%06X".format(c.color and 0xFFFFFF)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        hex,
                        { hex = it; it.trim().removePrefix("#").toLongOrNull(16)?.let { v -> onChange(c.copy(color = (0xFF000000 or v).toInt())) } },
                        label = { Text("Farbe RRGGBB") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.size(40.dp).background(Color(c.color)).border(1.dp, Color.Gray))
                }
                NumField("Toleranz (0-255)", c.tolerance.toLong(), { onChange(c.copy(tolerance = it.toInt().coerceIn(0, 255))) }, Modifier.fillMaxWidth())
            }
            CondType.TEXT -> {
                TextF("Text enthaelt", c.text, { onChange(c.copy(text = it)) }, Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(c.ignoreCase, { onChange(c.copy(ignoreCase = it)) })
                    Text("Gross/Klein ignorieren")
                }
                RegionEditor(c.region) { onChange(c.copy(region = it)) }
            }
            CondType.NODE -> {
                Text(
                    "Fuer normale Apps (nicht Spiele): findet Buttons/Texte ueber die Bedienungshilfe. Am einfachsten im Flyover mit \"Element\" waehlen.",
                    style = MaterialTheme.typography.bodySmall
                )
                TextF("Text / Beschreibung", c.text, { onChange(c.copy(text = it)) }, Modifier.fillMaxWidth())
                TextF("View-ID (optional)", c.viewId, { onChange(c.copy(viewId = it)) }, Modifier.fillMaxWidth())
            }
            CondType.VAR -> {
                TextF("Variablenname", c.varName, { onChange(c.copy(varName = it)) }, Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("==", "!=", "<", ">", "<=", ">=").forEach { o -> Chip(o, c.op == o) { onChange(c.copy(op = o)) } }
                }
                NumField("Wert", c.value.toLong(), { onChange(c.copy(value = it.toInt())) }, Modifier.fillMaxWidth())
            }
            CondType.APP -> {
                TextF("Paketname", c.text, { onChange(c.copy(text = it)) }, Modifier.fillMaxWidth())
                TextButton(onClick = { appPick = true }) { Text("Aus App-Liste waehlen") }
            }
            CondType.MOTION -> {
                Text("Stimmt, wenn sich das Bild im Bereich zwischen zwei Aufnahmen stark aendert (z.B. Figur laeuft). Schwelle = Anteil geaenderter Pixel.", style = MaterialTheme.typography.bodySmall)
            }
            CondType.GLOW -> {
                Text("Findet einen Metin am roten Namensschild \"Metin der ...\" (Bild-Erkennung, unabhaengig von Aura-Farbe und Entfernung) und liefert den Stein darunter als Tippposition.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    crop?.let { id -> ImageCropDialog(id) { crop = null; rev++ } }
    if (appPick) AppPickerDialog({ onChange(c.copy(text = it)); appPick = false }, { appPick = false })
}
