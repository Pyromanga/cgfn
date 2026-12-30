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
class ShopScanner(private val g: ShopHost, private val maxShops: Int, private val withMap: Boolean) {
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
            items += ShopItem(n.ifBlank { "?" }, value ?: 0L, pr?.first ?: "", r * 5 + c + 1)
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

    suspend fun run() {
        g.invalidate()
        val ch = channel(g.lines(Region(0.88f, 0.30f, 0.12f, 0.10f)))
        g.log("Shop-Scan startet ${if (ch.isEmpty()) "" else "($ch) "}- Maximum ${if (maxShops > 0) maxShops else "unbegrenzt"} Shops")
        var done = 0; var dupStreak = 0; var idleWalks = 0; var fails = 0
        val bad = ArrayList<Pair<Float, Float>>()
        // Laufrichtung als Spirale nach aussen: Laengen 1,1,2,2,3,3 ... Schritte je 4 Richtungen
        val dirs = arrayOf(0f to -1f, 1f to 0f, 0f to 1f, -1f to 0f)
        var dirIx = 0; var legLen = 1; var legDone = 0; var legsAtLen = 0
        suspend fun walk() {
            val (dx, dy) = dirs[dirIx]
            g.swipe(0.13f * W, 0.727f * H, (0.13f + dx * 0.055f) * W, 0.727f * H + dy * 0.055f * W, 2200)
            g.pause(500)
            if (++legDone >= legLen) { legDone = 0; dirIx = (dirIx + 1) % 4; if (++legsAtLen == 2) { legsAtLen = 0; legLen++ } }
            bad.clear(); dupStreak = 0
        }
        var pendingOpen = windowTitle() != null
        while (maxShops <= 0 || done < maxShops) {
            if (!pendingOpen) {
                g.invalidate()
                val f = g.frame() ?: break
                val cands = ShopVision.blueStalls(f).filter { !blocked(it.first, it.second) && bad.none { b -> Math.abs(b.first - it.first) < 0.05f * W && Math.abs(b.second - it.second) < 0.08f * H } }
                    .sortedBy { val dx = it.first - 0.55f * W; val dy = it.second - 0.75f * H; dx * dx + dy * dy }
                if (cands.isEmpty() || dupStreak >= 5) {
                    if (++idleWalks > 16) { g.log("Shop-Scan: seit 16 Schritten kein neuer Shop - Ende"); break }
                    g.log("Shop-Scan: ${if (cands.isEmpty()) "kein freier Stand sichtbar" else "nur bekannte Staende"} - weiter laufen"); walk(); continue
                }
                val t = cands.first()
                g.tap(t.first, t.second)
                var opened = false
                var official = false
                for (i in 0 until 24) {
                    g.pause(500)
                    if (officialNotice()) { official = true; break }
                    if (windowTitle() != null) { opened = true; break }
                }
                if (official) {
                    g.log("Gelber Shop (offizieller Verkaufsbereich) - uebersprungen"); bad += t
                    if (windowTitle() != null) closeWindow()
                    continue
                }
                if (!opened) {
                    bad += t
                    if (++fails % 4 == 0) { g.fail("Shop-Scan: Stand oeffnet nicht (${fails}x)"); walk() }
                    continue
                }
                bad += t
            }
            pendingOpen = false
            val wt = windowTitle()
            if (wt == null) continue
            val owner = wt.first.ifBlank { "?" }
            if (owner != "?" && !seen.add(owner.lowercase())) {
                g.log("Shop \"$owner\" schon gescannt"); dupStreak++; closeWindow(); continue
            }
            dupStreak = 0; idleWalks = 0; fails = 0
            val items = readItems()
            closeWindow()
            val map = if (withMap) captureMap(owner) else Triple("", -1f, -1f)
            ShopDb.put(Shop(owner, wt.second, ch, System.currentTimeMillis(), map.first, map.second, map.third, items))
            done++
            g.log("Shop $done: \"$owner\" (${wt.second}) - ${items.size} Items")
        }
        g.log("Shop-Scan fertig: $done neue Shops, insgesamt ${ShopDb.shops.value.size} gespeichert")
    }
}
