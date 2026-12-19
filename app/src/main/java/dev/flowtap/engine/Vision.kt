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
    private fun ensure() {
        if (!ready) ready = OpenCVLoader.initLocal()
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
