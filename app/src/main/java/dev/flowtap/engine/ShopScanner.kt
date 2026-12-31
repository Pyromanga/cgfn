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
            if (r > 215 && g > 160 && b < 90 && r - b > 140) { n++; sx += x; sy += y }
            x += 2 }; y += 2 }
        return if (n in 12..4000) ((sx / n / f.width).toFloat() to (sy / n / f.height).toFloat()) else null
    }
}

/**
 * Shop-Scanner (Markt): findet blaue Staende, oeffnet sie, liest Besitzer, Items und Preise (Item antippen -> Popup mit "Verkaufspreis"),
 * merkt sich die Position ueber ein Bild der grossen Karte (M) und geht zum naechsten Stand. Gelbe Shops (offizielle Verkaufsmeldung) werden uebersprungen.
 * Gespeichert wird in [ShopDb].
 */
class ShopScanner(private val g: ShopHost, private val maxShops: Int, private val opts: String) {
    private val withMap = !opts.contains("nomap")
    private fun opt(k: String, d: Int) = Regex("\\b$k=(\\d+)").find(opts)?.groupValues?.get(1)?.toIntOrNull() ?: d
    private val W get() = g.width.toFloat()
    private val H get() = g.height.toFloat()
    private val titleRow = Region(0.17f, 0.11f, 0.40f, 0.10f)
    private val seen = HashSet<String>()
    private var mapShots = 0

    private fun blocked(x: Float, y: Float): Boolean {
        val fx = x / W; val fy = y / H
        return (fx < 0.18f && fy < 0.30f) || (fx > 0.70f && fy < 0.42f) || (fx < 0.20f && fy > 0.55f) || (fx > 0.52f && fy > 0.62f) ||
            fy > 0.86f || fx < 0.035f || fx > 0.965f || (fx in 0.17f..0.68f && fy > 0.76f)
    }

    /** Titelzeile des offenen Shop-Fensters (Besitzer links, "Mesaj"-Knopf, Shopname rechts) oder null */
    private suspend fun windowTitle(): Triple<String, String, Pair<Float, Float>>? {
        g.invalidate()
        val ls = g.lines(titleRow)
        val mesaj = ls.firstOrNull { Txt.fuzzyHas(Txt.norm(it.first), "mesaj") } ?: return null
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

    private suspend fun closeWindow() {
        for (i in 0 until 3) {
            g.tap(0.517f * W, 0.152f * H); g.pause(450)
            if (windowTitle() == null) return
        }
        g.fail("Shop-Fenster liess sich nicht schliessen"); g.back(); g.pause(400)
    }

    private fun price(text: String): Long? {
        val d = text.substringAfter(':', text).filter { it.isDigit() }
        return if (d.length in 1..12) d.toLongOrNull() else null
    }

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
                g.tap(cx, cy); g.pause(if (attempt == 0) 330 else 450); g.invalidate()
                ls = g.lines(Region(0.36f, 0.22f, 0.29f, 0.56f))
                pop = ls.any { val t = Txt.norm(it.first); t.contains("verkaufspreis") || t.contains("satin") || t.contains("iptal") || t.contains("wiki") }
                if (pop) break
            }
            if (!pop) { if (++misses == 4) g.fail("Shop: mehrfach kein Item-Popup"); continue }
            val name = ls.filter { it.second.second < 0.34f * H && it.second.first in 0.40f * W..0.60f * W }.minByOrNull { it.second.second }
            val pr = ls.firstOrNull { Txt.norm(it.first).contains("verkaufspreis") }
            val value = pr?.let { price(it.first) }
                ?: ls.firstOrNull { Regex("^[0-9][0-9., ]{2,}$").matches(it.first.trim()) }?.let { price(it.first) }
            val n = name?.first?.trim().orEmpty()
            // Boni: alle Textzeilen zwischen Name und Preis/Knoepfen (ohne Preis-, Ablauf- und Knopf-Zeilen)
            val nameY = name?.second?.second ?: 0f
            val bonus = ls.filter { l ->
                val t = Txt.norm(l.first)
                l.second.second > nameY + 0.02f * H && l.second.second < 0.70f * H && l !== pr &&
                    !t.contains("verkaufspreis") && !t.contains("expires") && !t.contains("satin") && !t.contains("iptal") && !t.contains("wiki") &&
                    !Regex("^[0-9][0-9., ]*$").matches(l.first.trim())
            }.sortedBy { it.second.second }.joinToString(" | ") { it.first.trim() }
            items += ShopItem(n.ifBlank { "?" }, value ?: 0L, pr?.first ?: "", r * 5 + c + 1, stackOf(f0, cx, cy), bonus)
            // Popup per X schliessen (nie "Satin Al" antippen)
            g.tap(0.603f * W, name?.second?.second ?: (0.28f * H)); g.pause(250)
        }
        return items
    }

    private suspend fun captureMap(owner: String): Triple<String, Float, Float> {
        g.invalidate(); val before = g.frame() ?: return Triple("", -1f, -1f)
        g.tap(0.866f * W, 0.154f * H); g.pause(1000); g.invalidate()
        val now = g.frame()
        var file = ""; var mx = -1f; var my = -1f
        if (now != null && InventoryVision.gridDiff(before, now, 0.15f, 0.12f, 0.85f, 0.85f) > 5.0) {
            val sm = Bitmap.createScaledBitmap(now, 900, (900f * now.height / now.width).toInt(), true)
            file = "map_${System.currentTimeMillis()}.jpg"; ShopDb.saveMap(file, sm)
            val p = ShopVision.goldCenter(now, android.graphics.RectF(0.08f, 0.10f, 0.92f, 0.92f))
            if (p != null) { mx = p.first; my = p.second }
            if (mapShots++ == 0) g.fail("Shop-Diagnose: grosse Karte (Position ${if (p != null) "%.2f/%.2f".format(p.first, p.second) else "nicht erkannt"})")
            g.tap(0.866f * W, 0.154f * H); g.pause(700); g.invalidate()
            val after = g.frame()
            if (after != null && InventoryVision.gridDiff(before, after, 0.15f, 0.12f, 0.85f, 0.85f) > 5.0) {
                g.log("Karte nicht zu: Zurueck-Taste"); g.back(); g.pause(600)
                g.invalidate(); val a2 = g.frame()
                if (a2 != null && InventoryVision.gridDiff(before, a2, 0.15f, 0.12f, 0.85f, 0.85f) > 5.0) g.fail("Shop-Scan: Karte laesst sich nicht schliessen")
            }
        } else g.log("Karte ($owner): nicht geoeffnet")
        return Triple(file, mx, my)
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

    suspend fun run() {
        g.invalidate()
        val ch = channel(g.lines(Region(0.88f, 0.30f, 0.12f, 0.10f)))
        g.log("Shop-Scan startet ${if (ch.isEmpty()) "" else "($ch) "}- Maximum ${if (maxShops > 0) maxShops else "unbegrenzt"} Shops")
        var done = 0
        // Wie ein Mensch: mit dem Joystick durch den Markt laufen, neben Staenden "Aktivieren" druecken, bis ein Shop aufgeht.
        // Gezielt in Bahnen (Rasterlauf) ueber ein Feld von w x h Schritten, Bahnabstand g; der Scanner fuehrt dabei eigene Koordinaten
        // (Schritte ab Startpunkt) und speichert sie zu jedem Shop.
        val fw = opt("w", 40); val fh = opt("h", 40); val gap = opt("g", 3)
        var px = 0; var py = 0
        var dx = 1; var dy = 0          // aktuelle Richtung
        var rowSteps = 0; var downLeft = 0
        var pendingOpen = windowTitle() != null
        var finished = false
        while ((maxShops <= 0 || done < maxShops) && !finished) {
            if (!pendingOpen) {
                // naechster Schritt im Rasterlauf: entlang der Bahn, am Ende gap Schritte nach Sueden, dann Richtung umkehren
                if (downLeft > 0) { dx = 0; dy = 1; downLeft-- ; if (downLeft == 0) { dx = if (rowSteps > 0 && px >= fw) -1 else 1; dy = 0; rowSteps = 0 } }
                else if ((dx > 0 && px >= fw) || (dx < 0 && px <= 0)) { if (py + gap > fh) { finished = true; break }; downLeft = gap; continue }
                g.swipe(0.13f * W, 0.727f * H, (0.13f + dx * 0.055f) * W, 0.727f * H + dy * 0.055f * W, 850)
                px += dx; py += dy; if (dy == 0) rowSteps++
                g.pause(250)
                if (!pressActivate()) { continue }
                var opened = false; var official = false
                for (i in 0 until 8) {
                    g.pause(450)
                    if (officialNotice()) { official = true; break }
                    if (windowTitle() != null) { opened = true; break }
                    if (i == 2) pressActivate()
                }
                if (official) { g.log("Gelber Shop (offizieller Verkaufsbereich) - uebersprungen"); if (windowTitle() != null) closeWindow(); continue }
                if (!opened) continue
            }
            pendingOpen = false
            val wt = windowTitle() ?: continue
            val owner = wt.first.ifBlank { "?" }
            if (owner != "?" && !seen.add(owner.lowercase())) {
                g.log("Shop \"$owner\" schon gescannt"); closeWindow(); continue
            }
            val items = readItems()
            closeWindow()
            val map = if (withMap) captureMap(owner) else Triple("", -1f, -1f)
            ShopDb.put(Shop(owner, wt.second, ch, System.currentTimeMillis(), map.first, map.second, map.third, px, py, items))
            done++
            g.log("Shop $done: \"$owner\" (${wt.second}) bei $px/$py - ${items.size} Items")
        }
        if (finished) g.log("Shop-Scan: Feld ${fw}x$fh abgelaufen")
        g.log("Shop-Scan fertig: $done neue Shops, insgesamt ${ShopDb.shops.value.size} gespeichert")
    }
}
