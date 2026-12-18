package dev.flowtap.engine

import android.graphics.Bitmap
import android.os.SystemClock
import dev.flowtap.data.Store
import dev.flowtap.model.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.random.Random

class StopRequested(msg: String) : RuntimeException(msg)
private class BreakLoop : RuntimeException()
private class ReturnSignal : RuntimeException()

data class Hit(val found: Boolean, val x: Float = 0f, val y: Float = 0f, val info: String = "")

/**
 * Interpretiert ein Script. Lauf wird per Coroutine-Cancel gestoppt.
 * Besonderheiten:
 *  - Watcher: Hintergrundregeln (z.B. Popups wegklicken), werden waehrend Warte-/Poll-Phasen geprueft
 *  - Humanizer: zufaelliger Tap-Versatz + Zeit-Jitter
 *  - Frame-Cache: mehrere Bedingungen im selben Moment teilen sich einen Screenshot
 */
class Engine(
    private val dev: Device,
    private val log: (String) -> Unit,
    private val report: (String, String) -> Unit = { _, _ -> },
) {
    private lateinit var root: Script
    private val vars = HashMap<String, Int>()
    private val lastFire = HashMap<String, Long>()
    private var startAt = 0L
    private var depth = 0
    private var inWatcher = false
    private var lastWatch = 0L
    private var curStep: Step? = null
    private val stack = ArrayList<String>()

    private var frame: Bitmap? = null
    private var frameAt = 0L

    private fun now() = SystemClock.uptimeMillis()

    suspend fun run(script: Script) {
        root = script
        vars.clear(); lastFire.clear()
        startAt = now(); depth = 0; inWatcher = false; lastWatch = 0
        stack.clear(); stack.add(script.name)
        try {
            exec(script.steps)
            log("Fertig.")
        } catch (e: StopRequested) {
            log("Beendet: ${e.message}")
        } catch (e: BreakLoop) {
            log("Fertig (break ausserhalb einer Schleife).")
        } catch (e: ReturnSignal) {
            log("Fertig.")
        }
    }

    /** Live-Status fuer das Flyover: wo sind wir gerade, worauf wird gewartet */
    private fun status(text: String) {
        val where = if (stack.size > 1) stack.joinToString(" > ") + "\n" else ""
        report(curStep?.id ?: "", where + text)
    }

    // ---------- Grundbausteine ----------

    private suspend fun frame(): Bitmap? {
        val f = frame
        if (f != null && now() - frameAt < 60) return f
        val n = dev.screenshot()
        frame = n
        frameAt = now()
        return n
    }

    private fun invalidate() { frameAt = 0 }

    private fun checkLimits() {
        if (root.maxRuntimeSec > 0 && now() - startAt > root.maxRuntimeSec * 1000L) throw StopRequested("Max-Laufzeit erreicht")
    }

    private suspend fun pause(ms: Long) {
        var left = ms
        while (left > 0) {
            val s = minOf(left, 100L)
            delay(s)
            left -= s
            checkLimits()
            watch()
        }
        currentCoroutineContext().ensureActive()
    }

    private fun rj(base: Long, pct: Int): Long {
        if (pct <= 0 || base <= 0) return base
        val d = base * pct / 100
        return (base + Random.nextLong(-d, d + 1)).coerceAtLeast(0)
    }

    private fun delayFor(s: Step): Long {
        val extra = if (s.randMs > 0) Random.nextLong(0, s.randMs + 1) else 0L
        return rj(s.ms + extra, root.timingJitterPct)
    }

    private fun jit(v: Float, max: Float): Float {
        val j = root.jitterPx
        val r = if (j > 0) Random.nextInt(-j, j + 1) else 0
        return (v + r).coerceIn(0f, max - 1)
    }

    private suspend fun tapAt(px: Float, py: Float) {
        dev.tap(jit(px, dev.width.toFloat()), jit(py, dev.height.toFloat()), 40L + Random.nextInt(0, 40))
        invalidate()
    }

    // ---------- Bedingungen ----------

    private suspend fun eval(c: Cond): Hit {
        val h = when (c.type) {
            CondType.IMAGE -> {
                val tpl = Store.template(c.template) ?: return Hit(false, info = "Template fehlt")
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                val m = Vision.find(f, tpl, c.region)
                if (m == null) Hit(false, info = "-") else Hit(m.score >= c.threshold, m.cx, m.cy, "%.2f".format(m.score))
            }
            CondType.PIXEL -> {
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                val px = (c.x * f.width).toInt().coerceIn(0, f.width - 1)
                val py = (c.y * f.height).toInt().coerceIn(0, f.height - 1)
                val col = f.getPixel(px, py)
                Hit(Vision.near(col, c.color, c.tolerance), px.toFloat(), py.toFloat(), "#%06X".format(col and 0xFFFFFF))
            }
            CondType.TEXT -> {
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                val txt = runCatching { Ocr.read(Vision.crop(f, c.region)) }.getOrDefault("")
                val ok = txt.contains(c.text, ignoreCase = c.ignoreCase)
                val r = Vision.rect(f, c.region.x, c.region.y, c.region.w, c.region.h)
                Hit(ok, r.exactCenterX(), r.exactCenterY(), txt.replace("\n", " ").take(30))
            }
            CondType.VAR -> {
                val a = vars[c.varName] ?: 0
                val ok = when (c.op) {
                    "==" -> a == c.value
                    "!=" -> a != c.value
                    "<" -> a < c.value
                    ">" -> a > c.value
                    "<=" -> a <= c.value
                    ">=" -> a >= c.value
                    else -> false
                }
                Hit(ok, info = "$a")
            }
            CondType.APP -> {
                val p = dev.foregroundPackage()
                Hit(p == c.text, info = p)
            }
        }
        return if (c.negate) h.copy(found = !h.found) else h
    }

    private suspend fun poll(c: Cond, timeoutMs: Long): Hit {
        val t0 = now()
        val end = t0 + timeoutMs
        val me = curStep
        while (true) {
            val h = eval(c)
            if (h.found || now() >= end) return h
            curStep = me
            status("Warte: ${c.describe()}\nAktuell: ${h.info} - ${(now() - t0) / 1000}s von ${timeoutMs / 1000}s")
            pause(root.pollMs)
            invalidate()
        }
    }

    // ---------- Watcher ----------

    private suspend fun watch() {
        if (inWatcher || root.watchers.isEmpty()) return
        if (now() - lastWatch < 800) return
        lastWatch = now()
        inWatcher = true
        try {
            for (w in root.watchers) {
                if (!w.enabled) continue
                if (now() - (lastFire[w.id] ?: 0L) < w.cooldownMs) continue
                if (eval(w.cond).found) {
                    lastFire[w.id] = now()
                    log("Watcher \"${w.name}\" ausgeloest")
                    try { exec(w.steps) } catch (e: ReturnSignal) { }
                }
            }
        } finally {
            inWatcher = false
        }
    }

    // ---------- Ausfuehrung ----------

    private suspend fun exec(steps: List<Step>) {
        for (s in steps) {
            if (!s.enabled) continue
            currentCoroutineContext().ensureActive()
            checkLimits()
            curStep = s
            status(s.describe())
            step(s)
            watch()
        }
    }

    private suspend fun post(s: Step) = pause(delayFor(s))

    private suspend fun step(s: Step) {
        val w = dev.width.toFloat()
        val h = dev.height.toFloat()
        when (s.type) {
            StepType.TAP -> {
                tapAt(s.x * w, s.y * h)
                log("Tippen (${(s.x * 100).toInt()}%, ${(s.y * 100).toInt()}%)")
                post(s)
            }
            StepType.LONG_PRESS -> {
                dev.tap(jit(s.x * w, w), jit(s.y * h, h), rj(s.holdMs, root.timingJitterPct))
                invalidate()
                log("Halten")
                post(s)
            }
            StepType.SWIPE -> {
                dev.swipe(jit(s.x * w, w), jit(s.y * h, h), jit(s.x2 * w, w), jit(s.y2 * h, h), rj(s.holdMs, root.timingJitterPct))
                invalidate()
                log("Wischen")
                post(s)
            }
            StepType.TAP_IMAGE -> {
                val hit = poll(s.cond, s.timeoutMs)
                if (hit.found) {
                    tapAt(hit.x, hit.y)
                    log("Bild ${s.cond.template.take(4)} gefunden (${hit.info}) -> Tap")
                    post(s)
                } else {
                    log("Nicht gefunden: ${s.cond.describe()} (${hit.info})")
                    if (s.stopOnTimeout) throw StopRequested("Bild nicht gefunden")
                }
            }
            StepType.WAIT -> { status("Warte ${s.ms}ms"); pause(delayFor(s)) }
            StepType.WAIT_COND -> {
                val hit = poll(s.cond, s.timeoutMs)
                if (hit.found) {
                    log("Bedingung erfuellt: ${s.cond.describe()} (${hit.info})")
                    post(s)
                } else {
                    log("Timeout: ${s.cond.describe()} (${hit.info})")
                    if (s.stopOnTimeout) throw StopRequested("Timeout")
                }
            }
            StepType.IF -> {
                invalidate()
                if (eval(s.cond).found) exec(s.body) else exec(s.elseBody)
            }
            StepType.LOOP -> {
                var i = 0
                try {
                    while (s.count == 0 || i < s.count) {
                        exec(s.body)
                        i++
                        delay(20)
                    }
                } catch (e: BreakLoop) {
                }
            }
            StepType.WHILE -> {
                try {
                    while (true) {
                        invalidate()
                        if (!eval(s.cond).found) break
                        exec(s.body)
                        delay(20)
                    }
                } catch (e: BreakLoop) {
                }
            }
            StepType.BREAK -> throw BreakLoop()
            StepType.CALL -> {
                val sub = Store.get(s.text)
                if (sub == null) log("Script nicht gefunden")
                else if (depth >= 8) log("Zu tief verschachtelt")
                else {
                    depth++
                    stack.add(sub.name)
                    try { exec(sub.steps) } catch (e: ReturnSignal) { } finally { depth--; stack.removeAt(stack.size - 1) }
                }
            }
            StepType.RETURN -> throw ReturnSignal()
            StepType.ENSURE -> {
                var ok = false
                var tries = 0
                val max = maxOf(s.count, 1)
                while (tries < max) {
                    invalidate()
                    if (eval(s.cond).found) { ok = true; break }
                    tries++
                    log("Sicherstellen: ${s.cond.describe()} fehlt - Versuch $tries/$max")
                    exec(s.body)
                    curStep = s
                    if (poll(s.cond, s.timeoutMs).found) { ok = true; break }
                }
                if (!ok) {
                    log("Sicherstellen fehlgeschlagen: ${s.cond.describe()}")
                    if (s.stopOnTimeout) throw StopRequested("Sicherstellen fehlgeschlagen")
                } else if (tries > 0) post(s)
            }
            StepType.SET_VAR -> vars[s.name] = s.value
            StepType.ADD_VAR -> vars[s.name] = (vars[s.name] ?: 0) + s.value
            StepType.OCR_TO_VAR -> {
                invalidate()
                val f = frame()
                if (f != null) {
                    val txt = runCatching { Ocr.read(Vision.crop(f, s.cond.region)) }.getOrDefault("")
                    val n = txt.filter { it.isDigit() }.toIntOrNull()
                    if (n != null) { vars[s.name] = n; log("${s.name} = $n") } else log("Keine Zahl erkannt (\"${txt.take(20)}\")")
                }
            }
            StepType.BACK -> { dev.back(); post(s) }
            StepType.HOME -> { dev.home(); post(s) }
            StepType.LAUNCH_APP -> {
                if (!dev.launch(s.text)) log("App nicht gefunden: ${s.text}")
                post(s)
            }
            StepType.LOG -> log(Regex("\\{(\\w+)\\}").replace(s.text) { vars[it.groupValues[1]]?.toString() ?: it.value })
            StepType.STOP -> throw StopRequested("Stop-Schritt")
        }
    }
}
