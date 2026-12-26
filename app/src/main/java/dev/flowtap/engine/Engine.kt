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
    /** Liegt der Punkt unter Bedienelementen (Joystick, Knoepfe, Minimap, Chat), kann man dort nicht aufs Spielfeld tippen */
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
        return (x > 0.70f && y < 0.42f) || (x < 0.18f && y < 0.30f) || y > 0.90f
    }

    private fun norm(t: String) = t.lowercase().filter { it.isLetterOrDigit() }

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

    private fun lev(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length)
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length]
    }

    /** Text enthaelt den Namen - auch mit 1-2 OCR-Tippfehlern (z.B. "Kupferohringe") */
    private fun fuzzyHas(t: String, key: String): Boolean {
        if (t.contains(key)) return true
        if (key.length < 6) return false
        val tol = if (key.length >= 10) 2 else 1
        for (len in key.length - tol..key.length + tol) {
            if (len <= 0 || len > t.length) continue
            for (i in 0..t.length - len) if (lev(t.substring(i, i + len), key) <= tol) return true
        }
        return false
    }

    private suspend fun inventoryClean() {
        val keep = Store.keepItems.value.map { norm(it) }.filter { it.isNotEmpty() }
        invalidate()
        val title = textLines(Region(0.55f, 0.04f, 0.45f, 0.34f)).firstOrNull { norm(it.first).contains("inventar") }
        if (title == null) { log("Inventar nicht offen - Aufraeumen uebersprungen"); return }
        var tx = title.second.first; var ty = title.second.second
        val W = dev.width.toFloat(); val H = dev.height.toFloat()
        tapAt(tx - 0.002f * W, ty + 0.056f * H); pause(500)
        invalidate(); RunRecorder.fail("Inventar-Diagnose (Titel bei ${(tx / W * 100).toInt()}%/${(ty / H * 100).toInt()}%)", frame())
        var dropped = 0; var kept = 0
        // Items, die mehrere Felder untereinander belegen (Spieß = 3): die Felder darunter nicht nochmal antippen
        val skipUntil = IntArray(6) { -1 }
        var noPopup = 0
        val tall = mapOf("guisarme" to 3)
        loop@ for (r in 0 until 8) for (c in 0 until 6) {
            if (r <= skipUntil[c]) continue
            if (c == 0 && r > 0) {
                // Fenster noch da und nicht verrutscht? Sonst abbrechen, statt ins Spiel zu tippen
                invalidate()
                val t2 = textLines(Region(0.45f, 0.02f, 0.55f, 0.40f)).firstOrNull { norm(it.first).contains("inventar") }
                if (t2 == null) { log("Inventar-Fenster weg - Aufraeumen abgebrochen"); break@loop }
                tx = t2.second.first; ty = t2.second.second
            }
            val cx = tx + (-0.1013f + c * 0.0386f) * W
            val cy = ty + (0.122f + r * 0.0838f) * H
            invalidate()
            val f = frame() ?: continue
            if (!Vision.slotFilled(f, cx / W, cy / H, 0.0386f, 0.0838f)) continue
            // Gelernte Item-Bilder: passt das Symbol, bleibt das Item ohne Antippen
            val crop = Vision.slotCrop(f, cx / W, cy / H, 0.0386f, 0.0838f)
            val icon = if (crop == null) null else Store.keepIcons.value.firstOrNull { ic ->
                Store.keepIconBitmap(ic.first)?.let { Vision.iconScore(crop, it) >= 0.80 } == true
            }
            if (icon != null) {
                kept++
                log("Inventar: behalten (Bild) Platz ${c + 1}/${r + 1}")
                skipUntil[c] = r + icon.second - 1
                continue
            }
            tapAt(cx, cy); pause(550); invalidate()
            val lines = textLines(Region(0.25f, 0.10f, 0.50f, 0.78f))
            val fall = lines.firstOrNull { norm(it.first).contains("fallenlassen") }
            if (fall == null) {
                log("Platz ${c + 1}/${r + 1}: kein Popup")
                if (++noPopup == 3) { RunRecorder.fail("Inventar: dreimal kein Popup", frame()); log("Inventar: kein Popup - Aufraeumen abgebrochen"); break@loop }
                continue
            }
            noPopup = 0
            // Item-Name steht im oberen Teil des Popups (Mitte), X-Knopf in derselben Zeile rechts
            val named = lines.filter { it.second.second < fall.second.second - 0.25f * H && it.second.first in 0.30f * W..0.70f * W }
            val hit = named.firstOrNull { l -> val t = norm(l.first); keep.any { fuzzyHas(t, it) } }
            if (hit == null && named.none { norm(it.first).length >= 4 }) {
                log("Platz ${c + 1}/${r + 1}: Name nicht lesbar - nicht gedroppt")
                tapAt(0.603f * W, (named.firstOrNull()?.second?.second ?: (fall.second.second - 0.37f * H))); pause(450)
                continue
            }
            if (hit != null) {
                kept++
                log("Inventar: behalten \"${hit.first.take(24)}\"")
                tapAt(0.603f * W, hit.second.second); pause(450)
                val hn = norm(hit.first)
                skipUntil[c] = r + ((tall.entries.firstOrNull { hn.contains(it.key) }?.value ?: 1) - 1)
            } else {
                dropped++
                log("Inventar: droppe \"${(named.firstOrNull()?.first ?: "?").take(24)}\"")
                tapAt(fall.second.first, fall.second.second); pause(700); invalidate()
                val ja = textLines(Region(0.25f, 0.45f, 0.50f, 0.40f)).firstOrNull { norm(it.first) == "ja" }
                if (ja != null) tapAt(ja.second.first, ja.second.second) else tapAt(0.422f * W, 0.688f * H)
                pause(800)
            }
        }
        log("Inventar aufgeraeumt: $dropped gedroppt, $kept behalten")
        invalidate()
        textLines(Region(0.55f, 0.04f, 0.45f, 0.34f)).firstOrNull { norm(it.first).contains("inventar") }?.let {
            tapAt(it.second.first + 0.0986f * W, it.second.second); pause(600)
        }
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
                val f = frame() ?: return Hit(false, info = "kein Screenshot")
                val rc = Vision.rect(f, c.region.x, c.region.y, c.region.w, c.region.h)
                val rf = android.graphics.RectF(rc.left.toFloat(), rc.top.toFloat(), rc.right.toFloat(), rc.bottom.toFloat())
                // Metin per Namensschild-BILD ("Metin der ..." immer gleiche rote Schrift): keine Texterkennung, keine Farb-/Flackerraten
                val lblTpl = if (norm(c.text) == "metin") Store.asset("metin_label") else null
                if (lblTpl != null) {
                    val labs = runCatching { Vision.metinLabels(f, lblTpl) }.getOrDefault(emptyList())
                        .sortedBy { kotlin.math.abs(it.first - f.width / 2f) }
                    if (labs.isEmpty()) return Hit(false, info = "kein Metin-Schild")
                    for (lb in labs) {
                        val st = runCatching { Vision.stoneBelow(f, lb.first, lb.second) }.getOrNull()
                        val px = st?.first ?: lb.first
                        val py = st?.second ?: (lb.second + 0.10f * f.height)
                        if (blockedByUi(px, py, f.width, f.height)) { log("Metin liegt unter einem Bedienelement - Kamera muss anders stehen"); continue }
                        RunRecorder.shot("Metin-Schild ${"%.2f".format(lb.third)}" + (if (st == null) " (kein Stein gefunden, Schaetzung)" else " -> Stein"), f, px, py)
                        return Hit(true, px, py, "Metin-Schild + Stein")
                    }
                    return Hit(false, info = "Metin verdeckt")
                }
                // Eigene Figur samt Schwert-Leuchten: aus dem eigenen Namensschild ("Lv: 18 Held To") abgeleitet, sonst Standardbox
                val allLines = textLines(Region(0f, 0.08f, 1f, 0.66f))
                val own = allLines.firstOrNull { val t = norm(it.first); t.contains("held") || t.contains("heid") }
                val W0 = f.width.toFloat(); val H0 = f.height.toFloat()
                val excl = if (own != null) android.graphics.RectF(own.second.first - 0.15f * W0, own.second.second - 0.10f * H0, own.second.first + 0.18f * W0, own.second.second + 0.52f * H0)
                           else android.graphics.RectF(0.37f * W0, 0.18f * H0, 0.60f * W0, 0.80f * H0)
                if (c.text.isNotBlank()) {
                    // 1. Stufe: Namensschild ("Metin ...") per Texterkennung, darunter den Stein suchen
                    val key = norm(c.text)
                    val labels = allLines.filter { norm(it.first).contains(key) }
                        .sortedBy { kotlin.math.abs(it.second.first - f.width / 2f) }
                    for (lb in labels) {
                        val st = runCatching { Vision.stoneBelow(f, lb.second.first, lb.second.second) }.getOrNull()
                        val px = st?.first ?: lb.second.first
                        val py = st?.second ?: (lb.second.second + 0.10f * f.height)
                        if (blockedByUi(px, py, f.width, f.height)) { log("Metin liegt unter einem Bedienelement - Kamera muss anders stehen"); continue }
                        RunRecorder.shot("Name '${lb.first.take(24)}'" + (if (st == null) " (kein Stein gefunden, Schaetzung)" else " -> Stein"), f, px, py)
                        return Hit(true, px, py, "Namensschild + Stein")
                    }
                }
                val minA = if (c.threshold in 0.0001f..0.02f) c.threshold else 0.0012f
                fun glows(bm: android.graphics.Bitmap): List<Triple<Float, Float, Float>> = runCatching {
                    // Im Namensmodus zaehlt Gold nur bei sehr grossen Flecken (Metin direkt vor der Figur, Schild ausserhalb des Bildes)
                    Vision.glowAll(bm, rf, minA, c.text.isBlank(), excl) + (if (c.text.isNotBlank()) Vision.glowAll(bm, rf, 0.02f, true, excl) else emptyList())
                }.getOrDefault(emptyList())
                // Mehrere Bilder im Abstand von 150 ms: Metin-Auren flackern am selben Ort (Farbe egal), Glueckwuermchen sind duenne Punktspuren
                val frames = arrayListOf(f)
                repeat(3) { delay(150); invalidate(); frame()?.let { frames.add(it) } }
                if (frames.size < 3) return Hit(false, info = "zu wenige Bilder")
                val fl = runCatching { Vision.flicker(frames, rf, excl) }.getOrDefault(emptyList())
                val fhit = fl.firstOrNull { !blockedByUi(it.first, it.second, f.width, f.height) }
                if (fhit != null) {
                    RunRecorder.shot("Flackernde Aura (${(fhit.third * 1000).toInt()} Promille)", f, fhit.first, fhit.second)
                    return Hit(true, fhit.first, fhit.second, "Flackernde Aura")
                }
                val l1 = glows(f)
                if (l1.isEmpty()) return Hit(false, info = "nichts leuchtet")
                val f2 = frames.last()
                val l2 = glows(f2)
                // Schadenszahlen steigen auf und verblassen, Metins stehen fest: Position auf 1,5 % der Bildbreite und aehnliche Groesse verlangen
                val tol = f2.width * 0.015f
                val stable = l2.firstOrNull { q -> !blockedByUi(q.first, q.second, f2.width, f2.height) && l1.any { p ->
                    kotlin.math.abs(p.first - q.first) <= tol && kotlin.math.abs(p.second - q.second) <= tol && q.third in p.third * 0.6f..p.third * 1.6f } }
                if (stable == null) Hit(false, info = "Leuchten bewegt sich (kein Metin)") else { RunRecorder.shot("Leuchtfleck (Farbe)", f2, stable.first, stable.second); Hit(true, stable.first, stable.second, "Leuchten (steht still)") }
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
                Live.ripple(s.x, s.y)
                dev.swipe(jit(s.x * w, w), jit(s.y * h, h), jit(s.x2 * w, w), jit(s.y2 * h, h), rj(s.holdMs, root.timingJitterPct))
                invalidate()
                log("Wischen")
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
            StepType.INV_CLEAN -> { inventoryClean(); post(s) }
            StepType.SNAP_TEXT -> {
                invalidate()
                snap = textLines(s.cond.region).map { norm(it.first) }
                log("Texte gemerkt: ${snap.size}")
            }
            StepType.TAP_NEW -> {
                val ignore = s.cond.text.lowercase().split(",").map { it.trim() }.filter { it.isNotEmpty() }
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
