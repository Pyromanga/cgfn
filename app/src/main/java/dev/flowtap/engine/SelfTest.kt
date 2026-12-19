package dev.flowtap.engine

import android.graphics.*
import dev.flowtap.model.Region
import kotlin.random.Random

/**
 * Selbsttest der Bilderkennung mit synthetischen Bildschirmen (laeuft auf dem Handy mit echtem OpenCV).
 * Gleiche Szenarien wie tools/heal_lab/heal_lab.py. "Finden" = muss gefunden werden, "Ablehnen" = darf nichts treffen.
 */
object SelfTest {
    class Result(val name: String, val expect: String, val ok: Boolean, val detail: String)

    private const val W = 1080
    private const val H = 2340

    private class Btn(val x: Float, val y: Float, val text: String, val color: Int = 0xFF3CB45A.toInt(), val scale: Float = 1f, val icon: Boolean = false)

    private fun scene(seed: Int, buttons: List<Btn>, hue: Int = 0): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rnd = Random(seed)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), Color.rgb(40 + hue, 30, 70), Color.rgb(90 + hue, 60, 120), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null
        repeat(40) {
            p.color = Color.rgb(rnd.nextInt(30, 200), rnd.nextInt(30, 200), rnd.nextInt(30, 200))
            val x = rnd.nextInt(0, W).toFloat(); val y = rnd.nextInt(0, H).toFloat()
            if (rnd.nextBoolean()) c.drawCircle(x, y, rnd.nextInt(10, 80).toFloat(), p)
            else c.drawRect(x, y, x + rnd.nextInt(20, 160), y + rnd.nextInt(20, 160), p)
        }
        buttons.forEach { b ->
            val w = 480 * b.scale; val h = 150 * b.scale
            p.style = Paint.Style.FILL; p.color = b.color
            c.drawRect(b.x, b.y, b.x + w, b.y + h, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = Color.WHITE
            c.drawRect(b.x, b.y, b.x + w, b.y + h, p)
            p.style = Paint.Style.FILL
            if (b.icon) c.drawCircle(b.x + h / 2, b.y + h / 2, h / 4, p)
            p.textSize = 72f * b.scale; p.isFakeBoldText = true; p.textAlign = Paint.Align.CENTER
            c.drawText(b.text, b.x + w / 2 + if (b.icon) h / 4 else 0f, b.y + h / 2 + p.textSize * 0.35f, p)
            p.textAlign = Paint.Align.LEFT; p.isFakeBoldText = false
        }
        return bmp
    }

    private val others = listOf(
        Btn(100f, 300f, "Shop", 0xFFC87828.toInt()),
        Btn(620f, 300f, "Quest", 0xFF3C3CC8.toInt(), icon = true)
    )

    fun run(): List<Result> {
        val out = ArrayList<Result>()
        val base = scene(7, listOf(Btn(300f, 1500f, "Login")) + others)
        val tpl = Bitmap.createBitmap(base, 290, 1490, 500, 170)
        val region = Region(0.2f, 0.55f, 0.6f, 0.2f)
        fun case(name: String, expect: Boolean, img: Bitmap, ex: Float, ey: Float) {
            val t0 = System.currentTimeMillis()
            val m = runCatching { Vision.findRobust(img, tpl, region, 0.85f, true) }.getOrNull()
            val ms = System.currentTimeMillis() - t0
            val ok = if (expect) m != null && Math.abs(m.cx - ex) < 60 && Math.abs(m.cy - ey) < 60 else m == null
            val d = (if (m == null) "nichts gefunden" else "${m.method} %.2f".format(java.util.Locale.US, m.score)) + ", $ms ms"
            out += Result(name, if (expect) "Finden" else "Ablehnen", ok, d)
        }
        val cx = 540f; val cy = 1575f
        case("Unveraendert", true, scene(7, listOf(Btn(300f, 1500f, "Login")) + others), cx, cy)
        case("Button verschoben", true, scene(7, listOf(Btn(120f, 1100f, "Login")) + others), 360f, 1175f)
        case("Groesser (1,2x)", true, scene(7, listOf(Btn(300f, 1500f, "Login", scale = 1.2f)) + others), 300f + 288, 1500f + 90)
        case("Kleiner (0,85x)", true, scene(7, listOf(Btn(300f, 1500f, "Login", scale = 0.85f)) + others), 300f + 204, 1500f + 64)
        case("Andere Farbe", true, scene(7, listOf(Btn(300f, 1500f, "Login", 0xFFC85A3C.toInt())) + others), cx, cy)
        case("Dunkles Theme", true, scene(7, listOf(Btn(300f, 1500f, "Login", 0xFF282828.toInt())) + others), cx, cy)
        case("Neuer Hintergrund", true, scene(99, listOf(Btn(300f, 1500f, "Login")) + others, hue = 60), cx, cy)
        case("Verschoben + groesser", true, scene(7, listOf(Btn(200f, 900f, "Login", scale = 1.15f)) + others), 200f + 276, 900f + 86)
        case("Button fehlt", false, scene(7, others), 0f, 0f)
        case("Anderer Button (Abbrechen)", false, scene(7, listOf(Btn(300f, 1500f, "Abbrechen", 0xFF3C3CC8.toInt())) + others), 0f, 0f)
        case("Anderer Button (Weiter)", false, scene(7, listOf(Btn(500f, 1900f, "Weiter")) + others), 0f, 0f)
        return out
    }
}
