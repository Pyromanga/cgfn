package dev.flowtap.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.flowtap.model.Region
import kotlinx.coroutines.tasks.await
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

object Vision {
    private var ready = false

    /**
     * Metin-Namensschild per Bild finden: "Metin der ..." steht immer in derselben roten Schrift und Groesse (unabhaengig von der Aura-Farbe).
     * Gearbeitet wird auf der "Rotheit" (R - max(G,B)), die Vorlage ist die linke Haelfte des Schildes bei 2576 px Breite.
     * Gibt (Mitte x, Mitte y, Wert 0..1) in Bildpixeln zurueck, bester zuerst.
     */
    fun metinLabels(b: Bitmap, tpl: Bitmap, minScore: Float = 0.82f): List<Triple<Float, Float, Float>> {
        ensure()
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
        val th = redness(tpl)
        val t = Mat(); Imgproc.resize(th, t, Size(56.0, 12.0), 0.0, 0.0, Imgproc.INTER_AREA)
        val H = red.rows()
        red.submat(0, (0.10f * H).toInt(), 0, red.cols()).setTo(org.opencv.core.Scalar(0.0))
        red.submat((0.88f * H).toInt(), H, 0, red.cols()).setTo(org.opencv.core.Scalar(0.0))
        val res = Mat()
        Imgproc.matchTemplate(red, t, res, Imgproc.TM_CCOEFF_NORMED)
        val tw = t.cols(); val tH = t.rows()
        // Fenster ohne genug rote Schrift (z.B. die leer gesetzten Randzonen) liefern bei der normierten Korrelation Scheinwerte um 1,0: aussortieren
        val ones = Mat(tH, tw, org.opencv.core.CvType.CV_32F, org.opencv.core.Scalar(1.0))
        val energy = Mat(); Imgproc.matchTemplate(red, ones, energy, Imgproc.TM_CCORR)
        val tm = Core.mean(t).`val`[0]
        val weak = Mat(); Core.compare(energy, org.opencv.core.Scalar(0.35 * tm * tw * tH), weak, Core.CMP_LT)
        res.setTo(org.opencv.core.Scalar(-1.0), weak)
        listOf(ones, energy, weak).forEach { it.release() }
        val out = ArrayList<Triple<Float, Float, Float>>()
        repeat(6) {
            val mm = Core.minMaxLoc(res)
            if (mm.maxVal < minScore) return@repeat
            val px = mm.maxLoc.x.toInt(); val py = mm.maxLoc.y.toInt()
            // Schildbreite: nach rechts, solange noch rote Schrift kommt (Luecken bis 7 px)
            val band = red.submat(py, (py + tH).coerceAtMost(H), 0, red.cols())
            val colMax = Mat(); Core.reduce(band, colMax, 0, Core.REDUCE_MAX)
            val arr = FloatArray(colMax.cols()); colMax.get(0, 0, arr)
            var end = px + tw; var gap = 0; var x = px + tw
            while (x < arr.size && gap <= 7) { if (arr[x] > 40f) { end = x; gap = 0 } else gap++; x++ }
            out.add(Triple((px + end) / 2f / sc, (py + tH / 2f) / sc, mm.maxVal.toFloat()))
            Imgproc.rectangle(res, org.opencv.core.Point(px - tw.toDouble(), py - tH.toDouble()), org.opencv.core.Point(px + 2.0 * tw, py + 2.0 * tH), org.opencv.core.Scalar(-1.0), -1)
            colMax.release()
        }
        listOf(red, th, t, res).forEach { it.release() }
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

    /** Aehnlichkeit zweier Item-Symbole (-1..1); obere 75 % (ohne "+N"-Zahl unten rechts) */
    fun iconScore(a: Bitmap, b: Bitmap): Double {
        ensure()
        fun prep(x: Bitmap): Mat {
            val top = Bitmap.createBitmap(x, 0, 0, x.width, (x.height * 0.75f).toInt().coerceAtLeast(1))
            val sm = Bitmap.createScaledBitmap(top, 32, 32, true)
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
    /** Groesster gelb-gruen leuchtender Fleck (z.B. Metin-Aura) im Rechteck r. Gibt Mitte in Bildpixeln zurueck oder null. */
    fun glow(b: Bitmap, r: android.graphics.RectF, minArea: Float = 0.0012f): Pair<Float, Float>? =
        glowAll(b, r, minArea, true).firstOrNull()?.let { Pair(it.first, it.second) }

    /** Alle Leuchtflecke (groesster zuerst) als Triple(x, y, Flaeche) in Bildpixeln. */
    fun glowAll(b: Bitmap, r: android.graphics.RectF, minArea: Float = 0.0012f, gold: Boolean = true, excl: android.graphics.RectF? = null): List<Triple<Float, Float, Float>> {
        ensure()
        val W = 640
        val sc = W / b.width.toFloat()
        val sm = Bitmap.createScaledBitmap(b, W, (b.height * sc).toInt(), true)
        val src = Mat(); Utils.bitmapToMat(sm, src)
        val rgb = Mat(); Imgproc.cvtColor(src, rgb, Imgproc.COLOR_RGBA2RGB)
        val hsv = Mat(); Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
        // zwei Farbwelten: gelb-gruene Aura (z.B. Metin des Kummers) und Feuer rot-orange (z.B. Metin der Schwaerze/Dunkelheit)
        val m = Mat(); org.opencv.core.Core.inRange(hsv, org.opencv.core.Scalar(28.0, 110.0, 205.0), org.opencv.core.Scalar(50.0, 255.0, 255.0), m)
        val m2 = Mat(); org.opencv.core.Core.inRange(hsv, org.opencv.core.Scalar(0.0, 150.0, 190.0), org.opencv.core.Scalar(16.0, 255.0, 255.0), m2)
        val m3 = Mat(); org.opencv.core.Core.inRange(hsv, org.opencv.core.Scalar(172.0, 150.0, 190.0), org.opencv.core.Scalar(180.0, 255.0, 255.0), m3)
        org.opencv.core.Core.bitwise_or(m, m2, m); org.opencv.core.Core.bitwise_or(m, m3, m)
        // goldgelbe Aura (z.B. Metin der Schlacht), auch bei dunkler Umgebung
        if (gold) {
            org.opencv.core.Core.inRange(hsv, org.opencv.core.Scalar(14.0, 150.0, 150.0), org.opencv.core.Scalar(30.0, 255.0, 255.0), m2)
            org.opencv.core.Core.bitwise_or(m, m2, m)
        }
        m2.release(); m3.release()
        // nur im gewuenschten Bereich
        val mask = Mat.zeros(m.size(), org.opencv.core.CvType.CV_8UC1)
        val x0 = (r.left * sc).toInt().coerceIn(0, W - 1); val y0 = (r.top * sc).toInt().coerceIn(0, sm.height - 1)
        val x1 = (r.right * sc).toInt().coerceIn(x0 + 1, W); val y1 = (r.bottom * sc).toInt().coerceIn(y0 + 1, sm.height)
        Imgproc.rectangle(mask, org.opencv.core.Point(x0.toDouble(), y0.toDouble()), org.opencv.core.Point(x1.toDouble(), y1.toDouble()), org.opencv.core.Scalar(255.0), -1)
        org.opencv.core.Core.bitwise_and(m, mask, m)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, org.opencv.core.Size(3.0, 3.0))
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_OPEN, k)
        Imgproc.dilate(m, m, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, org.opencv.core.Size(7.0, 7.0)))
        val cs = ArrayList<org.opencv.core.MatOfPoint>()
        Imgproc.findContours(m, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        val total = (W * sm.height).toDouble()
        val out = ArrayList<Triple<Float, Float, Float>>()
        val d = ByteArray(3)
        val found = cs.map { Pair(it, Imgproc.contourArea(it)) }.filter { it.second / total >= minArea }.sortedByDescending { it.second }.take(6)
        for ((c, a) in found) {
            val bb = Imgproc.boundingRect(c)
            // Textzeilen (Namen, Lv-Anzeigen) sind lang und flach, Metins eher kompakt
            if (bb.width > 2.8 * bb.height) continue
            // Der eigene Namensbalken steht immer mittig oben ueber dem Charakter und bleibt still
            val fx = (bb.x + bb.width / 2f) / sm.width; val fy = (bb.y + bb.height / 2f) / sm.height
            if (fx in 0.40f..0.62f && fy in 0.34f..0.46f) continue
            // Der Stein selbst ist der weisse/heisse Kern im Leuchtfleck, nicht der Nebel drumherum
            var n = 0; var sx = 0L; var sy = 0L
            for (yy in bb.y until (bb.y + bb.height).coerceAtMost(hsv.rows())) for (xx in bb.x until (bb.x + bb.width).coerceAtMost(hsv.cols())) {
                hsv.get(yy, xx, d)
                val sat = d[1].toInt() and 255; val v = d[2].toInt() and 255
                if (v >= 225 && sat <= 120) { n++; sx += xx; sy += yy }
            }
            val cx: Float; val cy: Float
            if (n >= 4) { cx = sx.toFloat() / n; cy = sy.toFloat() / n }
            else { cx = bb.x + bb.width / 2f; cy = bb.y + bb.height * 0.6f }
            if (excl != null && excl.contains(cx / sc, cy / sc)) continue
            out.add(Triple(cx / sc, cy / sc, (a / total).toFloat()))
        }
        listOf(src, rgb, hsv, m, mask).forEach { it.release() }
        return out
    }

    /** Anteil der Pixel im Rechteck, die sich zwischen a und b deutlich geaendert haben (0..1) */
    fun motion(a: Bitmap, b: Bitmap, r: android.graphics.RectF): Float {
        val W = 96
        val sc = W / a.width.toFloat()
        val h = (a.height * sc).toInt().coerceAtLeast(8)
        val pa = IntArray(W * h); val pb = IntArray(W * h)
        Bitmap.createScaledBitmap(a, W, h, true).getPixels(pa, 0, W, 0, 0, W, h)
        Bitmap.createScaledBitmap(b, W, h, true).getPixels(pb, 0, W, 0, 0, W, h)
        val x0 = (r.left * sc).toInt().coerceIn(0, W - 1); val x1 = (r.right * sc).toInt().coerceIn(x0 + 1, W)
        val y0 = (r.top * sc).toInt().coerceIn(0, h - 1); val y1 = (r.bottom * sc).toInt().coerceIn(y0 + 1, h)
        var ch = 0; var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            val p = pa[y * W + x]; val q = pb[y * W + x]
            // Flackernde gelb-orange Auren (Metin-Leuchten) nicht als Bewegung der Figur werten
            val pr = (p shr 16) and 255; val pbl = p and 255; val qr = (q shr 16) and 255; val qbl = q and 255
            if ((pr >= 170 && pbl <= 110 && pr - pbl >= 100) || (qr >= 170 && qbl <= 110 && qr - qbl >= 100)) continue
            val d = maxOf(kotlin.math.abs(((p shr 16) and 255) - ((q shr 16) and 255)), kotlin.math.abs(((p shr 8) and 255) - ((q shr 8) and 255)), kotlin.math.abs((p and 255) - (q and 255)))
            if (d > 30) ch++
            n++
        }
        return if (n == 0) 0f else ch.toFloat() / n
    }

    fun ensure() {
        if (!ready) ready = OpenCVLoader.initLocal()
    }

    /** Flackernde Flaechen (zeitliche Streuung ueber mehrere Bilder): Metin-Auren, jede Farbe. Liefert Triple(x, y, Flaeche) in Bildpixeln, groesster zuerst. */
    fun flicker(frames: List<Bitmap>, r: android.graphics.RectF, excl: android.graphics.RectF? = null): List<Triple<Float, Float, Float>> {
        ensure()
        if (frames.size < 3) return emptyList()
        val W = 320
        val sc = W / frames[0].width.toFloat()
        val H = (frames[0].height * sc).toInt().coerceAtLeast(16)
        val sum = Mat.zeros(H, W, org.opencv.core.CvType.CV_32F); val sq = Mat.zeros(H, W, org.opencv.core.CvType.CV_32F)
        for (fr in frames) {
            val sm = Bitmap.createScaledBitmap(fr, W, H, true)
            val rgb = Mat(); Utils.bitmapToMat(sm, rgb)
            val g = Mat(); Imgproc.cvtColor(rgb, g, Imgproc.COLOR_RGBA2GRAY)
            val gf = Mat(); g.convertTo(gf, org.opencv.core.CvType.CV_32F)
            Core.add(sum, gf, sum)
            val g2 = Mat(); Core.multiply(gf, gf, g2); Core.add(sq, g2, sq)
            listOf(rgb, g, gf, g2).forEach { it.release() }
        }
        val n = frames.size.toDouble()
        val mean = Mat(); Core.multiply(sum, org.opencv.core.Scalar(1.0 / n), mean)
        val mean2 = Mat(); Core.multiply(mean, mean, mean2)
        val ex2 = Mat(); Core.multiply(sq, org.opencv.core.Scalar(1.0 / n), ex2)
        val varm = Mat(); Core.subtract(ex2, mean2, varm)
        Core.max(varm, org.opencv.core.Scalar(0.0), varm)
        val sd = Mat(); Core.sqrt(varm, sd)
        // Nur der Suchbereich; feste Bedienelemente und Ecken (Anzeigen, Minimap, Chat) ausblenden
        val keep = Mat.zeros(H, W, org.opencv.core.CvType.CV_8U)
        val rx0 = (r.left * sc).toInt().coerceIn(0, W - 1); val rx1 = (r.right * sc).toInt().coerceIn(rx0 + 1, W)
        val ry0 = (r.top * sc).toInt().coerceIn(0, H - 1); val ry1 = (r.bottom * sc).toInt().coerceIn(ry0 + 1, H)
        keep.submat(ry0, ry1, rx0, rx1).setTo(org.opencv.core.Scalar(255.0))
        fun zero(x0: Float, y0: Float, x1: Float, y1: Float) { keep.submat((y0 * H).toInt(), (y1 * H).toInt().coerceAtMost(H), (x0 * W).toInt(), (x1 * W).toInt().coerceAtMost(W)).setTo(org.opencv.core.Scalar(0.0)) }
        zero(0f, 0f, 0.20f, 0.32f); zero(0.70f, 0f, 1f, 0.42f); zero(0.55f, 0.5f, 1f, 1f); zero(0f, 0.55f, 0.20f, 0.90f); zero(0f, 0.88f, 1f, 1f); zero(0.35f, 0f, 0.65f, 0.14f)
        // Figur samt Schwert-Leuchten (aus dem eigenen Namensschild abgeleitet) komplett ausblenden
        if (excl != null) {
            val ex0 = (excl.left * sc).toInt().coerceIn(0, W - 1); val ex1 = (excl.right * sc).toInt().coerceIn(ex0 + 1, W)
            val ey0 = (excl.top * sc).toInt().coerceIn(0, H - 1); val ey1 = (excl.bottom * sc).toInt().coerceIn(ey0 + 1, H)
            keep.submat(ey0, ey1, ex0, ex1).setTo(org.opencv.core.Scalar(0.0))
        }
        val sdb = Mat(); Imgproc.GaussianBlur(sd, sdb, org.opencv.core.Size(0.0, 0.0), 1.5)
        val m = Mat(); Imgproc.threshold(sdb, m, 9.0, 255.0, Imgproc.THRESH_BINARY)
        val m8 = Mat(); m.convertTo(m8, org.opencv.core.CvType.CV_8U)
        Core.bitwise_and(m8, keep, m8)
        Imgproc.morphologyEx(m8, m8, Imgproc.MORPH_OPEN, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, org.opencv.core.Size(3.0, 3.0)))
        val cs = ArrayList<org.opencv.core.MatOfPoint>()
        Imgproc.findContours(m8, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
        val total = (W * H).toDouble()
        val out = ArrayList<Triple<Float, Float, Float>>()
        for (c in cs) {
            val a = Imgproc.contourArea(c) / total
            val bb = Imgproc.boundingRect(c)
            if (a < 0.0012 || bb.width > 2.6 * bb.height || bb.height > 3.0 * bb.width) continue
            // Die Figur in der Bildmitte (Reittier, Schwert) flackert auch im Leerlauf
            val cxf = (bb.x + bb.width / 2f) / W; val cyf = (bb.y + bb.height / 2f) / H
            if (cxf in 0.37f..0.60f && cyf in 0.18f..0.80f) continue
            out.add(Triple((bb.x + bb.width / 2f) / sc, (bb.y + bb.height * 0.72f) / sc, a.toFloat()))
        }
        listOf(sum, sq, mean, mean2, ex2, varm, sd, keep, sdb, m, m8).forEach { it.release() }
        return out.sortedByDescending { it.third }.take(4)
    }

    /** Sucht unter einem Namensschild (Mittelpunkt lx,ly in Bildpixeln) den Stein: staerkster kompakter Kontrast zur Umgebung, nahe der Schildmitte. */
    fun stoneBelow(b: Bitmap, lx: Float, ly: Float): Pair<Float, Float>? {
        ensure()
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
        var best: Pair<Float, Float>? = null; var bestScore = 0.0
        for (c in cs) {
            val bb = Imgproc.boundingRect(c)
            val a = Imgproc.contourArea(c)
            if (a < 30 || bb.width > 3.0 * bb.height) continue
            val dx = (bb.x + bb.width / 2.0) - 80.0
            val score = a * Math.exp(-(dx / 40.0) * (dx / 40.0))
            if (score > bestScore) { bestScore = score; best = Pair((bb.x + bb.width / 2f) / sc + x0, (bb.y + bb.height * 0.68f) / sc + y0) /* Aura reicht nach oben: etwas unter der Mitte zielen */ }
        }
        listOf(rgb, g, gf, bg, diff, m, m8).forEach { it.release() }
        return best
    }

    data class Match(val score: Float, val cx: Float, val cy: Float)

    fun rect(f: Bitmap, x: Float, y: Float, w: Float, h: Float): Rect {
        val px = (x * f.width).toInt().coerceIn(0, f.width - 1)
        val py = (y * f.height).toInt().coerceIn(0, f.height - 1)
        val pw = (w * f.width).toInt().coerceIn(1, f.width - px)
        val ph = (h * f.height).toInt().coerceIn(1, f.height - py)
        return Rect(px, py, px + pw, py + ph)
    }

    fun cropRel(f: Bitmap, x: Float, y: Float, w: Float, h: Float): Bitmap {
        val r = rect(f, x, y, w, h)
        return Bitmap.createBitmap(f, r.left, r.top, r.width(), r.height())
    }

    fun crop(f: Bitmap, r: Region): Bitmap = cropRel(f, r.x, r.y, r.w, r.h)

    /** Template Matching (normalisierte Korrelation, Graustufen). Liefert beste Position in Pixeln des Gesamtbilds. */
    fun find(frame: Bitmap, tpl: Bitmap, region: Region): Match? {
        ensure()
        if (!ready) return null
        val rc = rect(frame, region.x, region.y, region.w, region.h)
        if (rc.width() < tpl.width || rc.height() < tpl.height) return null
        val area = Bitmap.createBitmap(frame, rc.left, rc.top, rc.width(), rc.height())
        // grosse Suchflaechen halbiert -> deutlich schneller
        val scale = if (area.width.toLong() * area.height > 500_000 && tpl.width >= 16 && tpl.height >= 16) 0.5 else 1.0
        val a = Mat()
        val t = Mat()
        val res = Mat()
        try {
            Utils.bitmapToMat(area, a)
            Utils.bitmapToMat(tpl, t)
            Imgproc.cvtColor(a, a, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.cvtColor(t, t, Imgproc.COLOR_RGBA2GRAY)
            if (scale != 1.0) {
                Imgproc.resize(a, a, Size(), scale, scale, Imgproc.INTER_AREA)
                Imgproc.resize(t, t, Size(), scale, scale, Imgproc.INTER_AREA)
            }
            if (a.cols() < t.cols() || a.rows() < t.rows()) return null
            Imgproc.matchTemplate(a, t, res, Imgproc.TM_CCOEFF_NORMED)
            val mm = Core.minMaxLoc(res)
            var score = mm.maxVal.toFloat()
            if (score.isNaN() || score.isInfinite()) score = 0f
            val cx = rc.left + (mm.maxLoc.x + t.cols() / 2.0) / scale
            val cy = rc.top + (mm.maxLoc.y + t.rows() / 2.0) / scale
            return Match(score, cx.toFloat(), cy.toFloat())
        } finally {
            a.release(); t.release(); res.release()
        }
    }

    data class Found(val score: Float, val cx: Float, val cy: Float, val method: String, val scale: Float = 1f) {
        val healed: Boolean get() = method != "normal"
    }

    private fun ncc(a: Mat, t: Mat): Pair<Mat, org.opencv.core.Core.MinMaxLocResult> {
        val res = Mat()
        Imgproc.matchTemplate(a, t, res, Imgproc.TM_CCOEFF_NORMED)
        return res to Core.minMaxLoc(res)
    }

    /** Abstand zum zweitbesten Treffer ausserhalb der Nachbarschaft = wie eindeutig der Treffer ist */
    private fun margin(r: Mat, mm: Core.MinMaxLocResult, tw: Int, th: Int): Double {
        val r2 = r.clone()
        val x0 = maxOf(0, (mm.maxLoc.x - tw / 2).toInt()); val y0 = maxOf(0, (mm.maxLoc.y - th / 2).toInt())
        val x1 = minOf(r2.cols(), (mm.maxLoc.x + tw / 2).toInt() + 1); val y1 = minOf(r2.rows(), (mm.maxLoc.y + th / 2).toInt() + 1)
        if (x1 > x0 && y1 > y0) r2.submat(y0, y1, x0, x1).setTo(org.opencv.core.Scalar(-1.0))
        val second = Core.minMaxLoc(r2).maxVal
        r2.release()
        return mm.maxVal - second
    }

    private fun edgeMat(g: Mat): Mat {
        val b = Mat(); val e = Mat()
        Imgproc.GaussianBlur(g, b, Size(3.0, 3.0), 0.0)
        Imgproc.Canny(b, e, 60.0, 160.0)
        b.release()
        return e
    }

    /** Ausschnitt des Bildschirms, so gross wie das Template (zum Auffrischen und Pruefen) */
    fun window(frame: Bitmap, tpl: Bitmap, f: Found): Bitmap? {
        val w = (tpl.width * f.scale).toInt(); val h = (tpl.height * f.scale).toInt()
        val x0 = (f.cx - w / 2f).toInt(); val y0 = (f.cy - h / 2f).toInt()
        if (w < 4 || h < 4 || x0 < 0 || y0 < 0 || x0 + w > frame.width || y0 + h > frame.height) return null
        val c = Bitmap.createBitmap(frame, x0, y0, w, h)
        return if (c.width == tpl.width && c.height == tpl.height) c else Bitmap.createScaledBitmap(c, tpl.width, tpl.height, true)
    }

    /** Gleicher Rahmen, anderer Inhalt faellt durch: Kanten im Innenbereich muessen sich ueberlappen */
    private fun verify(frame: Bitmap, tpl: Bitmap, f: Found): Boolean {
        val win = window(frame, tpl, f) ?: return false
        val a = Mat(); val b = Mat()
        try {
            Utils.bitmapToMat(win, a); Utils.bitmapToMat(tpl, b)
            Imgproc.cvtColor(a, a, Imgproc.COLOR_RGBA2GRAY); Imgproc.cvtColor(b, b, Imgproc.COLOR_RGBA2GRAY)
            val ea = edgeMat(a); val eb = edgeMat(b)
            val ix = (tpl.width * 0.18).toInt(); val iy = (tpl.height * 0.18).toInt()
            if (tpl.width - 2 * ix < 4 || tpl.height - 2 * iy < 4) { ea.release(); eb.release(); return true }
            val r = org.opencv.core.Rect(ix, iy, tpl.width - 2 * ix, tpl.height - 2 * iy)
            val ia = ea.submat(r); val ib = eb.submat(r)
            val k = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
            val da = Mat(); val db = Mat()
            Imgproc.dilate(ia, da, k); Imgproc.dilate(ib, db, k)
            val inter = Mat(); val uni = Mat()
            Core.bitwise_and(da, db, inter); Core.bitwise_or(da, db, uni)
            val u = Core.countNonZero(uni)
            val iou = if (u == 0) 1.0 else Core.countNonZero(inter).toDouble() / u
            listOf(ea, eb, ia, ib, k, da, db, inter, uni).forEach { it.release() }
            return iou >= 0.6
        } finally { a.release(); b.release() }
    }

    /**
     * Suche mit Selbstheilung. Reihenfolge: normal -> ganzer Bildschirm -> andere Groesse -> Kanten (Farbwechsel).
     * Jeder geheilte Treffer wird auf Eindeutigkeit und Inhalt geprueft (siehe tools/heal_lab).
     */
    fun findRobust(frame: Bitmap, tpl: Bitmap, region: Region, thr: Float, heal: Boolean): Found? {
        find(frame, tpl, region)?.let { if (it.score >= thr) return Found(it.score, it.cx, it.cy, "normal") }
        if (!heal) return null
        ensure()
        if (!ready) return null
        val f = if (frame.width.toLong() * frame.height > 500_000 && tpl.width >= 32 && tpl.height >= 32) 0.5 else 1.0
        val full = Mat(); val t0 = Mat(); val g = Mat(); val t = Mat()
        try {
            Utils.bitmapToMat(frame, full); Utils.bitmapToMat(tpl, t0)
            Imgproc.cvtColor(full, g, Imgproc.COLOR_RGBA2GRAY); Imgproc.cvtColor(t0, t, Imgproc.COLOR_RGBA2GRAY)
            if (f != 1.0) {
                Imgproc.resize(g, g, Size(), f, f, Imgproc.INTER_AREA)
                Imgproc.resize(t, t, Size(), f, f, Imgproc.INTER_AREA)
            }
            val tw = t.cols(); val th = t.rows()
            fun found(mm: Core.MinMaxLocResult, w: Int, h: Int, method: String, scale: Float) =
                Found(mm.maxVal.toFloat(), ((mm.maxLoc.x + w / 2.0) / f).toFloat(), ((mm.maxLoc.y + h / 2.0) / f).toFloat(), method, scale)

            // 1) ganzer Bildschirm (Element ist woanders)
            if (!region.isFull && g.cols() >= tw && g.rows() >= th) {
                val (r, mm) = ncc(g, t)
                val ok = mm.maxVal >= thr && margin(r, mm, tw, th) > 0.08
                r.release()
                if (ok) found(mm, tw, th, "region", 1f).let { if (verify(frame, tpl, it)) return it }
            }
            // 2) andere Groesse (Aufloesung, UI-Skalierung, Animation)
            var best: Found? = null; var bestMargin = 0.0
            for (sc in floatArrayOf(0.7f, 0.75f, 0.8f, 0.85f, 0.9f, 0.95f, 1.05f, 1.1f, 1.15f, 1.2f, 1.25f, 1.3f, 1.4f)) {
                val t2 = Mat()
                Imgproc.resize(t, t2, Size(), sc.toDouble(), sc.toDouble(), if (sc < 1f) Imgproc.INTER_AREA else Imgproc.INTER_CUBIC)
                if (t2.cols() < g.cols() && t2.rows() < g.rows() && t2.cols() > 4 && t2.rows() > 4) {
                    val (r, mm) = ncc(g, t2)
                    val c = found(mm, t2.cols(), t2.rows(), "scale %.2f".format(java.util.Locale.US, sc), sc)
                    if (best == null || c.score > best.score) { best = c; bestMargin = margin(r, mm, t2.cols(), t2.rows()) }
                    r.release()
                }
                t2.release()
            }
            val b = best
            if (b != null && b.score >= thr - 0.10f && bestMargin > 0.08 && verify(frame, tpl, b)) return b
            // 3) Kanten (Farbe / Theme geaendert, Form gleich)
            val eg = edgeMat(g); val et = edgeMat(t)
            try {
                val (r, mm) = ncc(eg, et)
                val ok = mm.maxVal >= 0.85 && margin(r, mm, tw, th) > 0.12
                r.release()
                if (ok) found(mm, tw, th, "kanten", 1f).let { if (verify(frame, tpl, it)) return it }
            } finally { eg.release(); et.release() }
            return null
        } finally {
            full.release(); t0.release(); g.release(); t.release()
        }
    }

    fun near(c1: Int, c2: Int, tol: Int): Boolean =
        abs(Color.red(c1) - Color.red(c2)) <= tol &&
            abs(Color.green(c1) - Color.green(c2)) <= tol &&
            abs(Color.blue(c1) - Color.blue(c2)) <= tol
}

object Ocr {
    private val rec by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(bmp: Bitmap): String = rec.process(InputImage.fromBitmap(bmp, 0)).await().text

    /** Mit Zeilen und Positionen (fuer die Screenshot-Analyse) */
    suspend fun recognize(bmp: Bitmap): com.google.mlkit.vision.text.Text = rec.process(InputImage.fromBitmap(bmp, 0)).await()
}
