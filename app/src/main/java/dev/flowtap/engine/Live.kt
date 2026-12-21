package dev.flowtap.engine

import android.os.SystemClock
import dev.flowtap.model.*
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Daten fuer die Live-Vorschau im osu-Stil: was passiert als Naechstes, wo, und wann.
 * Die Engine schreibt, LiveView (service) liest und zeichnet.
 */
object Live {
    /** kind: 0 Punkt, 1 Wisch-Linie, 2 Suchbereich, 3 ohne Ort (nur Chip oben) */
    class Marker(val n: Int, val kind: Int, val x: Float, val y: Float, val x2: Float, val y2: Float, val w: Float, val h: Float, val label: String)
    class Ripple(val x: Float, val y: Float, val at: Long, val ok: Boolean)

    @Volatile var queue: List<Marker> = emptyList()
    @Volatile var waitStart = 0L
    @Volatile var waitEnd = 0L
    @Volatile var searchStart = 0L
    @Volatile var searchEnd = 0L
    @Volatile var searching = false
    /** true, solange ein Screenshot gemacht wird: die Vorschau blendet sich dann aus, damit sie die Erkennung nicht stoert */
    @Volatile var capturing = false
        set(v) { field = v; capHook?.invoke(v) }
    /** Vom Flyover gesetzt: blendet sich waehrend eines Screenshots aus, damit seine Texte nicht miterkannt werden */
    @Volatile var capHook: ((Boolean) -> Unit)? = null
    /** true, solange die Vorschau auf dem Bildschirm liegt */
    @Volatile var visible = false
    /** true beim Erkunden: Vorschau immer zeigen, unabhaengig von der Einstellung */
    @Volatile var force = false
    val ripples = CopyOnWriteArrayList<Ripple>()

    fun now(): Long = SystemClock.uptimeMillis()

    fun clear() {
        queue = emptyList(); waitStart = 0; waitEnd = 0; searching = false; capturing = false
        ripples.clear()
    }

    fun ripple(x: Float, y: Float, ok: Boolean = true) {
        val t = now()
        ripples.removeAll { t - it.at > 800 }
        ripples.add(Ripple(x, y, t, ok))
    }

    private fun label(s: Step, fallback: String) = s.note.ifBlank { fallback }.take(34)

    fun marker(s: Step, n: Int): Marker {
        val c = s.cond
        return when (s.type) {
            StepType.TAP, StepType.LONG_PRESS -> Marker(n, 0, s.x, s.y, 0f, 0f, 0f, 0f, label(s, "Tippen"))
            StepType.SWIPE -> Marker(n, 1, s.x, s.y, s.x2, s.y2, 0f, 0f, label(s, "Wischen"))
            StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE -> {
                val what = when (s.type) { StepType.TAP_IMAGE -> "Suche & tippe"; StepType.WAIT_COND -> "Warte auf"; StepType.IF -> "Falls"; else -> "Pruefe" }
                val lb = label(s, "$what ${c.describe()}")
                when {
                    c.type == CondType.PIXEL -> Marker(n, 0, c.x, c.y, 0f, 0f, 0f, 0f, lb)
                    (c.type == CondType.IMAGE || c.type == CondType.TEXT) && !c.region.isFull ->
                        Marker(n, 2, c.region.x, c.region.y, 0f, 0f, c.region.w, c.region.h, lb)
                    else -> Marker(n, 3, 0f, 0f, 0f, 0f, 0f, 0f, lb)
                }
            }
            StepType.WAIT -> Marker(n, 3, 0f, 0f, 0f, 0f, 0f, 0f, label(s, "Warte ${"%.1f".format(java.util.Locale.US, s.ms / 1000.0)} s"))
            else -> Marker(n, 3, 0f, 0f, 0f, 0f, 0f, 0f, label(s, s.type.label))
        }
    }

    fun build(steps: List<Step>, from: Int): List<Marker> =
        steps.drop(from).filter { it.enabled }.take(5).mapIndexed { i, s -> marker(s, i + 1) }
}
