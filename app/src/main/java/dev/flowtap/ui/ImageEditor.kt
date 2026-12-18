package dev.flowtap.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store

/** Zuschneiden eines gespeicherten Bildes. Gilt sofort fuer alle Scripts, die das Bild nutzen. */
@Composable
fun ImageCropDialog(id: String, onDismiss: () -> Unit) {
    var src by remember(id) { mutableStateOf(Store.template(id)) }
    val bmp = src
    if (bmp == null) {
        AlertDialog(
            onDismissRequest = onDismiss, title = { Text("Bild nicht gefunden") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
        )
        return
    }
    var l by remember(id) { mutableStateOf(0f) }
    var r by remember(id) { mutableStateOf(0f) }
    var t by remember(id) { mutableStateOf(0f) }
    var b by remember(id) { mutableStateOf(0f) }
    val w = bmp.width
    val h = bmp.height
    val x0 = (l * w).toInt().coerceIn(0, w - 1)
    val x1 = (w - (r * w).toInt()).coerceIn(x0 + 1, w)
    val y0 = (t * h).toInt().coerceIn(0, h - 1)
    val y1 = (h - (b * h).toInt()).coerceIn(y0 + 1, h)
    val tooSmall = (x1 - x0) < 12 || (y1 - y0) < 12

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bild zuschneiden") },
        confirmButton = {
            TextButton(
                enabled = !tooSmall && (x0 > 0 || y0 > 0 || x1 < w || y1 < h),
                onClick = {
                    Store.replaceTemplate(id, Bitmap.createBitmap(bmp, x0, y0, x1 - x0, y1 - y0))
                    onDismiss()
                }
            ) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h)) {
                    Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.None)
                    Canvas(Modifier.fillMaxSize()) {
                        val dim = Color(0xAA000000)
                        val W = size.width; val H = size.height
                        drawRect(dim, Offset(0f, 0f), Size(l * W, H))
                        drawRect(dim, Offset(W - r * W, 0f), Size(r * W, H))
                        drawRect(dim, Offset(l * W, 0f), Size(W - l * W - r * W, t * H))
                        drawRect(dim, Offset(l * W, H - b * H), Size(W - l * W - r * W, b * H))
                        drawRect(Color(0xFF00E5FF), Offset(l * W, t * H), Size(W - l * W - r * W, H - t * H - b * H), style = Stroke(3f))
                    }
                }
                Text(
                    "Neu: ${x1 - x0} x ${y1 - y0} px (vorher $w x $h)" + if (tooSmall) "  - zu klein" else "",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Links abschneiden"); Slider(l, { l = it.coerceAtMost(0.9f - r) }, valueRange = 0f..0.8f)
                Text("Rechts abschneiden"); Slider(r, { r = it.coerceAtMost(0.9f - l) }, valueRange = 0f..0.8f)
                Text("Oben abschneiden"); Slider(t, { t = it.coerceAtMost(0.9f - b) }, valueRange = 0f..0.8f)
                Text("Unten abschneiden"); Slider(b, { b = it.coerceAtMost(0.9f - t) }, valueRange = 0f..0.8f)
                Text(
                    "Hinweis: Der Tap landet danach in der Mitte des neuen Ausschnitts. Zu eng zugeschnittene Bilder werden unsicher erkannt - danach im Flyover mit \"Scan\" pruefen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
                )
                if (Store.hasOriginal(id)) {
                    TextButton(onClick = { if (Store.restoreOriginal(id)) { src = Store.template(id); l = 0f; r = 0f; t = 0f; b = 0f } }) {
                        Text("Original wiederherstellen")
                    }
                }
            }
        }
    )
}
