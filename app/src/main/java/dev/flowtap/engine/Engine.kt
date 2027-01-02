package dev.flowtap.engine

import android.graphics.Bitmap
import android.os.SystemClock
import dev.flowtap.data.Store
import dev.flowtap.model.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.math.abs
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

    // Haengt-Erkennung
    private var lastSig: IntArray? = null
    private var lastChangeAt = 0L
    private var stuckPending = false
    private var stuckCount = 0
    private var inRecovery = false

    private var frame: Bitmap? = null
    private var frameAt = 0L

    private fun now() = SystemClock.uptimeMillis()

    suspend fun run(script: Script, steps: List<Step> = script.steps) {
        root = script
        vars.clear(); lastFire.clear()
        startAt = now(); depth = 0; inWatcher = false; lastWatch = 0
        lastSig = null; lastChangeAt = now(); stuckPending = false; stuckCount = 0; inRecovery = false
        stack.clear(); stack.add(script.name)
        try {
            exec(steps)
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

    private var snap: List<String> = emptyList()
    private var lastBlockedY = -1f
    private var lastBlockedX = -1f
    /** Liegt der Punkt unter Bedienelementen (Joystick, Knoepfe, Minimap, Chat), kann man dort nicht aufs Spielfeld tippen */
    // Schilder mit mittlerem Wert (unter 0,86) per Text gegenpruefen: in Menschenmengen passt die Bildsuche auch auf rote Monsternamen ("Wilder Infanterist")
    private val labelCache = ArrayList<Triple<Float, Float, Pair<Long, Boolean>>>()
    private var lastHdg = -1
    private suspend fun verifyLabels(f: Bitmap, ts: List<MetinDetector.Target>): List<MetinDetector.Target> {
        val now = SystemClock.elapsedRealtime()
        labelCache.removeAll { now - it.third.first > 4000 }
        val out = ArrayList<MetinDetector.Target>()
        for (t in ts) {
            if (t.score >= 0.86f || t.lx <= 0f) { out.add(t); continue }
            val c = labelCache.firstOrNull { abs(it.first - t.lx) < 0.03f * f.width && abs(it.second - t.ly) < 0.03f * f.height }
            val ok = if (c != null) c.third.second else {
                val txt = runCatching {
                    val crop = Vision.cropRel(f, ((t.lx - 0.10f * f.width) / f.width).coerceAtLeast(0f), ((t.ly - 0.025f * f.height) / f.height).coerceAtLeast(0f), 0.20f, 0.05f)
                    Ocr.read(Bitmap.createScaledBitmap(crop, crop.width * 3, crop.height * 3, true)).lowercase()
                }.getOrNull()
                // Nur verwerfen, wenn eindeutig ein Monstername gelesen wird (Metin-Schilder werden von der Texterkennung oft verstuemmelt gelesen)
                val good = txt == null || listOf("wilde", "infant", "bogens", "gener", "soldat", "ergeb", "schwarzw", "sturm", "boser", "böser").none { txt.contains(it) }
                labelCache.add(Triple(t.lx, t.ly, Pair(now, good)))
                if (!good) log("Schild verworfen (Monstername gelesen: \"${txt?.replace("\n", " ")?.take(28)}\", Wert ${"%.2f".format(t.score)})")
                good
            }
            if (ok) out.add(t)
        }
        return out
    }

    private fun blockedByUi(px: Float, py: Float, w: Int, h: Int): Boolean {
        val x = px / w; val y = py / h
        // Bedienelemente als Ellipsen (Mitte x, y, Radius x, y in Bruchteilen der Bildgroesse): Joystick, Sattel, Hand, "Hinzufuegen", Skill-Raster, Angriff
        val ui = floatArrayOf(
            0.130f, 0.727f, 0.063f, 0.139f,
            0.617f, 0.630f, 0.032f, 0.070f, 0.692f, 0.630f, 0.032f, 0.070f, 0.848f, 0.623f, 0.034f, 0.075f,
            0.596f, 0.774f, 0.033f, 0.072f, 0.659f, 0.774f, 0.033f, 0.072f, 0.723f, 0.774f, 0.033f, 0.072f, 0.786f, 0.774f, 0.033f, 0.072f,
            0.596f, 0.914f, 0.033f, 0.072f, 0.659f, 0.914f, 0.033f, 0.072f, 0.723f, 0.914f, 0.033f, 0.072f, 0.786f, 0.914f, 0.033f, 0.072f,
            0.916f, 0.790f, 0.056f, 0.125f)
        var i = 0
        while (i < ui.size) {
            val dx = (x - ui[i]) / ui[i + 2]; val dy = (y - ui[i + 1]) / ui[i + 3]
            if (dx * dx + dy * dy < 1f) return true
            i += 4
        }
        // Minimap/Menue oben rechts, Spielerfenster oben links, Joystick-Flaeche links unten, Chat unten, Bildraender (Stein halb abgeschnitten)
        return (x > 0.70f && y < 0.42f) || (x < 0.18f && y < 0.30f) || (x < 0.20f && y > 0.55f) || (x in 0.17f..0.68f && y > 0.76f) /* Chat-Vorschau unten Mitte: Doppeltipp oeffnet den Chat */ || y > 0.88f || x < 0.035f || x > 0.965f
    }

    private fun norm(t: String) = Txt.norm(t)

    /** Textzeilen im Bereich mit Mittelpunkt in Bildschirm-Pixeln */
    private suspend fun textLines(r: Region): List<Pair<String, Pair<Float, Float>>> {
        val f = frame() ?: return emptyList()
        val rc = Vision.rect(f, r.x, r.y, r.w, r.h)
        val res = runCatching { Ocr.recognize(Vision.crop(f, r)) }.getOrNull() ?: return emptyList()
        return res.textBlocks.flatMap { it.lines }.mapNotNull { ln ->
            val bb = ln.boundingBox ?: return@mapNotNull null
            ln.text to Pair(rc.left + bb.exactCenterX(), rc.top + bb.exactCenterY())
        }
    }

    private suspend fun frame(): Bitmap? {
        val f = frame
        if (f != null && now() - frameAt < 60) return f
        val n = if (Live.visible || Live.capHook != null) {
            // Vorschau und Flyover kurz ausblenden, damit ihre Kreise und Texte nicht mit erkannt werden
            Live.capturing = true
            delay(if (Live.capHook != null) 80 else 45)
            try { dev.screenshot() } finally { Live.capturing = false }
        } else dev.screenshot()
        frame = n
        frameAt = now()
        if (n != null) { trackChange(n); Store.saveLastFrame(n) }
        return n
    }

    /** Merkt sich, wann sich der Bildschirm zuletzt veraendert hat (24x24-Abdruck) */
    private fun trackChange(f: Bitmap) {
        val sm = Bitmap.createScaledBitmap(f, 24, 24, false)
        val px = IntArray(24 * 24)
        sm.getPixels(px, 0, 24, 0, 0, 24, 24)
        val prev = lastSig
        var changed = prev == null
        if (prev != null) {
            var d = 0L
            for (i in px.indices) {
                val a = px[i]; val b = prev[i]
                d += abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) + abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
            }
            changed = d / (px.size * 3) > 4
        }
        lastSig = px
        if (changed) lastChangeAt = now()
        else if (root.stuckSec > 0 && !stuckPending && now() - lastChangeAt > root.stuckSec * 1000L) stuckPending = true
    }

    // Variablen: Namen mit "$" sind global (bleiben gespeichert)
    private fun getVar(n: String): Int = if (n.startsWith("$")) Store.global(n) else vars[n] ?: 0
    private fun setVar(n: String, v: Int) { if (n.startsWith("$")) Store.setGlobal(n, v) else vars[n] = v }

    private fun invalidate() { frameAt = 0 }

    private suspend fun checkLimits() {
        if (root.maxRuntimeSec > 0 && now() - startAt > root.maxRuntimeSec * 1000L) throw StopRequested("Max-Laufzeit erreicht")
        if (stuckPending && !inRecovery) {
            stuckPending = false
            lastChangeAt = now()
            lastSig = null
            val m = Store.get(root.stuckModule)
            if (m == null || ++stuckCount > 5) throw StopRequested("Bildschirm haengt seit ${root.stuckSec}s")
            log("Bildschirm haengt - starte Baustein ${m.name} ($stuckCount/5)")
            inRecovery = true
            try { exec(m.steps) } catch (e: ReturnSignal) { } finally { inRecovery = false }
        }
    }

    private val host = object : ShopHost {
        override suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) { dev.swipe(x1, y1, x2, y2, ms); invalidate() }
        override fun back() { dev.back() }
        override val width get() = dev.width
        override val height get() = dev.height
        override suspend fun lines(r: Region) = textLines(r)
        override suspend fun frame() = this@Engine.frame()
        override fun invalidate() = this@Engine.invalidate()
        override suspend fun tap(x: Float, y: Float) = tapAt(x, y)
        override suspend fun pause(ms: Long) = this@Engine.pause(ms)
        override fun log(msg: String) = this@Engine.log(msg)
        override fun fail(msg: String) { RunRecorder.fail(msg, frame) }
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

    private suspend fun loopPause(s: Step) {
        val extra = if (s.pauseRandMs > 0) Random.nextLong(0, s.pauseRandMs + 1) else 0L
        val p = rj(s.pauseMs + extra, root.timingJitterPct)
        if (p > 0) pause(p) else delay(20)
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

    private fun failLog(msg: String) { log(msg); RunRecorder.fail(msg, frame) }

    private suspend fun tapAt(px: Float, py: Float) {
        Live.ripple(px / dev.width, py / dev.height)
        dev.tap(jit(px, dev.width.toFloat()), jit(py, dev.height.toFloat()), 40L + Random.nextInt(0, 40))
        invalidate()
    }

    // ---------- Bedingungen ----------

    private suspend fun eval(c: Cond): Hit {
        val h = when (c.type) {
            CondType.IMAGE -> {
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                var best: Vision.Found? = null
                var bestTpl: Bitmap? = null
                var bestId = ""
                var any = false
                val heal = root.selfHeal && !c.negate
                for (id in c.templateIds().flatMap { listOf(it) + (healed[it] ?: emptyList()) }) {
                    val tpl = Store.template(id) ?: continue
                    any = true
                    // die teure Heilungs-Suche hoechstens alle 1,5 s je Bild
                    val canHeal = heal && now() - (lastHeal[id] ?: 0L) > 1500
                    val m = Vision.findRobust(f, tpl, c.region, c.threshold, canHeal)
                    if (canHeal) lastHeal[id] = now()
                    if (m != null && (best == null || m.score > best.score)) { best = m; bestTpl = tpl; bestId = id }
                }
                if (!any) return Hit(false, info = "Template fehlt")
                val b = best
                if (b == null) Hit(false, info = "-")
                else {
                    if (b.healed) refresh(f, bestTpl!!, bestId, b)
                    Hit(true, b.cx, b.cy, "%.2f".format(b.score) + if (b.healed) " (${b.method})" else "")
                }
            }
            CondType.NODE -> {
                val n = dev.findNode(c.text, c.viewId)
                if (n == null) Hit(false, info = "Element nicht da") else Hit(true, n.cx, n.cy, n.text.take(24))
            }
            CondType.MOTION -> {
                invalidate()
                val a = frame() ?: return Hit(false, info = "kein Screenshot")
                delay(320)
                invalidate()
                val b = frame() ?: return Hit(false, info = "kein Screenshot")
                val rc = Vision.rect(b, c.region.x, c.region.y, c.region.w, c.region.h)
                val ratio = Vision.motion(a, b, android.graphics.RectF(rc.left.toFloat(), rc.top.toFloat(), rc.right.toFloat(), rc.bottom.toFloat()))
                val thr = if (c.threshold in 0.01f..0.6f) c.threshold else 0.10f
                Hit(ratio >= thr, info = "Bewegung ${(ratio * 100).toInt()}%")
            }
            CondType.GLOW -> {
                // Metin per Namensschild-Bild + Stein darunter (siehe MetinDetector)
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                val tpl = Store.asset("metin_label") ?: return Hit(false, info = "Vorlage metin_label fehlt")
                // Liegt ein Metin nur unter Chat/Knoepfen, merken wir uns das in den Variablen blk (1/0), blky (Hoehe in %) und blkworse (1 = tiefer als beim letzten Mal)
                var blockedX = -1f; var blockedY = -1f
                val ts0 = runCatching {
                    MetinDetector.find(f, tpl, { x, y -> blockedByUi(x, y, f.width, f.height) },
                        { x, y -> if (blockedY < 0f) { blockedX = x / f.width; blockedY = y / f.height }; log("Metin liegt unter einem Bedienelement - Kamera muss anders stehen") })
                }.getOrDefault(emptyList())
                val ts = verifyLabels(f, ts0)
                if (ts.isEmpty() && blockedY >= 0f) {
                    // blkmode 1 = Metin ganz unten (Chat): Kamera neigen; 0 = Metin unter Knoepfen/Rand: seitlich drehen, bis er Richtung Bildmitte-links kommt
                    val pitch = blockedY > 0.84f || (blockedX in 0.15f..0.70f && blockedY > 0.74f)
                    setVar("blk", 1); setVar("blky", (blockedY * 100).toInt()); setVar("blkx", (blockedX * 100).toInt()); setVar("blkmode", if (pitch) 1 else 0)
                    val worse = lastBlockedY >= 0f && (if (pitch) blockedY > lastBlockedY + 0.005f else Math.abs(blockedX - 0.40f) > Math.abs(lastBlockedX - 0.40f) + 0.01f)
                    setVar("blkworse", if (worse) 1 else 0)
                    lastBlockedX = blockedX; lastBlockedY = blockedY
                } else { setVar("blk", 0); setVar("blkworse", 0); lastBlockedY = -1f }
                // Minikarte: Metin-Punkte (nur Protokoll und Variablen mm/mmgrad/mmdist, noch ohne Einfluss auf den Ablauf)
                val mm = runCatching { MetinDetector.minimapDots(f) }.getOrDefault(emptyList())
                val mmTxt = if (mm.isEmpty()) "Karte: kein Punkt" else "Karte: " + mm.joinToString(" / ") { "${it.bearing.toInt()} Grad, Abstand ${"%.2f".format(it.dist)}" }
                setVar("mm", mm.size)
                mm.minByOrNull { it.dist }?.let { setVar("mmgrad", it.bearing.toInt()); setVar("mmdist", (it.dist * 100).toInt()) }
                val t = ts.firstOrNull() ?: run { RunRecorder.view(f, " (bestes Schild ${"%.2f".format(MetinDetector.lastBest)}, $mmTxt)"); return Hit(false, info = "kein Metin sichtbar") }
                RunRecorder.shot((if (t.aura) "Metin-Aura" else "Metin-Schild ${"%.2f".format(t.score)}") + (if (t.stoneFound) " -> Stein" else " (kein Stein gefunden, Schaetzung)") + ", $mmTxt", f, t.x, t.y)
                Hit(true, t.x, t.y, if (t.aura) "Metin-Aura" else "Metin-Schild + Stein")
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
                val res = runCatching { Ocr.recognize(Vision.crop(f, c.region)) }.getOrNull()
                val txt = res?.text.orEmpty()
                val ok = txt.contains(c.text, ignoreCase = c.ignoreCase)
                val r = Vision.rect(f, c.region.x, c.region.y, c.region.w, c.region.h)
                // Tippposition = Mitte der Zeile mit dem Text (sonst Mitte des Bereichs)
                val bb = res?.textBlocks?.flatMap { it.lines }?.firstOrNull { it.text.contains(c.text, ignoreCase = c.ignoreCase) }?.boundingBox
                val px = if (ok && bb != null) r.left + bb.exactCenterX() else r.exactCenterX()
                val py = if (ok && bb != null) r.top + bb.exactCenterY() else r.exactCenterY()
                Hit(ok, px, py, txt.replace("\n", " ").take(30))
            }
            CondType.VAR -> {
                val a = getVar(c.varName)
                // text = Name einer zweiten Variable: dann wird mit ihr statt mit "value" verglichen
                val b = if (c.text.isNotBlank()) getVar(c.text) else c.value
                val ok = when (c.op) {
                    "==" -> a == b
                    "!=" -> a != b
                    "<" -> a < b
                    ">" -> a > b
                    "<=" -> a <= b
                    ">=" -> a >= b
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

    private val healed = HashMap<String, List<String>>()
    private val lastHeal = HashMap<String, Long>()

    /** Geheilter Treffer: Bild in der neuen Form als Alternative speichern, damit es beim naechsten Mal normal passt */
    private fun refresh(f: Bitmap, tpl: Bitmap, oldId: String, m: Vision.Found) {
        if ((healed[oldId]?.size ?: 0) >= 3) return
        val win = Vision.window(f, tpl, m) ?: return
        val nid = Store.saveTemplate(win)
        healed[oldId] = (healed[oldId] ?: emptyList()) + nid
        Store.addAlternative(oldId, nid)
        log("Selbstheilung: Bild neu gefunden (${m.method}, ${"%.2f".format(m.score)}). Neue Variante gespeichert.")
    }

    private suspend fun poll(c: Cond, timeoutMs: Long): Hit {
        val t0 = now()
        val end = t0 + timeoutMs
        val me = curStep
        Live.searchStart = Live.now(); Live.searchEnd = Live.searchStart + timeoutMs; Live.searching = true
        while (true) {
            val h = eval(c)
            if (h.found || now() >= end) { Live.searching = false; return h }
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
        for ((idx, s) in steps.withIndex()) {
            if (!s.enabled) continue
            currentCoroutineContext().ensureActive()
            checkLimits()
            curStep = s
            Live.queue = Live.build(steps, idx)
            status(s.describe())
            step(s)
            watch()
        }
    }

    private suspend fun post(s: Step) {
        val d = delayFor(s)
        Live.waitStart = Live.now(); Live.waitEnd = Live.waitStart + d
        pause(d)
    }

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
                Live.ripple(s.x, s.y)
                dev.tap(jit(s.x * w, w), jit(s.y * h, h), rj(s.holdMs, root.timingJitterPct))
                invalidate()
                log("Halten")
                post(s)
            }
            StepType.COMBO -> {
                if (s.x >= 0f) Live.ripple(s.x, s.y)
                Live.ripple(s.x2, s.y2)
                dev.combo(if (s.x >= 0f) s.x * w else -1f, s.y * h, s.holdMs, s.x2 * w, s.y2 * h, s.count)
                invalidate()
                log("Halten + ${s.count}x tippen")
                post(s)
            }
            StepType.SWIPE -> {
                if (s.text == "joy") {
                    // Joystick in Richtung des zuletzt blockierten Metins (Variablen blkx/blky in %): Figur steht etwa bei (0,50 / 0,55)
                    val jx = 0.130f * w; val jy = 0.727f * h
                    var dx = (getVar("blkx") / 100f - 0.50f) * w; var dy = (getVar("blky") / 100f - 0.55f) * h
                    val len = Math.sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                    if (len < 20f) { dx = 0f; dy = -1f } else { dx /= len; dy /= len }
                    val reach = 0.055f * w
                    log("Joystick: ${(dx * 100).toInt()}/${(dy * 100).toInt()} fuer ${s.holdMs} ms")
                    dev.swipe(jx, jy, jx + dx * reach, jy + dy * reach, s.holdMs)
                    invalidate(); post(s)
                    return
                }
                Live.ripple(s.x, s.y)
                dev.swipe(jit(s.x * w, w), jit(s.y * h, h), jit(s.x2 * w, w), jit(s.y2 * h, h), rj(s.holdMs, root.timingJitterPct))
                invalidate()
                // Eichung: Blickrichtung laut Minikarte-Pfeil nach dem Wischen (Grad pro Wischweite ermitteln)
                val hd = runCatching { delay(350); frame()?.let { MetinDetector.minimapHeading(it) } }.getOrNull()
                if (hd != null) {
                    val d = if (lastHdg >= 0) ((hd - lastHdg + 540) % 360) - 180 else 0
                    log("Wischen (Blick $hd Grad, Aenderung ${if (d >= 0) "+" else ""}$d, Wischweite ${"%.2f".format(Math.abs(s.x2 - s.x))})")
                    lastHdg = hd; setVar("hdg", hd)
                } else log("Wischen")
                post(s)
            }
            StepType.TAP_IMAGE -> {
                val hit = poll(s.cond, s.timeoutMs)
                if (hit.found) {
                    repeat(s.count.coerceIn(1, 5)) { i ->
                        if (i > 0) delay(110)
                        // text = "x0.96": waagerechte Position fest vorgeben (z.B. X-Knopf in der Zeile eines Textes)
                        val tx = if (s.text.startsWith("x")) s.text.drop(1).toFloatOrNull()?.let { it * w } else null
                        // text = "o-0.10,0.12": Versatz zum Treffer in Bruchteilen von Breite/Hoehe (z.B. Inventarplatz relativ zum Titel)
                        val off = if (s.text.startsWith("o")) s.text.drop(1).split(",").mapNotNull { it.trim().toFloatOrNull() } else emptyList()
                        if (off.size == 2) tapAt(hit.x + off[0] * w, hit.y + off[1] * h)
                        else tapAt(tx ?: hit.x, hit.y + s.value / 1000f * h)
                    }
                    log("Bild ${s.cond.template.take(4)} gefunden (${hit.info}) -> Tap")
                    post(s)
                } else {
                    failLog("Nicht gefunden: ${s.cond.describe()} (${hit.info})")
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
                        if (s.count == 0 || i < s.count) loopPause(s) else delay(20)
                    }
                } catch (e: BreakLoop) {
                }
            }
            StepType.WHILE -> {
                try {
                    val wEnd = if (s.value > 0) now() + s.value * 1000L else Long.MAX_VALUE
                    while (true) {
                        invalidate()
                        if (!eval(s.cond).found || now() > wEnd) break
                        exec(s.body)
                        loopPause(s)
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
            StepType.SET_VAR -> setVar(s.name, s.value)
            StepType.ADD_VAR -> setVar(s.name, getVar(s.name) + s.value)
            StepType.OCR_TO_VAR -> {
                invalidate()
                val f = frame()
                if (f != null) {
                    val txt = runCatching { Ocr.read(Vision.crop(f, s.cond.region)) }.getOrDefault("")
                    var digits = txt.filter { it.isDigit() }
                    // Prozentanzeige: das %-Zeichen wird oft als Ziffer gelesen -> nur die ersten 2 Ziffern (oder 100)
                    if (s.text == "pct" && digits.length > 2) digits = if (digits.startsWith("100")) "100" else digits.take(2)
                    val n = digits.toIntOrNull()
                    if (n != null) { setVar(s.name, n); log("${s.name} = $n") } else log("Keine Zahl erkannt (\"${txt.take(20)}\")")
                }
            }
            StepType.INV_CLEAN -> { InventoryCleaner(host).run(); post(s) }
            StepType.SHOP_SCAN -> { ShopScanner(host, s.count, s.text).run(); post(s) }
            StepType.SNAP_TEXT -> {
                invalidate()
                snap = textLines(s.cond.region).map { norm(it.first) }
                log("Texte gemerkt: ${snap.size}")
            }
            StepType.TAP_NEW -> {
                val ignore = s.cond.text.lowercase().split(",").map { it.trim() }.filter { it.isNotEmpty() } + listOf("beleb") // Tot-Fenster ("Im Dorf wiederbeleben") ist nie Beute
                var n = 0
                while (n < s.count.coerceAtLeast(1)) {
                    invalidate()
                    val rest = snap.toMutableList()
                    val fresh = textLines(s.cond.region).firstOrNull { l ->
                        val t = norm(l.first)
                        if (t in rest) { rest.remove(t); false } else t.length >= 3 && t.any { it.isLetter() } && ignore.none { t.contains(it) } && !Regex("^[A-Za-z]{0,2}[.:]?\\s*\\d{1,2}\\s*[A-Za-z\u00C4\u00D6\u00DC\u00E4\u00F6\u00FC]").containsMatchIn(l.first.trim()) && !(t.contains("yang") && t.any { it.isDigit() })
                    }
                    if (fresh == null) { if (n == 0) log("Nichts Neues gefunden"); break }
                    snap = snap + norm(fresh.first)
                    log("Neu: \"${fresh.first.take(24)}\" -> hin und aufheben")
                    tapAt(fresh.second.first, fresh.second.second)
                    pause(s.ms)
                    Live.ripple(s.x, s.y)
                    // schnell mehrfach Aufheben (Standard 6x in ca. 1,7 s), ohne zu warten
                    val k = if (s.value > 0) s.value else 6
                    dev.combo(-1f, 0f, k * 280L + 150, s.x * w, s.y * h, k)
                    invalidate()
                    n++
                }
            }
            StepType.TYPE_TEXT -> {
                if (!dev.typeText(s.text)) log("Kein fokussiertes Eingabefeld gefunden")
                post(s)
            }
            StepType.PINCH -> {
                dev.pinch(jit(s.x * w, w), jit(s.y * h, h), s.x2 * w, s.y2 * h, rj(s.holdMs, root.timingJitterPct))
                invalidate()
                log("Zoomen")
                post(s)
            }
            StepType.BACK -> { dev.back(); post(s) }
            StepType.HOME -> { dev.home(); post(s) }
            StepType.LAUNCH_APP -> {
                if (!dev.launch(s.text)) log("App nicht gefunden: ${s.text}")
                post(s)
            }
            StepType.LOG -> log(Regex("\\{(\\$?\\w+)\\}").replace(s.text) { getVar(it.groupValues[1]).toString() })
            StepType.STOP -> throw StopRequested("Stop-Schritt")
        }
    }
}
