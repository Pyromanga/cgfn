package dev.flowtap.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.flowtap.engine.Explorer
import kotlinx.coroutines.CompletableDeferred

/** Steuerleiste und Live-Vorschau fuer den Erkunden-Modus. Alle Fenster-Aenderungen laufen auf dem Hauptthread. */
class ExploreBar(private val svc: FlowAccessibilityService) : Explorer.Ui {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val h = Handler(Looper.getMainLooper())
    private val d = svc.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var live: LiveView? = null
    private var pickView: View? = null
    private lateinit var statusTv: TextView
    private lateinit var ctrl: LinearLayout
    private lateinit var askBox: LinearLayout
    private lateinit var askTv: TextView
    private lateinit var askRow: LinearLayout
    private lateinit var pauseBtn: TextView
    private lateinit var timeBtn: TextView
    private lateinit var symBtn: TextView

    private fun bg(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = r.toFloat() }

    private fun btn(t: String, bgc: Int = 0xFF3C4043.toInt(), f: () -> Unit) = TextView(svc).apply {
        text = t; textSize = 12f; setTextColor(Color.WHITE)
        setPadding(dp(8), dp(7), dp(8), dp(7)); background = bg(bgc, dp(8))
        setOnClickListener { f() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
    }

    fun show() {
        statusTv = TextView(svc).apply { setTextColor(Color.WHITE); textSize = 12f; maxLines = 3; setPadding(dp(4), dp(2), dp(4), dp(4)) }
        pauseBtn = btn("⏸ Pause") {
            Explorer.pause = !Explorer.pause
            pauseBtn.text = if (Explorer.pause) "▶ Weiter" else "⏸ Pause"
        }
        timeBtn = btn("⏱ 2 s") {
            val n = when (Explorer.countdownMs) { 2200L -> 4500L; 4500L -> 1200L; else -> 2200L }
            Explorer.countdownMs = n
            timeBtn.text = "⏱ " + (if (n == 1200L) "1" else if (n == 2200L) "2" else "4") + " s"
        }
        symBtn = btn("🔣 an") {
            Explorer.symbolsOn = !Explorer.symbolsOn
            symBtn.text = if (Explorer.symbolsOn) "🔣 an" else "🔣 aus"
        }
        ctrl = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(btn("⏭ Skip") { Explorer.skip = true })
            addView(btn("🚫 Nie (überall)", 0xFF8E3B3B.toInt()) { Explorer.never = true })
            addView(btn("↩ Zurück", 0xFF1E6B8F.toInt()) { Explorer.retreat = true })
            addView(btn("👆 Zeig", 0xFF4A3F8F.toInt()) { Explorer.teach = true })
            addView(pauseBtn)
            addView(timeBtn)
            addView(symBtn)
            addView(btn("⏹", 0xFFB3261E.toInt()) { Explorer.halt() })
        }
        askTv = TextView(svc).apply { setTextColor(0xFFFFE08A.toInt()); textSize = 13f; setPadding(dp(4), dp(2), dp(4), dp(4)) }
        askRow = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        askBox = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; addView(askTv); addView(askRow) }
        val r = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = bg(0xEE202124.toInt(), dp(12))
            addView(statusTv); addView(ctrl); addView(askBox)
        }
        val p = WindowManager.LayoutParams(
            minOf(dp(360), (svc.width * 0.96f).toInt()), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = dp(12) }
        val lv = LiveView(svc)
        val lp = WindowManager.LayoutParams(
            svc.width, svc.height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (android.os.Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        runCatching { wm.addView(lv, lp); live = lv }
        runCatching { wm.addView(r, p); root = r; params = p }
    }

    override fun status(t: String) { h.post { if (root != null) statusTv.text = t } }

    override fun setHidden(h0: Boolean) {
        h.post {
            val r = root ?: return@post; val p = params ?: return@post
            r.visibility = if (h0) View.INVISIBLE else View.VISIBLE
            p.flags = if (h0) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            runCatching { wm.updateViewLayout(r, p) }
        }
    }

    override fun place(targetY: Float) {
        h.post {
            val r = root ?: return@post; val p = params ?: return@post
            p.gravity = (if (targetY < 0.5f) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
            runCatching { wm.updateViewLayout(r, p) }
        }
    }

    override suspend fun ask(q: String, opts: List<String>): Int {
        val res = CompletableDeferred<Int>()
        h.post {
            askTv.text = q
            askRow.removeAllViews()
            opts.forEachIndexed { i, o -> askRow.addView(btn(o) { done(res, i) }) }
            askRow.addView(btn("⏹ Stopp", 0xFFB3261E.toInt()) { done(res, -1) })
            ctrl.visibility = View.GONE; askBox.visibility = View.VISIBLE
        }
        return res.await()
    }

    private fun done(res: CompletableDeferred<Int>, v: Int) {
        askBox.visibility = View.GONE; ctrl.visibility = View.VISIBLE
        res.complete(v)
    }

    override suspend fun pickPoint(hint: String): Pair<Float, Float>? {
        val res = CompletableDeferred<Pair<Float, Float>?>()
        h.post {
            val hintTv = TextView(svc).apply {
                text = hint; setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8)); background = bg(0xDD202124.toInt(), dp(10))
            }
            val cancel = btn("✕ Abbrechen", 0xFFB3261E.toInt()) { }
            val v = object : FrameLayout(svc) {
                override fun onTouchEvent(e: MotionEvent): Boolean {
                    if (e.action == MotionEvent.ACTION_UP) {
                        val inCancel = e.rawY < dp(120) && e.rawX > svc.width - dp(140)
                        res.complete(if (inCancel) null else Pair(e.rawX / svc.width, e.rawY / svc.height))
                    }
                    return true
                }
            }.apply {
                setBackgroundColor(0x33000000)
                addView(hintTv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
                addView(cancel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(40), dp(8), 0) })
            }
            val p = WindowManager.LayoutParams(
                svc.width, svc.height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START }
            if (runCatching { wm.addView(v, p) }.isSuccess) pickView = v else res.complete(null)
        }
        val r = res.await()
        h.post { pickView?.let { v -> runCatching { wm.removeView(v) } }; pickView = null }
        h.post { }
        kotlinx.coroutines.delay(150)
        return r
    }

    override fun close() {
        h.post {
            listOf<View?>(root, live, pickView).forEach { v -> v?.let { runCatching { wm.removeView(it) } } }
            root = null; live = null; pickView = null
        }
    }
}
