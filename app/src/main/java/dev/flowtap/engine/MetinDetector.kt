package dev.flowtap.engine

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Metin-Erkennung.
 *
 * 1. Namensschild: "Metin der ..." steht bei jedem Metin in derselben roten Schrift und Groesse, egal welche Aura er hat.
 *    Wir suchen es als Bild (Template-Matching auf der "Rotheit" R - max(G,B)); keine Texterkennung, keine Farb- oder Flackerraten.
 * 2. Stein: unter dem Schild liegt der Metin-Stein (staerkster kompakter Kontrast zur Umgebung); dort wird getippt.
 *
 * Die Vorlage assets/templates/metin_label.png ist die linke Haelfte des Schildes bei 2576 px Bildbreite (tools/check_metin_label.py prueft sie an Beispielbildern).
 */
object MetinDetector {
    /** Ein erkannter Metin: Tippposition (Bildpixel), Schild-Wert 0..1 und ob der Stein gefunden wurde (sonst Schaetzung unter dem Schild) */
    data class Target(val x: Float, val y: Float, val score: Float, val stoneFound: Boolean, val lx: Float = 0f, val ly: Float = 0f)

    /**
     * Alle sichtbaren Metins, der Bildmitte am naechsten zuerst. [blocked] sagt, ob ein Punkt unter einem Bedienelement liegt (nicht antippbar);
     * solche Metins werden uebersprungen und ueber [onBlocked] gemeldet.
     */
    /** Bester Schild-Wert des letzten Suchlaufs (auch unter der Schwelle), fuers Protokoll */
    @Volatile var lastBest = 0f
    private const val SURE = 0.78f

    fun find(f: Bitmap, tpl: Bitmap, blocked: (Float, Float) -> Boolean, onBlocked: (Float, Float) -> Unit = { _, _ -> }): List<Target> =
        metinLabels(f, tpl).sortedBy { kotlin.math.abs(it.first - f.width / 2f) }.mapNotNull { lb ->
            val st = runCatching { stoneBelow(f, lb.first, lb.second, blocked) }.getOrNull()
            val gl = if (st == null) runCatching { glowCentroid(f, lb.first, lb.second + 0.09f * f.height, 0.06f * f.width, 0.08f * f.height, 0.14f * f.height) }.getOrNull() else null
            val px = st?.first ?: gl?.first ?: lb.first
            val py = st?.second ?: gl?.let { it.second + 0.055f * f.height } ?: (lb.second + 0.10f * f.height)
            // Unter 0,80 nur gelten lassen, wenn darunter auch ein Stein erkannt wurde (Schild im Dunkeln/vor Gras ist schwaecher)
            if (lb.third < SURE && st == null) null
            else if (blocked(px, py)) { onBlocked(px, py); null } else Target(px, py, lb.third, st != null, lb.first, lb.second)
        }

    /**
     * Metin-Namensschild per Bild finden: "Metin der ..." steht immer in derselben roten Schrift und Groesse (unabhaengig von der Aura-Farbe).
     * Gearbeitet wird auf der "Rotheit" (R - max(G,B)), die Vorlage ist die linke Haelfte des Schildes bei 2576 px Breite.
     * Gibt (Mitte x, Mitte y, Wert 0..1) in Bildpixeln zurueck, bester zuerst.
     */
    private fun metinLabels(b: Bitmap, tpl: Bitmap, minScore: Float = 0.72f): List<Triple<Float, Float, Float>> {
        Vision.ensure()
        val W = 1288
        val sc = W / b.width.toFloat()
        val sm = Bitmap.createScaledBitmap(b, W, (b.height * sc).toInt(), true)
        fun redness(bm: Bitmap): Mat {
            val rgba = Mat(); Utils.bitmapToMat(bm, rgba)
            val ch = ArrayList<Mat>(); Core.split(rgba, ch)
            val r = Mat(); val g = Mat(); val bl = Mat()
            ch[0].convertTo(r, org.opencv.core.CvType.CV_32F); ch[1].convertTo(g, org.opencv.core.CvType.CV_32F); ch[2].convertTo(bl, org.opencv.core.CvType.CV_32F)
            val gb = Mat(); Core.max(g, bl, gb)
            val red = Mat(); Core.subtract(r, gb, red)
            Core.add(red, org.opencv.core.Scalar(-20.0), red)
            Core.max(red, org.opencv.core.Scalar(0.0), red)
            listOf(rgba, r, g, bl, gb).forEach { it.release() }; ch.forEach { it.release() }
            return red
        }
        val red = redness(sm)
        // Die Vorlage ist schon ein Rotheits-Bild (Grauwerte): Kanal direkt lesen, nicht nochmal "Rotheit" bilden (waere ueberall 0)
        val th = Mat().also { m ->
            val rgba = Mat(); Utils.bitmapToMat(tpl, rgba)
            val ch = ArrayList<Mat>(); Core.split(rgba, ch)
            ch[0].convertTo(m, org.opencv.core.CvType.CV_32F)
            rgba.release(); ch.forEach { it.release() }
        }
        val H = red.rows()
        val C = red.cols()
        fun zero(x0: Float, y0: Float, x1: Float, y1: Float) = red.submat((y0 * H).toInt(), (y1 * H).toInt(), (x0 * C).toInt(), (x1 * C).toInt()).setTo(org.opencv.core.Scalar(0.0))
        // Sperrzonen bewusst eng: ein weit entfernter Metin hat sein Schild weit oben (bis ca. 6 % Bildhoehe)
        zero(0f, 0f, 1f, 0.05f)          // oberster Rand
        zero(0f, 0.88f, 1f, 1f)          // Chat unten
        zero(0.38f, 0f, 0.62f, 0.075f)   // Ziel-Leiste / Meldungs-Banner (rote Namen "Lv. 2 Hungriger Wolf")
        zero(0f, 0f, 0.18f, 0.12f)       // Lebens-/Manaleiste links oben
        zero(0.84f, 0f, 1f, 0.36f)       // Minikarte mit roten Punkten
        val out = ArrayList<Triple<Float, Float, Float>>()
        lastBest = 0f
        // Drei Groessen (+-8 %), falls das Bild des Geraets etwas anders skaliert ist als die Beispielbilder
        for (sz in listOf(1.0, 0.92, 1.08)) {
            val t = Mat(); Imgproc.resize(th, t, Size(56.0 * sz, 12.0 * sz), 0.0, 0.0, Imgproc.INTER_AREA)
            val res = Mat()
            Imgproc.matchTemplate(red, t, res, Imgproc.TM_CCOEFF_NORMED)
            val tw = t.cols(); val tH = t.rows()
            // Fenster ohne genug rote Schrift liefern bei der normierten Korrelation Scheinwerte um 1,0: aussortieren
            val ones = Mat(tH, tw, org.opencv.core.CvType.CV_32F, org.opencv.core.Scalar(1.0))
            val energy = Mat(); Imgproc.matchTemplate(red, ones, energy, Imgproc.TM_CCORR)
            val tm = Core.mean(t).`val`[0]
            val weak = Mat(); Core.compare(energy, org.opencv.core.Scalar(0.35 * tm * tw * tH), weak, Core.CMP_LT)
            res.setTo(org.opencv.core.Scalar(-1.0), weak)
            listOf(ones, energy, weak).forEach { it.release() }
            repeat(4) {
                val mm = Core.minMaxLoc(res)
                if (mm.maxVal.toFloat() > lastBest) lastBest = mm.maxVal.toFloat()
                if (mm.maxVal < minScore) return@repeat
                val px = mm.maxLoc.x.toInt(); val py = mm.maxLoc.y.toInt()
                // Schildbreite: nach rechts, solange noch rote Schrift kommt (Luecken bis 7 px)
                val band = red.submat(py, (py + tH).coerceAtMost(H), 0, red.cols())
                val colMax = Mat(); Core.reduce(band, colMax, 0, Core.REDUCE_MAX)
                val arr = FloatArray(colMax.cols()); colMax.get(0, 0, arr)
                var end = px + tw; var gap = 0; var x = px + tw
                while (x < arr.size && gap <= 7) { if (arr[x] > 40f) { end = x; gap = 0 } else gap++; x++ }
                val cx = (px + end) / 2f / sc; val cy = (py + tH / 2f) / sc
                // gleiches Schild schon mit anderer Groesse gefunden? Dann nur den besseren Wert behalten
                val dup = out.indexOfFirst { kotlin.math.abs(it.first - cx) < 60f / sc && kotlin.math.abs(it.second - cy) < 20f / sc }
                if (dup < 0) out.add(Triple(cx, cy, mm.maxVal.toFloat()))
                else if (out[dup].third < mm.maxVal) out[dup] = Triple(out[dup].first, out[dup].second, mm.maxVal.toFloat())
                Imgproc.rectangle(res, org.opencv.core.Point(px - tw.toDouble(), py - tH.toDouble()), org.opencv.core.Point(px + 2.0 * tw, py + 2.0 * tH), org.opencv.core.Scalar(-1.0), -1)
                colMax.release()
            }
            t.release(); res.release()
        }
        red.release(); th.release()
        return out.sortedByDescending { it.third }
    }

    /**
     * Schwerpunkt der orangen Aura um den Metin-Stein in einem Kasten (Mitte cx/cy, Halbbreite rx, Hoehe von cy-up bis cy+down, Bildpixel).
     * Liegt verlaesslicher auf dem Stein als die Kontur (Tipp lag oft links daneben). Gibt null zurueck, wenn zu wenig Aura zu sehen ist.
     */
    private fun glowCentroid(b: Bitmap, cx: Float, cy: Float, rx: Float, up: Float, down: Float): Pair<Float, Float>? {
        val bw = b.width; val bh = b.height
        val x0 = (cx - rx).toInt().coerceAtLeast(0); val x1 = (cx + rx).toInt().coerceAtMost(bw)
        val y0 = (cy - up).toInt().coerceAtLeast(0); val y1 = (cy + down).toInt().coerceAtMost(bh)
        val w = x1 - x0; val h = y1 - y0
        if (w < 10 || h < 10) return null
        val px = IntArray(w * h); b.getPixels(px, 0, w, x0, y0, w, h)
        var n = 0; var sx = 0L; var sy = 0L
        for (i in px.indices) {
            val c = px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
            if (r > 190 && r - bl > 90 && g in 51..189 && r - g > 40) { n++; sx += i % w; sy += i / w }
        }
        if (n < 0.00022f * bw * bh) return null
        return Pair(x0 + sx.toFloat() / n, y0 + sy.toFloat() / n)
    }

    /** Sucht unter einem Namensschild (Mittelpunkt lx,ly in Bildpixeln) den Stein: staerkster kompakter Kontrast zur Umgebung, nahe der Schildmitte. */
    private fun stoneBelow(b: Bitmap, lx: Float, ly: Float, blocked: (Float, Float) -> Boolean): Pair<Float, Float>? {
        Vision.ensure()
        val bw = b.width; val bh = b.height
        val x0 = (lx - 0.09f * bw).toInt().coerceAtLeast(0)
        val x1 = (lx + 0.09f * bw).toInt().coerceAtMost(bw)
        val y0 = (ly + 0.025f * bh).toInt().coerceAtLeast(0)
        val y1 = minOf(ly + 0.36f * bh, if (x1 < 0.53f * bw) 0.88f * bh else 0.64f * bh).toInt().coerceAtMost(bh)
        if (x1 - x0 < 20 || y1 - y0 < 20) return null
        val roi = Bitmap.createBitmap(b, x0, y0, x1 - x0, y1 - y0)
        val sc = 160f / roi.width
        val sm = Bitmap.createScaledBitmap(roi, 160, (roi.height * sc).toInt().coerceAtLeast(8), true)
        val rgb = Mat(); Utils.bitmapToMat(sm, rgb)
        val g = Mat(); Imgproc.cvtColor(rgb, g, Imgproc.COLOR_RGBA2GRAY)
        val gf = Mat(); g.convertTo(gf, org.opencv.core.CvType.CV_32F)
        val bg = Mat(); Imgproc.GaussianBlur(gf, bg, org.opencv.core.Size(0.0, 0.0), 20.0)
        val diff = Mat(); Core.absdiff(gf, bg, diff)
        // Die Spielfigur steht immer in Bildmitte (Kamera folgt ihr) und darf nicht als Stein zaehlen
        val px0 = ((0.41f * bw - x0) * sc).toInt().coerceIn(0, diff.cols()); val px1 = ((0.58f * bw - x0) * sc).toInt().coerceIn(0, diff.cols())
        val py0 = ((0.40f * bh - y0) * sc).toInt().coerceIn(0, diff.rows()); val py1 = ((0.68f * bh - y0) * sc).toInt().coerceIn(0, diff.rows())
        if (px1 > px0 && py1 > py0) diff.submat(py0, py1, px0, px1).setTo(org.opencv.core.Scalar(0.0))
        val m = Mat(); Imgproc.threshold(diff, m, 28.0, 255.0, Imgproc.THRESH_BINARY)
        val m8 = Mat(); m.convertTo(m8, org.opencv.core.CvType.CV_8U)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, org.opencv.core.Size(5.0, 5.0))
        Imgproc.morphologyEx(m8, m8, Imgproc.MORPH_OPEN, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, org.opencv.core.Size(2.0, 2.0)))
        Imgproc.dilate(m8, m8, k)
        val cs = ArrayList<org.opencv.core.MatOfPoint>()
        Imgproc.findContours(m8, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        var best: Pair<Float, Float>? = null; var bestScore = 0.0; var bestC: org.opencv.core.MatOfPoint? = null
        for (c in cs) {
            val bb = Imgproc.boundingRect(c)
            val a = Imgproc.contourArea(c)
            if (a < 30 || bb.width > 3.0 * bb.height) continue
            val dx = (bb.x + bb.width / 2.0) - 80.0
            val score = a * Math.exp(-(dx / 40.0) * (dx / 40.0))
            if (score > bestScore) { bestScore = score; bestC = c; best = Pair((bb.x + bb.width / 2f) / sc + x0, (bb.y + bb.height * 0.68f) / sc + y0) /* Aura reicht nach oben: etwas unter der Mitte zielen */ }
        }
        // Liegt der Zielpunkt unter Knopf/Chat/Rand, einen freien Punkt INNERHALB des Steins suchen (Stein ist gross, der Knopf deckt nur einen Teil)
        val bc = bestC
        if (best != null && bc != null && blocked(best.first, best.second)) {
            val c2f = org.opencv.core.MatOfPoint2f(*bc.toArray())
            val bb = Imgproc.boundingRect(bc)
            var alt: Pair<Float, Float>? = null; var altD = Double.MAX_VALUE
            val bx = (best.first - x0) * sc; val by = (best.second - y0) * sc
            var yy = bb.y; while (yy < bb.y + bb.height) {
                var xx = bb.x; while (xx < bb.x + bb.width) {
                    if (Imgproc.pointPolygonTest(c2f, org.opencv.core.Point(xx.toDouble(), yy.toDouble()), false) >= 0) {
                        val fx = xx / sc + x0; val fy = yy / sc + y0
                        if (!blocked(fx, fy)) { val d = ((xx - bx) * (xx - bx) + (yy - by) * (yy - by)).toDouble(); if (d < altD) { altD = d; alt = Pair(fx, fy) } }
                    }
                    xx += 3
                }
                yy += 3
            }
            if (alt != null) best = alt
        }
        listOf(rgb, g, gf, bg, diff, m, m8).forEach { it.release() }
        // Aura-Schwerpunkt als Zielpunkt (Stein liegt etwas unter dem Schwerpunkt der Flammen)
        val cur = best
        if (cur != null) {
            val gc = glowCentroid(b, cur.first, cur.second, 0.07f * bw, 0.12f * bh, 0.08f * bh)
            if (gc != null) {
                val nx = gc.first; val ny = gc.second + 0.055f * bh
                if (kotlin.math.abs(nx - cur.first) < 0.07f * bw && kotlin.math.abs(ny - cur.second) < 0.10f * bh && !blocked(nx, ny)) best = Pair(nx, ny)
            }
        }
        return best
    }

}
