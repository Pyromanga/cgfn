package dev.flowtap.engine

import android.graphics.Bitmap
import dev.flowtap.data.Store
import dev.flowtap.model.Region
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/** Was der Aufraeumer vom Spiel braucht (vom Engine bereitgestellt) */
interface InventoryHost {
    val width: Int
    val height: Int
    suspend fun lines(r: Region): List<Pair<String, Pair<Float, Float>>>
    suspend fun frame(): Bitmap?
    fun invalidate()
    suspend fun tap(x: Float, y: Float)
    suspend fun pause(ms: Long)
    fun log(msg: String)
    /** Diagnosebild mit Meldung im Lauf-Protokoll ablegen */
    fun fail(msg: String)
}

/** Bildauswertung der Inventarplaetze (Raster 6 x 8, relativ zum Fenstertitel "Inventar") */
object InventoryVision {
    /**
     * X-Knopf eines Item-Popups als Bild suchen (Vorlage popup_x, 18x18 Pixel bei 720 px Bildbreite). Der Knopf sitzt immer bei ca. 60 % der Breite,
     * aber je nach Anzahl der Boni auf anderer Hoehe. Gibt die Mitte in Bildpixeln zurueck - oder null, dann wird NICHT geraten
     * (ein blinder Tipp koennte "Ausruesten" oder "Fallen lassen" treffen).
     */
    fun findPopupX(f: Bitmap, tpl: Bitmap): Pair<Float, Float>? {
        Vision.ensure()
        val sc = 720f / f.width
        val sm = Bitmap.createScaledBitmap(f, 720, (f.height * sc).toInt().coerceAtLeast(1), true)
        val a = Mat(); val b = Mat(); val g = Mat(); val t = Mat(); val res = Mat()
        Utils.bitmapToMat(sm, a); Imgproc.cvtColor(a, g, Imgproc.COLOR_RGBA2GRAY)
        Utils.bitmapToMat(tpl, b); Imgproc.cvtColor(b, t, Imgproc.COLOR_RGBA2GRAY)
        val x0 = (0.575f * g.cols()).toInt(); val x1 = (0.63f * g.cols()).toInt(); val y0 = (0.02f * g.rows()).toInt(); val y1 = (0.92f * g.rows()).toInt()
        val roi = g.submat(y0, y1, x0, x1)
        Imgproc.matchTemplate(roi, t, res, Imgproc.TM_CCOEFF_NORMED)
        val mm = Core.minMaxLoc(res)
        val out = if (mm.maxVal >= 0.78) Pair((x0 + mm.maxLoc.x.toFloat() + t.cols() / 2f) / sc, (y0 + mm.maxLoc.y.toFloat() + t.rows() / 2f) / sc) else null
        listOf(a, b, g, t, res, roi).forEach { it.release() }
        return out
    }

    /** Inventarplatz als Bild (Mitte fx/fy und Platzgroesse pw/ph in Bruchteilen) */
    fun slotCrop(f: Bitmap, fx: Float, fy: Float, pw: Float, ph: Float): Bitmap? {
        val x0 = ((fx - pw * 0.42f) * f.width).toInt().coerceIn(0, f.width - 2)
        val x1 = ((fx + pw * 0.42f) * f.width).toInt().coerceIn(x0 + 1, f.width)
        val y0 = ((fy - ph * 0.42f) * f.height).toInt().coerceIn(0, f.height - 2)
        val y1 = ((fy + ph * 0.42f) * f.height).toInt().coerceIn(y0 + 1, f.height)
        return runCatching { Bitmap.createBitmap(f, x0, y0, x1 - x0, y1 - y0) }.getOrNull()
    }

    /** Leerer Platz = dunkel und ohne Struktur; belegt = Helligkeit schwankt deutlich */
    fun slotFilled(f: Bitmap, fx: Float, fy: Float, pw: Float, ph: Float): Boolean {
        val x0 = ((fx - pw * 0.3f) * f.width).toInt().coerceIn(0, f.width - 1)
        val x1 = ((fx + pw * 0.3f) * f.width).toInt().coerceIn(x0 + 1, f.width)
        val y0 = ((fy - ph * 0.3f) * f.height).toInt().coerceIn(0, f.height - 1)
        val y1 = ((fy + ph * 0.3f) * f.height).toInt().coerceIn(y0 + 1, f.height)
        var n = 0; var sum = 0.0; var sq = 0.0
        var y = y0
        while (y < y1) {
            var x = x0
            while (x < x1) {
                val p = f.getPixel(x, y)
                val g = (0.299 * ((p shr 16) and 255) + 0.587 * ((p shr 8) and 255) + 0.114 * (p and 255))
                sum += g; sq += g * g; n++
                x += 2
            }
            y += 2
        }
        if (n == 0) return false
        val m = sum / n
        return Math.sqrt((sq / n - m * m).coerceAtLeast(0.0)) > 12.0
    }

    /** Anzahl kraeftig blauer Pixel (Bonus-Schrift) um eine Textzeile (Mitte cx/cy in Pixeln); normale Zeilen kommen auf unter ~130, die blaue Bonus-Zeile auf >1000 */
    fun blueText(f: Bitmap, cx: Float, cy: Float): Int {
        val x0 = (cx - 0.12f * f.width).toInt().coerceIn(0, f.width - 1); val x1 = (cx + 0.12f * f.width).toInt().coerceIn(x0 + 1, f.width)
        val y0 = (cy - 0.014f * f.height).toInt().coerceIn(0, f.height - 1); val y1 = (cy + 0.014f * f.height).toInt().coerceIn(y0 + 1, f.height)
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            val p = f.getPixel(x, y)
            val r = (p shr 16) and 255; val gg = (p shr 8) and 255; val b = p and 255
            if (b > 140 && b > r + 50 && b > gg + 15) n++
        }
        return n
    }

    /** Mittlerer Helligkeitsunterschied zweier Bilder in einem Bereich (Bruchteile der Bildgroesse) */
    fun gridDiff(a: Bitmap, b: Bitmap, fx0: Float, fy0: Float, fx1: Float, fy1: Float): Double {
        val x0 = (fx0 * a.width).toInt().coerceIn(0, a.width - 1); val x1 = (fx1 * a.width).toInt().coerceIn(x0 + 1, a.width)
        val y0 = (fy0 * a.height).toInt().coerceIn(0, a.height - 1); val y1 = (fy1 * a.height).toInt().coerceIn(y0 + 1, a.height)
        if (b.width != a.width || b.height != a.height) return 99.0
        var n = 0; var sum = 0.0
        var y = y0
        while (y < y1) { var x = x0; while (x < x1) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            sum += (Math.abs(((p shr 16) and 255) - ((q shr 16) and 255)) + Math.abs(((p shr 8) and 255) - ((q shr 8) and 255)) + Math.abs((p and 255) - (q and 255))) / 3.0
            n++; x += 6 }; y += 6 }
        return if (n == 0) 0.0 else sum / n
    }

    /** Aehnlichkeit zweier Item-Symbole (-1..1); obere 75 % (ohne "+N"-Zahl unten rechts) */
    fun iconScore(a: Bitmap, b: Bitmap): Double {
        Vision.ensure()
        fun prep(x: Bitmap): Mat {
            // Nur die Mitte des Symbols: blauer Rahmen am Rand und "+N"-Zahl unten rechts sollen den Vergleich nicht stoeren
            val x0 = (x.width * 0.15f).toInt(); val y0 = (x.height * 0.10f).toInt()
            val inner = Bitmap.createBitmap(x, x0, y0, (x.width * 0.70f).toInt().coerceAtLeast(1), (x.height * 0.62f).toInt().coerceAtLeast(1))
            val sm = Bitmap.createScaledBitmap(inner, 32, 32, true)
            val m = Mat(); Utils.bitmapToMat(sm, m)
            val g = Mat(); Imgproc.cvtColor(m, g, Imgproc.COLOR_RGBA2GRAY)
            return g
        }
        val ma = prep(a); val mb = prep(b)
        val res = Mat()
        Imgproc.matchTemplate(ma, mb, res, Imgproc.TM_CCOEFF_NORMED)
        val v = res.get(0, 0)?.get(0) ?: return -1.0
        return if (v.isNaN()) -1.0 else v
    }
}

/**
 * Raeumt Tab II des Inventars auf: nur Items der Behalten-Liste (Bilder zuerst, Namen als Zweitsicherung) bleiben, alles andere wird fallen gelassen.
 * Abbruch, wenn das Fenster verschwindet oder dreimal kein Popup erscheint (damit nie ins Spiel getippt wird).
 */
class InventoryCleaner(private val g: InventoryHost) {
    private companion object {
        /** Items, die mehrere Felder untereinander belegen: die Felder darunter nicht noch einmal pruefen */
        val TALL = mapOf("guisarme" to 3, "kriegssense" to 3)
    }

    suspend fun run() {
        g.invalidate()
        val title = g.lines(Region(0.55f, 0.04f, 0.45f, 0.34f)).firstOrNull { Txt.norm(it.first).contains("inventar") }
        if (title == null) { g.log("Inventar nicht offen - Aufraeumen uebersprungen"); return }
        // Tab II aufraeumen; ist dort der letzte Platz belegt (Inventar laeuft ueber), wandert der Rest nach Tab III, dann IV
        var tab = 2
        while (tab <= 4) {
            val full = cleanTab(tab, title.second.first, title.second.second)
            if (full == null || !full) break
            g.log("Inventar: letzter Platz in Tab ${"I".repeat(tab).replace("IIII", "IV")} belegt - weiter mit naechstem Tab")
            tab++
        }
        g.invalidate()
        g.lines(Region(0.55f, 0.04f, 0.45f, 0.34f)).firstOrNull { Txt.norm(it.first).contains("inventar") }?.let {
            g.tap(it.second.first + 0.0986f * W(), it.second.second); g.pause(600)
        }
    }

    private fun W() = g.width.toFloat()

    /** Raeumt einen Tab auf; Rueckgabe: war der letzte Platz (6/8) vorher belegt? null = abgebrochen */
    private suspend fun cleanTab(tab: Int, titleX: Float, titleY: Float): Boolean? {
        val keep = Store.keepItems.value.map { Txt.norm(it) }.filter { it.isNotEmpty() }
        val bonus = Store.keepBonus.value.map { Txt.norm(it) }.filter { it.isNotEmpty() }
        var tx = titleX; var ty = titleY
        val W = g.width.toFloat(); val H = g.height.toFloat()
        // Reiter I..IV liegen nebeneinander (Abstand ~0,0415 W), Reiter II direkt unter dem Titel
        g.invalidate(); val before = g.frame()
        g.tap(tx + (-0.002f + (tab - 2) * 0.0415f) * W, ty + 0.056f * H)
        // Der Reiterwechsel braucht manchmal laenger als eine halbe Sekunde: warten, bis sich das Raster wirklich geaendert hat
        // (sonst wuerde ein altes Bild des vorigen Reiters ausgewertet und die Felder waeren leer)
        var changed = false
        for (i in 0 until 5) {
            g.pause(450); g.invalidate()
            val now = g.frame()
            if (before != null && now != null && InventoryVision.gridDiff(before, now, tx / W - 0.12f, ty / H + 0.08f, tx / W + 0.12f, ty / H + 0.80f) > 2.5) { changed = true; break }
        }
        g.pause(150); g.invalidate()
        g.log(if (changed) "Inventar: Tab $tab angezeigt" else "Inventar: Tab $tab unveraendert (leer oder schon offen)")
        g.fail("Inventar-Diagnose Tab $tab (Titel bei ${(tx / W * 100).toInt()}%/${(ty / H * 100).toInt()}%)")
        val lastFull = g.frame()?.let { InventoryVision.slotFilled(it, (tx + (-0.1013f + 5 * 0.0386f) * W) / W, (ty + (0.122f + 7 * 0.0838f) * H) / H, 0.0386f, 0.0838f) } ?: false
        var dropped = 0; var kept = 0
        // Items, die mehrere Felder untereinander belegen (Spieß = 3): die Felder darunter nicht nochmal antippen
        val skipUntil = IntArray(6) { -1 }
        val lastRow = IntArray(6) { -9 }
        var noPopup = 0
        // Ein Bild fuer das ganze Raster: Plaetze aendern sich beim Droppen nicht (nichts rutscht nach), das spart ein Bildschirmfoto je Platz
        var f0 = g.frame() ?: return null
        for (r in 0 until 8) for (c in 0 until 6) {
            if (r <= skipUntil[c]) continue
            val cx = tx + (-0.1013f + c * 0.0386f) * W
            val cy = ty + (0.122f + r * 0.0838f) * H
            val f = f0
            if (!InventoryVision.slotFilled(f, cx / W, cy / H, 0.0386f, 0.0838f)) continue
            // Gelernte Item-Bilder: passt das Symbol, bleibt das Item ohne Antippen
            val crop = InventoryVision.slotCrop(f, cx / W, cy / H, 0.0386f, 0.0838f)
            val icon = if (crop == null) null else Store.keepIcons.value.firstOrNull { ic ->
                Store.keepIconBitmap(ic.first)?.let { InventoryVision.iconScore(crop, it) >= 0.80 } == true
            }
            if (icon != null) {
                kept++
                g.log("Inventar: behalten (Bild) Platz ${c + 1}/${r + 1}")
                skipUntil[c] = r + icon.second - 1
                continue
            }
            g.tap(cx, cy); g.pause(400); g.invalidate()
            val lines = g.lines(Region(0.25f, 0.10f, 0.50f, 0.78f))
            val fall = lines.firstOrNull { Txt.norm(it.first).contains("fallenlassen") }
            if (fall == null) {
                // Direkt unter einem gerade bearbeiteten Item: vermutlich dessen unterer Teil (hohes Item) - nicht als Fehler zaehlen
                if (lastRow[c] == r - 1) { g.log("Platz ${c + 1}/${r + 1}: unterer Teil eines hohen Items"); skipUntil[c] = r; lastRow[c] = r; continue }
                g.log("Platz ${c + 1}/${r + 1}: kein Popup")
                if (++noPopup == 3) { g.fail("Inventar: dreimal kein Popup"); g.log("Inventar: kein Popup - Aufraeumen abgebrochen"); return null }
                // Fenster verrutscht? Titel neu suchen und das Raster-Bild neu aufnehmen
                g.invalidate()
                val t2 = g.lines(Region(0.45f, 0.02f, 0.55f, 0.40f)).firstOrNull { Txt.norm(it.first).contains("inventar") }
                if (t2 == null) { g.log("Inventar-Fenster weg - Aufraeumen abgebrochen"); return null }
                tx = t2.second.first; ty = t2.second.second
                g.invalidate(); f0 = g.frame() ?: return null
                continue
            }
            noPopup = 0; lastRow[c] = r
            // Nur Zeilen IM Popup auswerten: zwischen der Titelzeile (hoechstens 0,62 H ueber "Fallen lassen") und dem Knopf. Der Chat darunter
            // (z. B. Handelsnachrichten mit "[Ebenholzohrringe +8]") scheint durch und hat sonst Items faelschlich "behalten" lassen.
            val popupLines = lines.filter { it.second.second in (fall.second.second - 0.62f * H)..(fall.second.second + 0.015f * H) && it.second.first in 0.33f * W..0.67f * W }
            // Item-Name steht im oberen Teil des Popups (Mitte)
            val named = popupLines.filter { it.second.second < fall.second.second - 0.25f * H }
            val hit = (named + popupLines.filter { it !in named }).firstOrNull { l -> val t = Txt.norm(l.first); keep.any { Txt.fuzzyHas(t, it) } }
            // Blauer Bonus ("Chance auf EXP-Bonus / doppeltes Yang / doppelte Gegenstaende"): solche Items immer behalten
            // Nur eine BLAUE Zeile mit dem Bonus-Text zaehlt (normale Werte wie "+8 %" sind weiss/gruen)
        val shot = g.frame()
        if (hit == null && bonus.isNotEmpty() && shot != null && popupLines.any { l -> val t = Txt.norm(l.first); bonus.any { Txt.fuzzyHas(t, it) } && InventoryVision.blueText(shot, l.second.first, l.second.second) >= 250 }) {
                kept++
                val titleY = named.filter { it.second.second >= fall.second.second - 0.62f * H }.minByOrNull { it.second.second }?.second?.second
                    ?: (fall.second.second - 0.54f * H)
                g.log("Inventar: behalten (Bonus) \"${(named.firstOrNull()?.first ?: "?").take(24)}\"")
                if (!ensureClosed()) return null
                val bn = Txt.norm(named.firstOrNull()?.first ?: "")
                skipUntil[c] = r + ((TALL.entries.firstOrNull { bn.contains(it.key) }?.value ?: 1) - 1)
                lastRow[c] = r
                continue
            }
            if (hit == null && named.none { Txt.norm(it.first).length >= 4 }) {
                g.log("Platz ${c + 1}/${r + 1}: Name nicht lesbar - nicht gedroppt")
                if (!ensureClosed()) return null
                continue
            }
            if (hit != null) {
                kept++
                g.log("Inventar: behalten \"${hit.first.take(24)}\"")
                // Bestaetigter Treffer ueber den Namen: Symbol automatisch lernen, damit der naechste dieser Art ohne Textlesen erkannt wird
                // Bestaetigter Treffer ueber den Namen: Symbol automatisch lernen (mit dem Namen aus der Liste verknuepft), aber nicht zig Varianten anhaeufen
                if (hit in named && crop != null && Txt.norm(hit.first).length >= 6 && Store.keepIcons.value.size < 24) {
                    val entry = Store.keepItems.value.firstOrNull { Txt.fuzzyHas(Txt.norm(hit.first), Txt.norm(it)) }
                    if (entry != null) {
                        val same = Store.keepIcons.value.filter { Txt.norm(Store.iconName(it.first)) == Txt.norm(entry) }
                        val known = same.any { ic -> Store.keepIconBitmap(ic.first)?.let { InventoryVision.iconScore(crop, it) >= 0.55 } == true }
                        if (!known && same.size < 3) {
                            val rows = TALL.entries.firstOrNull { Txt.norm(hit.first).contains(it.key) }?.value ?: 1
                            Store.addKeepIcon(crop, rows, entry); g.log("Inventar: Symbol von \"$entry\" gelernt")
                        }
                    }
                }
                if (!ensureClosed()) return null
                val hn = Txt.norm(hit.first)
                skipUntil[c] = r + ((TALL.entries.firstOrNull { hn.contains(it.key) }?.value ?: 1) - 1)
            } else {
                dropped++
                g.log("Inventar: droppe \"${(named.firstOrNull()?.first ?: "?").take(24)}\"")
                g.tap(fall.second.first, fall.second.second); g.pause(450); g.invalidate()
                val ja = g.lines(Region(0.25f, 0.45f, 0.50f, 0.40f)).firstOrNull { Txt.norm(it.first) == "ja" }
                if (ja != null) g.tap(ja.second.first, ja.second.second) else g.tap(0.422f * W, 0.688f * H)
                g.pause(550)
                // Items mit 3 oder mehr Boni fragen nochmal ("Dieser Gegenstand koennte wertvoll sein ...") - immer mit Ja bestaetigen
                for (again in 0 until 2) {
                    g.invalidate()
                    val q = g.lines(Region(0.25f, 0.15f, 0.50f, 0.70f))
                    if (q.none { val t = Txt.norm(it.first); t.contains("wertvoll") || t.contains("boni") || t.contains("wirklich") || t.contains("fallenlassen") }) break
                    g.log("Inventar: Rueckfrage (viele Boni) - Ja")
                    val j2 = q.firstOrNull { Txt.norm(it.first) == "ja" }
                    if (j2 != null) g.tap(j2.second.first, j2.second.second) else g.tap(0.422f * W, 0.688f * H)
                    g.pause(550)
                }
                // Nach dem Droppen muss alles zu sein, sonst liest der naechste Platz das alte Popup (und "behaelt" faelschlich)
                if (!ensureClosed()) return null
            }
        }
        g.log("Inventar Tab $tab aufgeraeumt: $dropped gedroppt, $kept behalten")
        return lastFull
    }

    private suspend fun popupOpen(): Boolean {
        g.invalidate()
        return g.lines(Region(0.25f, 0.10f, 0.50f, 0.78f)).any { val t = Txt.norm(it.first); t.contains("fallenlassen") || t.contains("wertvoll") }
    }

    /**
     * Item-Popup schliessen: den X-Knopf als Bild suchen und nur tippen, wenn er gefunden wurde (nie blind).
     * Gibt false zurueck, wenn das Popup offen bleibt - dann bricht das Aufraeumen ab, statt auf einem offenen Popup weiterzutippen.
     */
    private suspend fun ensureClosed(): Boolean {
        g.pause(250)
        val tpl = Store.asset("popup_x")
        for (i in 0 until 3) {
            if (!popupOpen()) return true
            g.invalidate()
            val f = g.frame()
            val p = if (f != null && tpl != null) InventoryVision.findPopupX(f, tpl) else null
            if (p == null) { g.fail("Inventar: X-Knopf des Popups nicht im Bild - es wird nichts blind getippt"); return false }
            g.tap(p.first, p.second); g.pause(400)
        }
        if (popupOpen()) { g.fail("Inventar: Popup liess sich nicht schliessen"); return false }
        return true
    }

}
