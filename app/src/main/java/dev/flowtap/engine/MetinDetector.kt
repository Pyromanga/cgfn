package dev.flowtap.engine

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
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
    data class Target(val x: Float, val y: Float, val score: Float, val stoneFound: Boolean, val lx: Float = 0f, val ly: Float = 0f, val aura: Boolean = false)

    /**
     * Alle sichtbaren Metins, der Bildmitte am naechsten zuerst. [blocked] sagt, ob ein Punkt unter einem Bedienelement liegt (nicht antippbar);
     * solche Metins werden uebersprungen und ueber [onBlocked] gemeldet.
     */
    /** Bester Schild-Wert des letzten Suchlaufs (auch unter der Schwelle), fuers Protokoll */
    @Volatile var lastBest = 0f
    private const val SURE = 0.78f

    /** Metin-Punkt auf der Minikarte: Abstand zum Spielerpfeil in Kartenradien (dx nach rechts, dy nach unten; Norden ist oben) */
    data class MiniDot(val dx: Float, val dy: Float, val area: Float) {
        /** Himmelsrichtung in Grad (0 = Norden, im Uhrzeigersinn) und Entfernung in Kartenradien */
        val bearing: Float get() = ((Math.toDegrees(Math.atan2(dx.toDouble(), -dy.toDouble())) + 360.0) % 360.0).toFloat()
        val dist: Float get() = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }

    /**
     * Metins auf der Minikarte oben rechts: kleine, dunkle weinrote Punkte (ca. RGB 130/45/15, heller orange, wenn die Kamera in ihre Richtung
     * schaut). Monster sind knallrot (bis 255/80/70) - deren Rand wird ausgeschlossen. Ein Metin direkt neben der Figur liegt unter dem Pfeil.
     * Gearbeitet wird am unverkleinerten Bild (die Punkte sind nur wenige Pixel gross).
     */
    /** Blickrichtung der Kamera = Richtung der Pfeilspitze auf der Minikarte (0 = Norden, im Uhrzeigersinn), null wenn kein Pfeil erkannt */
    fun minimapHeading(f: Bitmap): Int? {
        val w = f.width; val h = f.height
        val x0 = (0.86f * w).toInt(); val x1 = (0.99f * w).toInt(); val y0 = (0.015f * h).toInt(); val y1 = (0.28f * h).toInt()
        val cw = x1 - x0; val ch = y1 - y0
        if (cw < 20 || ch < 20) return null
        val px = IntArray(cw * ch); f.getPixels(px, 0, cw, x0, y0, cw, ch)
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>()
        for (i in px.indices) {
            val c = px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            if (r > 200 && g in 131..199 && b < 110 && r - b > 110) { xs.add(i % cw); ys.add(i / cw) }
        }
        if (xs.size < 20) return null
        var ax = xs.average(); var ay = ys.average()
        val near = 0.03 * w
        val idx = xs.indices.filter { Math.hypot(xs[it] - ax, ys[it] - ay) < near }
        if (idx.size < 15) return null
        ax = idx.map { xs[it] }.average(); ay = idx.map { ys[it] }.average()
        // Spitze = entferntester Goldpixel von der Pfeilmitte
        val tip = idx.maxByOrNull { Math.hypot(xs[it] - ax, ys[it] - ay) } ?: return null
        val deg = Math.toDegrees(Math.atan2(xs[tip] - ax, -(ys[tip] - ay)))
        return ((deg + 360) % 360).toInt()
    }

    fun minimapDots(f: Bitmap): List<MiniDot> {
        val w = f.width; val h = f.height
        val x0 = (0.86f * w).toInt(); val x1 = (0.99f * w).toInt(); val y0 = (0.015f * h).toInt(); val y1 = (0.28f * h).toInt()
        val cw = x1 - x0; val ch = y1 - y0
        if (cw < 20 || ch < 20) return emptyList()
        val px = IntArray(cw * ch); f.getPixels(px, 0, cw, x0, y0, cw, ch)
        val dark = BooleanArray(cw * ch); val bright = BooleanArray(cw * ch)
        val gold = BooleanArray(cw * ch)
        var gn = 0; var gx = 0.0; var gy = 0.0
        for (i in px.indices) {
            val c = px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            if (r > 200 && g in 131..199 && b < 110 && r - b > 110) { gold[i] = true; gn++; gx += i % cw; gy += i / cw }
            if (r in 105..205 && g in 28..100 && b <= 48 && r - g >= 50 && r - b >= 85) dark[i] = true
            if (r > 225 && g < 125 && b < 115) bright[i] = true
        }
        if (gn < 20) return emptyList()
        // Pfeil-Mitte: Schwerpunkt der Goldpixel, in einem zweiten Durchgang nur nahe am ersten Schwerpunkt (Rand-Zierde ausschliessen)
        var ax = gx / gn; var ay = gy / gn
        var n2 = 0; var sx = 0.0; var sy = 0.0
        val near = 0.03 * w
        for (i in gold.indices) if (gold[i]) { val x = (i % cw).toDouble(); val y = (i / cw).toDouble(); if (Math.hypot(x - ax, y - ay) < near) { n2++; sx += x; sy += y } }
        if (n2 < 15) return emptyList()
        ax = sx / n2; ay = sy / n2
        val R = 0.052f * w
        val sc = w / 2576f
        val rb = maxOf(2, (3 * sc).toInt())
        val seen = BooleanArray(cw * ch)
        val out = ArrayList<MiniDot>()
        val stack = IntArray(cw * ch)
        for (start in dark.indices) {
            if (!dark[start] || seen[start]) continue
            var sp = 0; stack[sp++] = start; seen[start] = true
            val comp = ArrayList<Int>()
            while (sp > 0) {
                val i = stack[--sp]; comp.add(i)
                val x = i % cw; val y = i / cw
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= cw || ny >= ch) continue
                    val j = ny * cw + nx
                    if (dark[j] && !seen[j]) { seen[j] = true; stack[sp++] = j }
                }
            }
            val area = comp.size / (sc * sc)
            if (area < 20f || area > 220f) continue
            var cx = 0.0; var cy = 0.0; var nb = 0
            for (i in comp) {
                val x = i % cw; val y = i / cw; cx += x; cy += y
                loop@ for (yy in (y - rb)..(y + rb)) for (xx in (x - rb)..(x + rb)) {
                    if (xx < 0 || yy < 0 || xx >= cw || yy >= ch) continue
                    if (bright[yy * cw + xx]) { nb++; break@loop }
                }
            }
            if (nb.toFloat() / comp.size > 0.25f) continue        // Rand eines knallroten Monsterpunkts
            cx /= comp.size; cy /= comp.size
            val d = Math.hypot(cx - ax, cy - ay)
            if (d > R) continue
            out.add(MiniDot(((cx - ax) / R).toFloat(), ((cy - ay) / R).toFloat(), area))
        }
        return out
    }

    /** Feuer-Aura um einen Metin-Stein: Schwerpunkt (Bildpixel) und Flaeche als Anteil am Bild */
    data class Blob(val x: Float, val y: Float, val area: Float, val sx: Float = -1f, val sy: Float = -1f, val dark: Float = 0f)

    /**
     * Die orange/gelbe Feuer-Aura ist das zuverlaessigste Merkmal eines Metins (das Schild ist klein und wird von Menschen, Meldungen und
     * Knoepfen verdeckt, rote Monsternamen sehen ihm aehnlich). Gesucht werden zusammenhaengende Flaechen in Aura-Farben, ohne Bedienelemente
     * und ohne die Spielerfigur (deren Mitte hat eigene Effekte).
     */
    private fun auraBlobs(b: Bitmap): List<Blob> {
        Vision.ensure()
        val W = 720
        val sm = Bitmap.createScaledBitmap(b, W, (b.height * (W / b.width.toFloat())).toInt().coerceAtLeast(1), true)
        val w = sm.width; val h = sm.height
        val px = IntArray(w * h); sm.getPixels(px, 0, w, 0, 0, w, h)
        val mk = ByteArray(w * h)
        for (y in 0 until h) {
            val fy = y / h.toFloat()
            if (fy < 0.10f || fy > 0.88f) continue
            for (x in 0 until w) {
                val fx = x / w.toFloat()
                if (fx > 0.70f && fy < 0.42f) continue          // Minikarte/Menue
                if (fx < 0.20f && (fy < 0.30f || fy > 0.55f)) continue  // Spielerfenster, Joystick
                if (fx > 0.56f && fy > 0.58f) continue          // Skill-/Angriffsknoepfe
                val c = px[y * w + x]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
                if (r > 190 && r - bl > 90 && g in 51..189 && r - g > 40) mk[y * w + x] = 1
            }
        }
        val m = Mat(h, w, CvType.CV_8UC1); m.put(0, 0, mk)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, k)
        val lab = Mat(); val st = Mat(); val cen = Mat()
        val n = Imgproc.connectedComponentsWithStats(m, lab, st, cen)
        val out = ArrayList<Blob>()
        for (i in 1 until n) {
            val area = st.get(i, Imgproc.CC_STAT_AREA)[0].toFloat() / (w * h)
            if (area < 0.0008f) continue
            val cx = cen.get(i, 0)[0].toFloat() / w; val cy = cen.get(i, 1)[0].toFloat() / h
            if (kotlin.math.abs(cx - 0.49f) < 0.08f && kotlin.math.abs(cy - 0.54f) < 0.13f) continue   // Spielerfigur
            // Stein = dunkler, farbarmer Koerper in/unter der Aura. Sand-Glanz, Spielerleuchten u. ae. haben keinen.
            val bx = st.get(i, Imgproc.CC_STAT_LEFT)[0].toInt(); val by = st.get(i, Imgproc.CC_STAT_TOP)[0].toInt()
            val bw2 = st.get(i, Imgproc.CC_STAT_WIDTH)[0].toInt(); val bh2 = st.get(i, Imgproc.CC_STAT_HEIGHT)[0].toInt()
            val ex0 = (bx - bw2 / 4).coerceAtLeast(0); val ex1 = (bx + bw2 + bw2 / 4).coerceAtMost(w)
            val ey0 = (by - bh2 / 4).coerceAtLeast(0); val ey1 = (by + bh2 + bh2 / 2).coerceAtMost(h)
            var dn = 0; var dsx = 0L; var dsy = 0L; var tot = 0
            for (yy in ey0 until ey1) for (xx in ex0 until ex1) {
                val fx = xx / w.toFloat(); val fy = yy / h.toFloat()
                if (fx in 0.45f..0.58f && fy in 0.42f..0.78f) continue      // Spielerfigur/Reittier ist auch dunkel
                tot++
                val c = px[yy * w + xx]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val bl = c and 255
                val lum = (r * 30 + g * 59 + bl * 11) / 100
                if (lum < 80 && maxOf(r, g, bl) - minOf(r, g, bl) < 50) { dn++; dsx += xx; dsy += yy }
            }
            val df = if (tot > 0) dn.toFloat() / tot else 0f
            if (dn >= 80 && df >= 0.03f) out.add(Blob(cx * b.width, cy * b.height, area, dsx.toFloat() / dn / w * b.width, dsy.toFloat() / dn / h * b.height, df))
            else out.add(Blob(cx * b.width, cy * b.height, area, -1f, -1f, df))
        }
        listOf(m, k, lab, st, cen).forEach { it.release() }
        return out
    }

    fun find(f: Bitmap, tpl: Bitmap, blocked: (Float, Float) -> Boolean, onBlocked: (Float, Float) -> Unit = { _, _ -> }): List<Target> {
        val labels = metinLabels(f, tpl)
        val blobs = runCatching { auraBlobs(f) }.getOrDefault(emptyList())
        val used = BooleanArray(blobs.size)
        val out = ArrayList<Target>()
        fun add(px: Float, py: Float, sc: Float, stone: Boolean, lx: Float, ly: Float, aura: Boolean) {
            // nie auf die eigene Spielfigur tippen (steht immer in Bildmitte)
            if (kotlin.math.abs(px - 0.5f * f.width) < 0.03f * f.width && kotlin.math.abs(py - 0.60f * f.height) < 0.09f * f.height) return
            if (blocked(px, py)) onBlocked(px, py) else out.add(Target(px, py, sc, stone, lx, ly, aura))
        }
        // 1) Schilder. Mit Aura darunter: sicher. Ohne Aura nur bei starkem Schild-Wert (in Menschenmengen passt die Form auch auf rote Monsternamen).
        for (lb in labels.sortedBy { kotlin.math.abs(it.first - f.width / 2f) }) {
            val bi = blobs.indices.filter { i ->
                kotlin.math.abs(blobs[i].x - lb.first) < 0.09f * f.width && blobs[i].y > lb.second - 0.05f * f.height && blobs[i].y < lb.second + 0.30f * f.height
            }.minByOrNull { kotlin.math.abs(blobs[it].x - lb.first) }
            if (bi != null) {
                used[bi] = true
                add(if (blobs[bi].sx >= 0) blobs[bi].sx else blobs[bi].x, if (blobs[bi].sx >= 0) blobs[bi].sy else blobs[bi].y + 0.04f * f.height, maxOf(lb.third, 0.86f), true, lb.first, lb.second, true)
                continue
            }
            if (lb.third < 0.80f) continue
            val st = runCatching { stoneBelow(f, lb.first, lb.second, blocked) }.getOrNull()
            val gl = if (st == null) runCatching { glowCentroid(f, lb.first, lb.second + 0.09f * f.height, 0.06f * f.width, 0.08f * f.height, 0.14f * f.height) }.getOrNull() else null
            val px = st?.first ?: gl?.first ?: lb.first
            val py = st?.second ?: gl?.let { it.second + 0.055f * f.height } ?: (lb.second + 0.10f * f.height)
            add(px, py, lb.third, st != null, lb.first, lb.second, false)
        }
        // 2) Grosse Aura ohne lesbares Schild (Schild verdeckt / zu klein): reicht allein
        for (i in blobs.indices) {
            if (used[i] || blobs[i].area < 0.0014f || blobs[i].sx < 0f) continue      // ohne dunklen Stein darunter keine Aura allein
            add(blobs[i].sx, blobs[i].sy, 0.86f, true, blobs[i].x, blobs[i].y - 0.10f * f.height, true)
        }
        return out.sortedBy { kotlin.math.abs(it.x - f.width / 2f) }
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
