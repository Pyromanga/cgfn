package dev.flowtap.service

import android.content.Context
import android.graphics.*
import android.view.View
import dev.flowtap.data.Store
import dev.flowtap.engine.Live
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Live-Vorschau im osu-Stil: nummerierte Kreise zeigen, was als Naechstes getippt wird.
 * Ein Ring zieht sich zusammen, bis der Schritt ausgefuehrt wird. Suchbereiche zeigen, wo gesucht wird.
 * Nach einem Tipp breitet sich eine Welle aus.
 */
class LiveView(ctx: Context) : View(ctx) {
    private val d = ctx.resources.displayMetrics.density
    private val sp = ctx.resources.displayMetrics.scaledDensity
    private val mint = 0xFF4DF0B4.toInt()
    private val amber = 0xFFFFC857.toInt()
    private val violet = 0xFFA58BFF.toInt()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val dash = DashPathEffect(floatArrayOf(14 * d, 10 * d), 0f)

    private fun colorOf(k: Int) = when (k) { 1 -> violet; 2 -> amber; 3 -> 0xFFB4BED6.toInt(); else -> mint }

    override fun onDraw(c: Canvas) {
        val mode = Store.liveMode.value
        val t = Live.now()
        val waiting = Live.waitEnd > t
        // "Pausen": nur zeigen, solange gewartet wird oder eine Welle laeuft
        val recentRipple = Live.ripples.any { t - it.at < 700 }
        val show = (mode != 0 || Live.force) && !Live.capturing && (Live.force || mode == 2 || waiting || recentRipple)
        if (show) draw(c, t, waiting)
        postInvalidateOnAnimation()
    }

    private fun draw(c: Canvas, t: Long, waiting: Boolean) {
        val w = width.toFloat(); val h = height.toFloat()
        val q = Live.queue
        val R = 26 * d

        // Verbindungslinien zwischen Markern mit Ort
        val placed = q.filter { it.kind in 0..2 }
        line.pathEffect = dash; line.color = 0x66FFFFFF; line.strokeWidth = 2 * d
        for (i in 0 until placed.size - 1) {
            val a = placed[i]; val b = placed[i + 1]
            c.drawLine(cx(a, w), cy(a, h), cx(b, w), cy(b, h), line)
        }
        line.pathEffect = null

        for (m in q.reversed()) when (m.kind) {
            0 -> circle(c, m, m.x * w, m.y * h, R, t, waiting)
            1 -> {
                line.color = violet; line.strokeWidth = 4 * d
                c.drawLine(m.x * w, m.y * h, m.x2 * w, m.y2 * h, line)
                fill.color = violet; c.drawCircle(m.x2 * w, m.y2 * h, 8 * d, fill)
                circle(c, m, m.x * w, m.y * h, R, t, waiting)
            }
            2 -> region(c, m, w, h, t)
        }

        // Wellen nach dem Tippen
        for (r in Live.ripples) {
            val p = (t - r.at) / 600f
            if (p in 0f..1f) {
                line.color = if (r.ok) mint else 0xFFFF6B6B.toInt(); line.strokeWidth = 4 * d; line.alpha = ((1 - p) * 255).toInt()
                c.drawCircle(r.x * w, r.y * h, R * (0.6f + 2f * p), line)
                fill.color = Color.WHITE; fill.alpha = ((1 - p) * 120).toInt(); c.drawCircle(r.x * w, r.y * h, R * 0.5f * (1 - p), fill); fill.alpha = 255
            }
        }

        chips(c, q, w, t)
    }

    private fun cx(m: Live.Marker, w: Float) = if (m.kind == 2) (m.x + m.w / 2) * w else m.x * w
    private fun cy(m: Live.Marker, h: Float) = if (m.kind == 2) (m.y + m.h / 2) * h else m.y * h

    private fun circle(c: Canvas, m: Live.Marker, x: Float, y: Float, r: Float, t: Long, waiting: Boolean) {
        val col = colorOf(m.kind)
        fill.color = col; fill.alpha = 90; c.drawCircle(x, y, r, fill); fill.alpha = 255
        line.color = col; line.strokeWidth = 3 * d; c.drawCircle(x, y, r, line)
        txt.color = Color.WHITE; txt.textSize = 18 * sp
        c.drawText(m.n.toString(), x, y + txt.textSize * 0.35f, txt)
        if (m.n == 1) {
            // Annaeherungsring: schrumpft, bis der Schritt ausgefuehrt wird
            val total = (Live.waitEnd - Live.waitStart).coerceAtLeast(1)
            val p = if (waiting) ((t - Live.waitStart).toFloat() / total).coerceIn(0f, 1f) else 1f
            val ring = r * (1f + 2.6f * (1 - p)) + if (!waiting) 3 * d * sin(t / 140.0).toFloat() else 0f
            line.color = Color.WHITE; line.strokeWidth = 3 * d; c.drawCircle(x, y, ring, line)
        }
        label(c, m.label, x, y + r + 16 * sp, col)
    }

    private fun region(c: Canvas, m: Live.Marker, w: Float, h: Float, t: Long) {
        val l = m.x * w; val tp = m.y * h; val r = (m.x + m.w) * w; val b = (m.y + m.h) * h
        val col = amber
        fill.color = col; fill.alpha = if (m.n == 1) 40 else 20; c.drawRect(l, tp, r, b, fill); fill.alpha = 255
        line.color = col; line.strokeWidth = 3 * d; line.pathEffect = dash; c.drawRect(l, tp, r, b, line); line.pathEffect = null
        // Nummer links oben
        fill.color = col; c.drawCircle(l, tp, 14 * d, fill)
        txt.color = Color.BLACK; txt.textSize = 14 * sp; c.drawText(m.n.toString(), l, tp + txt.textSize * 0.35f, txt)
        if (m.n == 1 && Live.searching) {
            // Suchlinie wandert ueber den Bereich, Balken zeigt die Restzeit
            val sweep = ((t % 1100) / 1100f)
            line.color = Color.WHITE; line.strokeWidth = 3 * d; c.drawLine(l + (r - l) * sweep, tp, l + (r - l) * sweep, b, line)
            val total = (Live.searchEnd - Live.searchStart).coerceAtLeast(1)
            val left = (1f - (t - Live.searchStart).toFloat() / total).coerceIn(0f, 1f)
            fill.color = col; c.drawRect(l, b - 5 * d, l + (r - l) * left, b, fill)
        }
        label(c, m.label, (l + r) / 2, b + 16 * sp, col)
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, col: Int) {
        txt.textSize = 12 * sp; txt.color = Color.WHITE
        val tw = txt.measureText(s) + 14 * d
        fill.color = 0xCC000000.toInt()
        c.drawRoundRect(x - tw / 2, y - txt.textSize, x + tw / 2, y + 6 * d, 8 * d, 8 * d, fill)
        c.drawText(s, x, y, txt)
    }

    /** Kopfzeile: die naechsten Schritte als Chips (auch die ohne Ort) */
    private fun chips(c: Canvas, q: List<Live.Marker>, w: Float, t: Long) {
        if (q.isEmpty()) return
        txt.textSize = 12 * sp; txt.textAlign = Paint.Align.LEFT
        var x = 10 * d
        val y = 36 * d
        for (m in q) {
            val s = "${m.n}  ${m.label}"
            val tw = txt.measureText(s) + 16 * d
            if (x + tw > w - 10 * d) break
            fill.color = if (m.n == 1) colorOf(m.kind) else 0xAA000000.toInt()
            c.drawRoundRect(x, y - 18 * sp, x + tw, y + 8 * sp, 14 * d, 14 * d, fill)
            txt.color = if (m.n == 1) Color.BLACK else Color.WHITE
            c.drawText(s, x + 8 * d, y, txt)
            x += tw + 6 * d
        }
        txt.textAlign = Paint.Align.CENTER
    }
}
