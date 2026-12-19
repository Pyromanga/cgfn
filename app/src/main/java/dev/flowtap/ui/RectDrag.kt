package dev.flowtap.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.flowtap.model.Region
import kotlin.math.abs

enum class Grip { NONE, MOVE, TL, TR, BL, BR, NEW }

fun gripAt(r: Region, p: Offset, w: Float, h: Float, slop: Float): Grip {
    val l = r.x * w; val t = r.y * h; val rr = (r.x + r.w) * w; val b = (r.y + r.h) * h
    val corners = listOf(Grip.TL to Offset(l, t), Grip.TR to Offset(rr, t), Grip.BL to Offset(l, b), Grip.BR to Offset(rr, b))
    val near = corners.minByOrNull { (it.second - p).getDistance() }!!
    if ((near.second - p).getDistance() <= slop) return near.first
    return if (p.x in l..rr && p.y in t..b) Grip.MOVE else Grip.NONE
}

private fun applyGrip(start: Region, grip: Grip, anchor: Offset, acc: Offset, w: Float, h: Float): Region {
    val minS = 0.02f
    val dx = acc.x / w; val dy = acc.y / h
    val l0 = start.x; val t0 = start.y; val r0 = start.x + start.w; val b0 = start.y + start.h
    return when (grip) {
        Grip.MOVE -> Region((l0 + dx).coerceIn(0f, 1f - start.w), (t0 + dy).coerceIn(0f, 1f - start.h), start.w, start.h)
        Grip.TL -> { val l = (l0 + dx).coerceIn(0f, r0 - minS); val t = (t0 + dy).coerceIn(0f, b0 - minS); Region(l, t, r0 - l, b0 - t) }
        Grip.TR -> { val r = (r0 + dx).coerceIn(l0 + minS, 1f); val t = (t0 + dy).coerceIn(0f, b0 - minS); Region(l0, t, r - l0, b0 - t) }
        Grip.BL -> { val l = (l0 + dx).coerceIn(0f, r0 - minS); val b = (b0 + dy).coerceIn(t0 + minS, 1f); Region(l, t0, r0 - l, b - t0) }
        Grip.BR -> { val r = (r0 + dx).coerceIn(l0 + minS, 1f); val b = (b0 + dy).coerceIn(t0 + minS, 1f); Region(l0, t0, r - l0, b - t0) }
        Grip.NEW -> {
            val ax = anchor.x / w; val ay = anchor.y / h
            val bx = (anchor.x + acc.x) / w; val by = (anchor.y + acc.y) / h
            val l = minOf(ax, bx).coerceIn(0f, 1f); val t = minOf(ay, by).coerceIn(0f, 1f)
            val r = maxOf(ax, bx).coerceIn(0f, 1f); val b = maxOf(ay, by).coerceIn(0f, 1f)
            Region(l, t, maxOf(r - l, minS), maxOf(b - t, minS))
        }
        Grip.NONE -> start
    }
}

/**
 * Rahmen per Finger verschieben (innen ziehen) und in der Groesse aendern (Ecken ziehen).
 * Ausserhalb des Rahmens wird nichts verbraucht, die Seite scrollt normal. allowNew: leere Flaeche zieht einen neuen Rahmen auf.
 */
@Composable
fun Modifier.regionDrag(region: Region, allowNew: Boolean, onChange: (Region) -> Unit, onEnd: () -> Unit = {}): Modifier {
    val cur by rememberUpdatedState(region)
    val ch by rememberUpdatedState(onChange)
    val en by rememberUpdatedState(onEnd)
    return this.pointerInput(allowNew) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val w = size.width.toFloat(); val h = size.height.toFloat()
            var grip = gripAt(cur, down.position, w, h, 40.dp.toPx())
            if (grip == Grip.NONE && allowNew) grip = Grip.NEW
            if (grip == Grip.NONE) return@awaitEachGesture
            val start = cur
            var acc = Offset.Zero
            drag(down.id) { c ->
                c.consume()
                acc += c.positionChange()
                ch(applyGrip(start, grip, down.position, acc, w, h))
            }
            en()
        }
    }
}

/** Bildschirm-Vorschau mit verstellbarem Bereich (Referenzbild = zuletzt gesehener Bildschirm) */
@Composable
fun RegionPreview(frame: android.graphics.Bitmap, region: Region, onChange: (Region) -> Unit, onEnd: () -> Unit) {
    val mint = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.height(340.dp).aspectRatio(frame.width.toFloat() / frame.height)) {
            Image(frame.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            Canvas(Modifier.matchParentSize().regionDrag(region, true, onChange, onEnd)) {
                val tl = Offset(region.x * size.width, region.y * size.height)
                val sz = Size(region.w * size.width, region.h * size.height)
                val dim = Color(0x99000000)
                drawRect(dim, Offset.Zero, Size(size.width, tl.y))
                drawRect(dim, Offset(0f, tl.y + sz.height), Size(size.width, size.height - tl.y - sz.height))
                drawRect(dim, Offset(0f, tl.y), Size(tl.x, sz.height))
                drawRect(dim, Offset(tl.x + sz.width, tl.y), Size(size.width - tl.x - sz.width, sz.height))
                drawRect(mint, tl, sz, style = Stroke(width = 4f))
                val hs = 22f
                listOf(tl, Offset(tl.x + sz.width, tl.y), Offset(tl.x, tl.y + sz.height), Offset(tl.x + sz.width, tl.y + sz.height)).forEach {
                    drawRect(mint, Offset(it.x - hs / 2, it.y - hs / 2), Size(hs, hs))
                }
            }
        }
        Text(
            "Ziehe im Rahmen zum Verschieben, an den Ecken zum Vergroessern, ausserhalb fuer einen neuen Rahmen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline
        )
    }
}
