package dev.flowtap.engine

import android.graphics.Bitmap
import dev.flowtap.data.Shop
import dev.flowtap.data.ShopDb
import dev.flowtap.data.ShopItem
import dev.flowtap.model.Region
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Was der Shop-Scanner zusaetzlich zum Inventar-Host braucht */
interface ShopHost : InventoryHost {
    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long)
    fun back()
}

/** Erkennung der blauen Spieler-Staende (Yang-Shops) im Bild */
object ShopVision {
    /** Mittelpunkte blauer Stoffflaechen (Bildpixel); gelbe/orange Staende (Sonderwaehrung) werden nicht erfasst */
    fun blueStalls(f: Bitmap): List<Pair<Float, Float>> {
        Vision.ensure()
        val rgba = Mat(); Utils.bitmapToMat(f, rgba)
        val rgb = Mat(); Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        val hsv = Mat(); Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        val m = Mat(); Core.inRange(hsv, Scalar(100.0, 90.0, 110.0), Scalar(128.0, 255.0, 255.0), m)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(9.0, 9.0))
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, k)
        val lab = Mat(); val st = Mat(); val ce = Mat()
        val n = Imgproc.connectedComponentsWithStats(m, lab, st, ce)
        val out = ArrayList<Pair<Float, Float>>()
        val sc = f.width / 2576f
        for (i in 1 until n) {
            val a = st.get(i, Imgproc.CC_STAT_AREA)[0] * (1f / (sc * sc))
            if (a < 350 || a > 9000) continue
            out += ce.get(i, 0)[0].toFloat() to ce.get(i, 1)[0].toFloat()
        }
        listOf(rgba, rgb, hsv, m, k, lab, st, ce).forEach { it.release() }
        return out
    }

    /** Goldene Pfeilspitze (Spielerposition) im Kartenbild: Schwerpunkt goldgelber Pixel, null wenn unklar */
    fun goldCenter(f: Bitmap, region: android.graphics.RectF): Pair<Float, Float>? {
        var n = 0; var sx = 0.0; var sy = 0.0
        val x0 = (region.left * f.width).toInt(); val x1 = (region.right * f.width).toInt()
        val y0 = (region.top * f.height).toInt(); val y1 = (region.bottom * f.height).toInt()
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) {
            val p = f.getPixel(x, y); val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
            if (r > 195 && g > 150 && b < 135 && r - b > 90 && g - b > 35) { n++; sx += x; sy += y }
            x += 2 }; y += 2 }
        return if (n in 6..4000) ((sx / n / f.width).toFloat() to (sy / n / f.height).toFloat()) else null
    }
}

/**
 * Shop-Scanner (Markt): laeuft per Joystick gezielt ueber die Marktkarte (eigene Position = goldener Pfeil auf der grossen Karte, M),
 * drueckt neben Staenden "Aktivieren", liest Besitzer, Items, Stack, Preise und Boni und speichert alles in [ShopDb].
 * Gelbe Shops (offizielle Verkaufsmeldung) werden uebersprungen.
 */
class ShopScanner(private val g: ShopHost, private val maxShops: Int, private val opts: String) {
    private val withMap = !opts.contains("nomap")
    private fun opt(k: String, d: Int) = Regex("\\b$k=(\\d+)").find(opts)?.groupValues?.get(1)?.toIntOrNull() ?: d
    private val W get() = g.width.toFloat()
    private val H get() = g.height.toFloat()
    private val seen = HashSet<String>()
    private var mapShots = 0
    private val titleRow = Region(0.17f, 0.11f, 0.40f, 0.10f)
    private val popupReg = Region(0.36f, 0.04f, 0.285f, 0.88f)
    private val MAPR = android.graphics.RectF(0.745f, 0.225f, 0.965f, 0.93f)
    private val MAPTITLE = Region(0.73f, 0.16f, 0.25f, 0.08f)
    private val CELL = 6
    private var walk: Array<BooleanArray>? = null
    private var gw = 0; private var gh = 0

    // ---------- Texterkennung mit Vorfilter ----------

    /** Nur helle Pixel behalten (Popup-Schrift), durchscheinender Chat dahinter ist dunkler und faellt weg; dann 2x vergroessert lesen */
    private suspend fun binLines(r: Region, thr: Int): List<Pair<String, Pair<Float, Float>>> {
        g.invalidate()
        val f = g.frame() ?: return emptyList()
        val x0 = (r.x * f.width).toInt().coerceIn(0, f.width - 2); val y0 = (r.y * f.height).toInt().coerceIn(0, f.height - 2)
        val w = (r.w * f.width).toInt().coerceIn(1, f.width - x0); val h = (r.h * f.height).toInt().coerceIn(1, f.height - y0)
        val px = IntArray(w * h)
        f.getPixels(px, 0, w, x0, y0, w, h)
        for (i in px.indices) {
            val p = px[i]
            val v = maxOf((p shr 16) and 255, (p shr 8) and 255, p and 255)
            px[i] = if (v > thr) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.setPixels(px, 0, w, 0, 0, w, h)
        val big = Bitmap.createScaledBitmap(b, w * 2, h * 2, true)
        val res = runCatching { Ocr.recognize(big) }.getOrNull() ?: return emptyList()
        return res.textBlocks.flatMap { it.lines }.mapNotNull { ln ->
            val bb = ln.boundingBox ?: return@mapNotNull null
            ln.text to Pair(x0 + bb.exactCenterX() / 2f, y0 + bb.exactCenterY() / 2f)
        }
    }

    private fun goodText(t: String): Boolean {
        if (t.contains('@') || t.contains('$')) return false
        val letters = t.count { it.isLetterOrDigit() }
        return letters >= 3 && letters * 10 >= t.length * 5
    }

    // ---------- Shop-Fenster ----------

    /** Titelzeile des offenen Shop-Fensters (Besitzer links, "Mesaj"-Knopf, Shopname rechts) oder null */
    private suspend fun windowTitle(): Triple<String, String, Pair<Float, Float>>? {
        var ls = binLines(titleRow, 175)
        var mesaj = ls.firstOrNull { Txt.fuzzyHas(Txt.norm(it.first), "mesaj") }
        if (mesaj == null) { g.invalidate(); ls = g.lines(titleRow); mesaj = ls.firstOrNull { Txt.fuzzyHas(Txt.norm(it.first), "mesaj") } }
        if (mesaj == null) return null
        val owner = ls.filter { it.second.first < mesaj.second.first - 0.02f * W }.sortedBy { it.second.first }.joinToString(" ") { it.first }.trim()
        val title = ls.filter { it.second.first > mesaj.second.first + 0.02f * W }.sortedBy { it.second.first }.joinToString(" ") { it.first }.trim()
        return Triple(owner, title, mesaj.second)
    }

    /** Offizieller Verkaufsbereich (gelber Shop): Hinweis mit OK wegklicken. true = Hinweis war da */
    private suspend fun officialNotice(): Boolean {
        g.invalidate()
        val ls = g.lines(Region(0.22f, 0.28f, 0.34f, 0.42f))
        if (ls.none { val t = Txt.norm(it.first); t.contains("offiziellen") || t.contains("verkaufsbereich") }) return false
        val ok = ls.firstOrNull { Txt.norm(it.first) == "ok" }
        if (ok != null) g.tap(ok.second.first, ok.second.second) else g.tap(0.351f * W, 0.618f * H)
        g.pause(500)
        return true
    }

    private fun isPopup(ls: List<Pair<String, Pair<Float, Float>>>) =
        ls.any { val t = Txt.norm(it.first); t.contains("verkaufspreis") || t.contains("satin") || t.contains("iptal") || t.contains("wiki") }

    /** Das Popup ist immer senkrecht mittig: Hoehe der X-/Namenszeile = 0,99 H minus Hoehe der Knopfzeile (Satin Al / Iptal / Wiki) */
    private fun popupXY(ls: List<Pair<String, Pair<Float, Float>>>): Float? {
        val b = ls.filter { val t = Txt.norm(it.first); t.contains("satin") || t.contains("iptal") || t.contains("wiki") }.map { it.second.second }
        return if (b.isEmpty()) null else 0.99f * H - b.average().toFloat()
    }

    /**
     * Item-Popup schliessen: den X-Knopf als Bild suchen (Vorlage popup_x) und nur tippen, wenn er gefunden wurde - nie blind raten.
     * "Iptal" schliesst nichts; die Hoehe des X haengt von der Zahl der Boni ab.
     */
    private suspend fun closePopup(@Suppress("UNUSED_PARAMETER") ls: List<Pair<String, Pair<Float, Float>>>, @Suppress("UNUSED_PARAMETER") nameY: Float?) {
        val tpl = dev.flowtap.data.Store.asset("popup_x")
        for (i in 0 until 3) {
            g.invalidate()
            if (!isPopup(g.lines(popupReg))) return
            val f = g.frame()
            val p = if (f != null && tpl != null) InventoryVision.findPopupX(f, tpl) else null
            if (p == null) { g.fail("Shop: X-Knopf des Popups nicht im Bild - es wird nichts blind getippt"); return }
            g.tap(p.first, p.second)
            g.pause(400)
        }
        g.invalidate()
        if (isPopup(g.lines(popupReg))) g.fail("Shop: Item-Popup liess sich nicht schliessen")
    }

    private suspend fun closeWindow() {
        for (i in 0 until 4) {
            g.invalidate()
            val pl = g.lines(popupReg)
            if (isPopup(pl)) { closePopup(pl, null); continue }
            g.tap(0.517f * W, 0.152f * H); g.pause(450)
            if (windowTitle() == null) return
        }
        g.fail("Shop-Fenster liess sich nicht schliessen"); g.back(); g.pause(400)
    }

    // ---------- Preise und Items ----------

    private val THOU = Regex("\\d{1,3}(?:[.,]\\d{3})+")
    private fun price(text: String): Long? {
        val t = text.substringAfter(':', text)
        val m = THOU.find(t)
        if (m != null) return m.value.filter { it.isDigit() }.toLongOrNull()
        return Regex("\\d{1,12}").find(t)?.value?.toLongOrNull()
    }

    private fun cleanName(n: String): String =
        n.replace(Regex("\\s*[A-Z]?A{3,}.*$"), "").replace(Regex("\\s+[Xx][a-z]?$"), "").trim()

    /** Stapelgroesse: kleine Zahl unten rechts im Feld (keine Zahl = 1) */
    private suspend fun stackOf(f: Bitmap, cx: Float, cy: Float): Int {
        val x0 = (cx + 0.004f * W).toInt().coerceIn(0, f.width - 2); val x1 = (cx + 0.017f * W).toInt().coerceIn(x0 + 1, f.width)
        val y0 = (cy + 0.012f * H).toInt().coerceIn(0, f.height - 2); val y1 = (cy + 0.032f * H).toInt().coerceIn(y0 + 1, f.height)
        val crop = runCatching { Bitmap.createBitmap(f, x0, y0, x1 - x0, y1 - y0) }.getOrNull() ?: return 1
        val big = Bitmap.createScaledBitmap(crop, crop.width * 5, crop.height * 5, true)
        val t = runCatching { Ocr.read(big) }.getOrDefault("").filter { it.isDigit() }
        return t.toIntOrNull()?.takeIf { it in 2..9999 } ?: 1
    }

    /** Alle Items des offenen Shops lesen (5 x 8 Raster) */
    private suspend fun readItems(): List<ShopItem> {
        g.invalidate()
        val f0 = g.frame() ?: return emptyList()
        val items = ArrayList<ShopItem>()
        var misses = 0
        for (r in 0 until 8) for (c in 0 until 5) {
            val cx = (0.2050f + c * 0.0320f) * W; val cy = (0.2265f + r * 0.0684f) * H
            if (!InventoryVision.slotFilled(f0, cx / W, cy / H, 0.032f, 0.0684f)) continue
            var ls: List<Pair<String, Pair<Float, Float>>> = emptyList()
            var pop = false
            for (attempt in 0 until 2) {
                g.tap(cx, cy); g.pause(if (attempt == 0) 330 else 450)
                ls = binLines(popupReg, 165)
                pop = isPopup(ls)
                if (pop) break
            }
            if (!pop) { if (++misses == 4) g.fail("Shop: mehrfach kein Item-Popup"); continue }
            // Name = oberste brauchbare Zeile im Popup (bei vielen Boni ist das Popup hoch und beginnt weit oben)
            val xY = popupXY(ls)
            val name = (if (xY != null) ls.filter { kotlin.math.abs(it.second.second - xY) < 0.03f * H && it.second.first in 0.38f * W..0.58f * W && goodText(it.first) }.minByOrNull { kotlin.math.abs(it.second.second - xY) }
                else ls.filter { it.second.second in 0.22f * H..0.50f * H && it.second.first in 0.38f * W..0.58f * W && goodText(it.first) }.minByOrNull { it.second.second })
            val pr = ls.firstOrNull { Txt.norm(it.first).contains("verkaufspreis") }
            val standalone = ls.firstOrNull { Regex("^\\d{1,3}(?:[.,]\\d{3})+$").matches(it.first.trim()) }
            val value = standalone?.let { price(it.first) } ?: pr?.let { price(it.first) }
            val nameY = name?.second?.second ?: 0f
            val endY = ls.filter { val t = Txt.norm(it.first); t.contains("verkaufspreis") || t.contains("satin") || t.contains("iptal") || t.contains("wiki") }
                .minOfOrNull { it.second.second } ?: (0.88f * H)
            val bonus = ls.filter { l ->
                val t = Txt.norm(l.first)
                l.second.second > nameY + 0.02f * H && l.second.second < endY - 0.005f * H && l !== standalone && goodText(l.first) &&
                    !t.contains("expires") && !t.startsWith("level")
            }.sortedBy { it.second.second }.joinToString(" | ") { it.first.trim() }
            // Bild vom Popup (Name, Boni, Preis) zum Nachpruefen speichern
            var shot = ""
            g.frame()?.let { fr ->
                runCatching {
                    val px0 = (popupReg.x * fr.width).toInt(); val py0 = (popupReg.y * fr.height).toInt()
                    val pw = (popupReg.w * fr.width).toInt().coerceAtMost(fr.width - px0); val ph = (popupReg.h * fr.height).toInt().coerceAtMost(fr.height - py0)
                    val cr = Bitmap.createBitmap(fr, px0, py0, pw, ph)
                    shot = "it_${System.currentTimeMillis()}_${r * 5 + c + 1}.jpg"
                    ShopDb.saveMap(shot, Bitmap.createScaledBitmap(cr, 380, (380f * ph / pw).toInt(), true))
                }
            }
            items += ShopItem(cleanName(name?.first?.trim().orEmpty()).ifBlank { "?" }, value ?: 0L, pr?.first ?: standalone?.first ?: "", r * 5 + c + 1, stackOf(f0, cx, cy), bonus, shot)
            closePopup(ls, xY ?: name?.second?.second)
        }
        return items
    }

    // ---------- Karte, Position, Navigation ----------

    private suspend fun mapShowing(): Boolean { g.invalidate(); return g.lines(MAPTITLE).any { Txt.fuzzyHas(Txt.norm(it.first), "metius") } }

    private suspend fun mapOpen(): Bitmap? {
        if (mapShowing()) { g.invalidate(); return g.frame() }   // schon offen (M wuerde sie wieder schliessen)
        for (t in 0 until 2) {
            g.tap(0.866f * W, 0.154f * H)
            for (i in 0 until 6) {
                g.pause(350)
                if (mapShowing()) { g.invalidate(); return g.frame() }
            }
        }
        return null
    }

    /** Karte schliessen: M-Knopf schaltet um (die Zurueck-Taste tut hier nichts), danach X am Kartenfenster, zuletzt Zurueck */
    private suspend fun mapClose() {
        for (t in 0 until 4) {
            when (t % 3) {
                0 -> g.tap(0.866f * W, 0.154f * H)
                1 -> g.tap(0.978f * W, 0.184f * H)
                else -> g.back()
            }
            g.pause(550)
            if (!mapShowing()) return
        }
        g.fail("Shop-Scan: Karte laesst sich nicht schliessen")
    }

    /** Begehbare Flaeche aus dem Kartenbild (Steinboden) - nur der zusammenhaengende Teil um die Spielerposition */
    private fun buildWalk(f: Bitmap, sx: Float, sy: Float) {
        val x0 = (MAPR.left * f.width).toInt(); val y0 = (MAPR.top * f.height).toInt()
        gw = ((MAPR.right - MAPR.left) * f.width / CELL).toInt(); gh = ((MAPR.bottom - MAPR.top) * f.height / CELL).toInt()
        val st = Array(gh) { BooleanArray(gw) }
        val buf = IntArray(CELL * CELL)
        for (gy in 0 until gh) for (gx in 0 until gw) {
            f.getPixels(buf, 0, CELL, x0 + gx * CELL, y0 + gy * CELL, CELL, CELL)
            var n = 0
            for (p in buf) {
                val r = (p shr 16) and 255; val gg = (p shr 8) and 255; val b = p and 255
                val mx = maxOf(r, gg, b); val mn = minOf(r, gg, b)
                if (mx - mn < 38 && mx in 95..172) n++
            }
            st[gy][gx] = n > buf.size * 6 / 10
        }
        // Gruene Punkte auf der Karte (NPCs) blockieren den Weg: Felder im Umkreis sperren
        val green = Array(gh) { BooleanArray(gw) }
        for (gy in 0 until gh) for (gx in 0 until gw) {
            f.getPixels(buf, 0, CELL, x0 + gx * CELL, y0 + gy * CELL, CELL, CELL)
            var n = 0
            for (p in buf) { val r = (p shr 16) and 255; val gg = (p shr 8) and 255; val b = p and 255; if (gg > r + 35 && gg > b + 35 && gg > 120) n++ }
            if (n >= 3) green[gy][gx] = true
        }
        val nearGreen = Array(gh) { gy -> BooleanArray(gw) { gx ->
            var hit = false
            for (dy in -3..3) for (dx in -3..3) { val yy = gy + dy; val xx = gx + dx; if (yy in 0 until gh && xx in 0 until gw && green[yy][xx]) hit = true }
            hit } }
        val er = Array(gh) { gy -> BooleanArray(gw) { gx -> st[gy][gx] && !nearGreen[gy][gx] && gy > 0 && gx > 0 && gy < gh - 1 && gx < gw - 1 && st[gy - 1][gx] && st[gy + 1][gx] && st[gy][gx - 1] && st[gy][gx + 1] } }
        val scx = ((sx - x0) / CELL).toInt().coerceIn(0, gw - 1); val scy = ((sy - y0) / CELL).toInt().coerceIn(0, gh - 1)
        var start: Pair<Int, Int>? = null
        loop@ for (rad in 0..10) for (dy in -rad..rad) for (dx in -rad..rad) {
            val x = scx + dx; val y = scy + dy
            if (x in 0 until gw && y in 0 until gh && er[y][x]) { start = x to y; break@loop }
        }
        val comp = Array(gh) { BooleanArray(gw) }
        if (start != null) {
            val q = ArrayDeque<Pair<Int, Int>>(); q.add(start); comp[start.second][start.first] = true
            while (q.isNotEmpty()) {
                val (x, y) = q.removeFirst()
                for ((ax, ay) in arrayOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nx = x + ax; val ny = y + ay
                    if (nx in 0 until gw && ny in 0 until gh && er[ny][nx] && !comp[ny][nx]) { comp[ny][nx] = true; q.add(nx to ny) }
                }
            }
        }
        walk = comp
        g.log("Karte: begehbare Flaeche ${comp.sumOf { r -> r.count { it } }} Felder")
    }

    private class MapRead(val px: Float, val py: Float, val file: String)

    /** Position per Karte lesen (optional Kartenbild mit Markierung speichern) */
    private suspend fun readMap(save: Boolean): MapRead? {
        val f = mapOpen() ?: run { g.log("Karte liess sich nicht oeffnen"); return null }
        val a = ShopVision.goldCenter(f, MAPR)
        if (mapShots++ == 0) g.fail("Shop-Diagnose: Karte (Position ${if (a != null) "%.2f/%.2f".format(a.first, a.second) else "nicht erkannt"})")
        if (walk == null && a != null) buildWalk(f, a.first * f.width, a.second * f.height)
        var file = ""
        if (save) {
            val cx0 = (0.73f * f.width).toInt(); val cy0 = (0.17f * f.height).toInt()
            val cw = (0.24f * f.width).toInt().coerceAtMost(f.width - cx0); val ch = (0.78f * f.height).toInt().coerceAtMost(f.height - cy0)
            val bmp = Bitmap.createBitmap(f, cx0, cy0, cw, ch).copy(Bitmap.Config.ARGB_8888, true)
            if (a != null) {
                val cv = android.graphics.Canvas(bmp)
                val p = android.graphics.Paint().apply { color = android.graphics.Color.RED; style = android.graphics.Paint.Style.STROKE; strokeWidth = 5f; isAntiAlias = true }
                cv.drawCircle(a.first * f.width - cx0, a.second * f.height - cy0, 26f, p)
            }
            file = "map_${System.currentTimeMillis()}.jpg"
            ShopDb.saveMap(file, Bitmap.createScaledBitmap(bmp, 600, (600f * bmp.height / bmp.width).toInt(), true))
        }
        mapClose()
        return if (a == null) null else MapRead(a.first * f.width, a.second * f.height, file)
    }

    private fun channel(ls: List<Pair<String, Pair<Float, Float>>>): String =
        ls.firstOrNull { Txt.norm(it.first).contains("kanal") }?.first?.filter { it.isDigit() }?.let { "Kanal $it" } ?: ""

    /** "Aktivieren"-Knopf (erscheint, wenn man neben einem Stand steht) */
    private suspend fun pressActivate(): Boolean {
        g.invalidate()
        val a = g.lines(Region(0.70f, 0.62f, 0.14f, 0.12f)).firstOrNull { Txt.fuzzyHas(Txt.norm(it.first), "aktivieren") } ?: return false
        g.tap(a.second.first, a.second.second)
        return true
    }

    /** Waypoints (Kartenpixel) fuer den Rasterlauf in Bahnen ueber die begehbare Flaeche, Start bei der naechsten Kante */
    private fun waypoints(startY: Float, rowGap: Int): List<Pair<Float, Float>> {
        val wk = walk ?: return emptyList()
        val x0 = MAPR.left * W; val y0 = MAPR.top * H
        var minY = gh; var maxY = -1
        for (y in 0 until gh) if (wk[y].any { it }) { if (y < minY) minY = y; if (y > maxY) maxY = y }
        if (maxY < 0) return emptyList()
        val rows = (minY + 1..maxY - 1 step rowGap).toMutableList()
        val sy = ((startY - y0) / CELL)
        if (kotlin.math.abs(sy - maxY) < kotlin.math.abs(sy - minY)) rows.reverse()
        val out = ArrayList<Pair<Float, Float>>()
        var asc = true
        for (y in rows) {
            val runs = ArrayList<IntRange>()
            var x = 0
            while (x < gw) {
                if (wk[y][x]) {
                    var e = x; var gap = 0; var last = x
                    while (e < gw && gap <= 2) { if (wk[y][e]) { last = e; gap = 0 } else gap++; e++ }
                    if (last - x >= 3) runs += x..last
                    x = last + 1
                } else x++
            }
            val ordered = if (asc) runs else runs.reversed()
            for (r in ordered) {
                val a = r.first + 1; val b = r.last - 1
                val (p, q) = if (asc) a to b else b to a
                out += (x0 + (p + 0.5f) * CELL) to (y0 + (y + 0.5f) * CELL)
                out += (x0 + (q + 0.5f) * CELL) to (y0 + (y + 0.5f) * CELL)
            }
            asc = !asc
        }
        return out
    }

    suspend fun run() {
        g.invalidate()
        val ch = channel(g.lines(Region(0.88f, 0.30f, 0.12f, 0.10f)))
        g.log("Shop-Scan startet ${if (ch.isEmpty()) "" else "($ch) "}- Maximum ${if (maxShops > 0) maxShops else "unbegrenzt"} Shops")
        var done = 0
        var pendingOpen = windowTitle() != null
        // Startposition und Kalibrierung: ein paar Schritte nach "oben" laufen und die Verschiebung auf der Karte messen
        var pos = readMap(false)?.let { it.px to it.py }
        if (pos == null) { g.log("Shop-Scan: Position auf der Karte nicht lesbar - Abbruch"); g.fail("Shop-Scan: Pfeil auf der Karte nicht gefunden"); return }
        var phi = 0.0; var dpx = 40.0
        suspend fun stepScreen(sx: Double, sy: Double, ms: Long) =
            g.swipe(0.13f * W, 0.727f * H, (0.13f + sx * 0.055f).toFloat() * W, (0.727f * H + sy * 0.055f * W).toFloat(), ms)
        for (attempt in 0 until 3) {
            stepScreen(0.0, -1.0, 1000); g.pause(200); stepScreen(0.0, -1.0, 1000); g.pause(300)
            val np = readMap(false)?.let { it.px to it.py } ?: continue
            val mx = (np.first - pos!!.first).toDouble(); val my = (np.second - pos.second).toDouble()
            val len = Math.hypot(mx, my)
            if (len > 6) { phi = Math.atan2(my, mx) + Math.PI / 2; dpx = len / 2; pos = np; break }
            pos = np
        }
        g.log("Kalibrierung: Schritt ca. ${dpx.toInt()} px auf der Karte, Drehung ${(phi * 180 / Math.PI).toInt()} Grad")
        val gap = maxOf(3, (opt("g", 0).takeIf { it > 0 } ?: ((dpx * 2.2) / CELL).toInt()))
        val wps = waypoints(pos!!.second, gap)
        g.log("Rasterlauf: ${wps.size} Wegpunkte, Bahnabstand $gap Felder")
        if (wps.isEmpty()) { g.fail("Shop-Scan: keine begehbare Flaeche erkannt"); return }
        var wpI = 0; var sinceRead = 0; var stuck = 0
        var lastSigma = 0.0; var lastPos = pos!!
        val K = 3
        fun adapt(np: Pair<Float, Float>, steps: Int) {
            val mx = (np.first - lastPos.first).toDouble(); val my = (np.second - lastPos.second).toDouble()
            val len = Math.hypot(mx, my)
            if (steps > 0 && len > 0.4 * dpx * steps) {
                val pm = Math.atan2(my, mx) - lastSigma
                phi = Math.atan2(0.5 * Math.sin(phi) + 0.5 * Math.sin(pm), 0.5 * Math.cos(phi) + 0.5 * Math.cos(pm))
                dpx = 0.7 * dpx + 0.3 * len / steps
                stuck = 0
            } else if (steps > 0 && len < 0.25 * dpx * steps) stuck++
            lastPos = np
        }
        var finished = false
        while ((maxShops <= 0 || done < maxShops) && !finished) {
            if (!pendingOpen) {
                // Ziel-Wegpunkt waehlen und per Joystick in diese Richtung gehen
                while (wpI < wps.size && Math.hypot((wps[wpI].first - lastPos.first).toDouble(), (wps[wpI].second - lastPos.second).toDouble()) < maxOf(1.6 * dpx, 12.0)) wpI++
                if (wpI >= wps.size) { finished = true; break }
                if (stuck >= 2) { g.log("Wegpunkt $wpI/${wps.size} nicht erreichbar - naechster"); wpI++; stuck = 0; continue }
                val wp = wps[wpI]
                val alpha = Math.atan2((wp.second - lastPos.second).toDouble(), (wp.first - lastPos.first).toDouble())
                lastSigma = alpha - phi
                stepScreen(Math.cos(lastSigma), Math.sin(lastSigma), 850)
                sinceRead++
                g.pause(250)
                var opened = false; var official = false
                if (pressActivate()) {
                    for (i in 0 until 8) {
                        g.pause(450)
                        if (officialNotice()) { official = true; break }
                        if (windowTitle() != null) { opened = true; break }
                        if (i == 2) pressActivate()
                    }
                }
                if (official) { g.log("Gelber Shop (offizieller Verkaufsbereich) - uebersprungen"); if (windowTitle() != null) closeWindow() }
                if (!opened) {
                    if (sinceRead >= K) { readMap(false)?.let { adapt(it.px to it.py, sinceRead) }; sinceRead = 0 }
                    continue
                }
            }
            pendingOpen = false
            val wt = windowTitle() ?: continue
            val owner = wt.first.ifBlank { "?" }
            if (owner != "?" && !seen.add(owner.lowercase())) {
                g.log("Shop \"$owner\" schon gescannt"); closeWindow(); continue
            }
            val items = readItems()
            closeWindow()
            val mr = readMap(withMap)
            if (mr != null) { adapt(mr.px to mr.py, sinceRead); sinceRead = 0 }
            val rx = if (mr != null) ((mr.px / W - MAPR.left) / (MAPR.right - MAPR.left)) else -1f
            val ry = if (mr != null) ((mr.py / H - MAPR.top) / (MAPR.bottom - MAPR.top)) else -1f
            ShopDb.put(Shop(owner, wt.second, ch, System.currentTimeMillis(), mr?.file.orEmpty(), rx, ry,
                if (mr != null) ((mr.px - MAPR.left * W) / CELL).toInt() else -9999, if (mr != null) ((mr.py - MAPR.top * H) / CELL).toInt() else -9999, items))
            done++
            g.log("Shop $done: \"$owner\" (${wt.second}) bei ${"%.2f".format(rx)}/${"%.2f".format(ry)} - ${items.size} Items")
        }
        if (finished) g.log("Shop-Scan: Rasterlauf abgeschlossen")
        g.log("Shop-Scan fertig: $done neue Shops, insgesamt ${ShopDb.shops.value.size} gespeichert")
    }
}
