package dev.flowtap.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import dev.flowtap.data.Store
import dev.flowtap.engine.Live
import dev.flowtap.engine.Ocr
import dev.flowtap.engine.RunLog
import dev.flowtap.engine.InventoryVision
import dev.flowtap.engine.Vision
import dev.flowtap.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class PickMode { REGION, POINT, SWIPE }

/**
 * Das schwebende "Flyover". Laeuft als TYPE_ACCESSIBILITY_OVERLAY - dafuer ist KEINE
 * "Ueber anderen Apps einblenden"-Berechtigung noetig, die Bedienungshilfe reicht.
 */
class Overlay(private val svc: FlowAccessibilityService) {
    private val wm = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var posX = -1
    private var posY = -1

    private val sc: Float get() = Store.uiScale.value
    private fun dp(v: Int) = (v * svc.resources.displayMetrics.density * sc).toInt()
    private fun sp(v: Float) = v * sc
    private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = r.toFloat() }
    private fun circle(color: Int) = GradientDrawable().apply { setColor(color); shape = GradientDrawable.OVAL }

    private lateinit var container: LinearLayout
    private lateinit var handle: TextView
    private lateinit var panel: LinearLayout
    private lateinit var panelScroll: ScrollView
    private var delArmed = false
    private lateinit var scriptLabel: TextView
    private lateinit var pkgLabel: TextView
    private lateinit var logView: TextView
    private lateinit var runBtn: TextView
    private lateinit var statusView: TextView
    private lateinit var pendRow: LinearLayout
    private lateinit var pendBtn: TextView
    private lateinit var params: WindowManager.LayoutParams
    private var attached = false
    private var expanded = false

    // ---------- Aufbau ----------

    fun show() {
        if (attached) return
        build()
        wm.addView(container, params)
        attached = true
        observe()
    }

    fun rebuild() {
        if (!attached) return
        val was = expanded
        posX = params.x; posY = params.y
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        hideDebug(); closeEditor()
        runCatching { wm.removeView(container) }
        attached = false
        show()
        setExpanded(was)
    }

    private fun rescale(d: Float) {
        Store.setUiScale(Store.uiScale.value + d)
        rebuild()
    }

    fun destroy() {
        closeKeepDialog()
        Live.capHook = null
        hideDebug(); closeEditor()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        if (attached) runCatching { wm.removeView(container) }
        attached = false
    }

    fun toggleVisible() {
        container.visibility = if (container.visibility == View.VISIBLE) View.GONE else View.VISIBLE
    }

    fun isVisible() = attached && container.visibility == View.VISIBLE

    private fun btn(label: String, onClick: () -> Unit) = TextView(svc).apply {
        text = label
        textSize = sp(12f)
        setTextColor(Color.WHITE)
        setPadding(dp(8), dp(7), dp(8), dp(7))
        background = round(0xFF3C4043.toInt(), dp(8))
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
    }

    private fun row(vararg v: View) = LinearLayout(svc).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        v.forEach { addView(it) }
    }

    private fun build() {
        handle = TextView(svc).apply {
            text = "FT"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = sp(13f)
            typeface = Typeface.DEFAULT_BOLD
            background = circle(0xCC3949AB.toInt())
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }
        scriptLabel = TextView(svc).apply {
            setTextColor(Color.WHITE); textSize = sp(13f); maxLines = 1; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        pkgLabel = TextView(svc).apply { setTextColor(0xFF9AA0A6.toInt()); textSize = sp(10f); maxLines = 1 }
        logView = TextView(svc).apply {
            setTextColor(0xFFBDC1C6.toInt()); textSize = sp(10f)
            setPadding(dp(4), dp(4), dp(4), 0)
        }
        runBtn = btn("▶ Start") { toggleRun() }
        statusView = TextView(svc).apply {
            setTextColor(Color.WHITE); textSize = sp(11f); maxLines = 3
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = round(0xCC202124.toInt(), dp(8))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(minOf(dp(240), (svc.width * 0.9f).toInt()), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
        }
        pendBtn = btn("🎯") { doPending() }
        pendRow = row(pendBtn, btn("✕") { Pending.req.value = null }).apply { visibility = View.GONE }

        panel = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = round(0xE6202124.toInt(), dp(12))
            layoutParams = LinearLayout.LayoutParams(minOf(dp(300), (svc.width * 0.96f).toInt()), LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(row(btn("A−") { rescale(-0.15f) }, btn("A+") { rescale(0.15f) }, btn("▾ Zu") { setExpanded(false) }))
            addView(pkgLabel)
            addView(pendRow)
            addView(row(btn("◀") { cycle(-1) }, scriptLabel, btn("▶") { cycle(1) }))
            addView(row(btn("＋ Script") { newScript(false) }, btn("🧩 Baustein") { newScript(true) }))
            addView(row(runBtn, btn("● Rec") { startRec() }, btn("🔍 Scan") { scan() }))
            addView(row(btn("＋ Tap") { addTap() }, btn("🖼 Bild") { addImage(false) }, btn("⏳ Warte") { addImage(true) }))
            addView(row(btn("🔤 Text") { addText() }, btn("🎨 Pixel") { addPixel() }, btn("⇢ Swipe") { addSwipe() }))
            addView(row(btn("🧱 Element") { addElement() }, btn("👁 Zeige") { toggleDebug() }, btn("✏ Editor") { openEditor() }))
            addView(row(btn("📎 App binden") { bindApp() }, btn("↩ Letzten weg") { modify { it.dropLast(1) } }, btn("🧹 Log") { RunLog.clear() }))
            addView(row(btn("📲 App-Start") { addLaunch() }, btn("📸 Analyse") { analyze() }, btn("🧭 Erkunden") { startExplore() }))
            addView(row(btn("🎞 Szene erfassen") { sceneCapture() }, btn("🎒 Behalten-Liste") { openKeepDialog() }))
            addView(row(btn("🔍 HUD erfassen") { startExplore(true) }, btn("📤 Letzten Lauf teilen") { if (!dev.flowtap.engine.RunRecorder.shareLatestZip(svc.applicationContext)) RunLog.add("Noch kein Lauf gespeichert") }))
            addView(logView)
        }

        // Panel scrollbar und hoechstens 80 % der Bildschirmhoehe - bleibt auch bei grosser Schrift bedienbar
        panelScroll = object : ScrollView(svc) {
            override fun onMeasure(w: Int, h: Int) {
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec((svc.height * 0.8f).toInt(), View.MeasureSpec.AT_MOST))
            }
        }.apply {
            addView(panel)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(minOf(dp(300), (svc.width * 0.96f).toInt()), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        container = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            addView(handle)
            addView(statusView)
            addView(panelScroll)
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (posX < 0) dp(8) else posX
            y = if (posY < 0) dp(120) else posY
        }

        handle.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = params.x; sy = params.y; tx = e.rawX; ty = e.rawY; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                        if (moved) {
                            params.x = sx + dx; params.y = sy + dy; wm.updateViewLayout(container, params)
                            showCloseTarget()
                            highlightClose(overClose(e.rawX, e.rawY))
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) onHandleTap()
                        else {
                            val over = overClose(e.rawX, e.rawY)
                            hideCloseTarget()
                            if (over) closeAll()
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> hideCloseTarget()
                }
                return true
            }
        })
    }

    // ---------- Ziehen auf das X = ganze App schliessen ----------

    private var closeView: TextView? = null

    private fun showCloseTarget() {
        if (closeView != null) return
        val v = TextView(svc).apply {
            text = "✕"; gravity = Gravity.CENTER; textSize = 24f; setTextColor(Color.WHITE)
            background = circle(0xCC424242.toInt())
        }
        val p = WindowManager.LayoutParams(
            dp(64), dp(64), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = dp(60) }
        runCatching { wm.addView(v, p); closeView = v }
    }

    private fun hideCloseTarget() {
        closeView?.let { v -> runCatching { wm.removeView(v) } }
        closeView = null
    }

    private fun overClose(rx: Float, ry: Float): Boolean {
        val cx = svc.width / 2f
        val cy = svc.height - dp(60) - dp(32).toFloat()
        return hypot(rx - cx, ry - cy) < dp(80)
    }

    private fun highlightClose(on: Boolean) {
        closeView?.background = circle(if (on) 0xFFD32F2F.toInt() else 0xCC424242.toInt())
    }

    /** Stoppt den Lauf, beendet die Erfassung und schaltet die Bedienungshilfe ab (Neustart: in den Einstellungen wieder einschalten). */
    private fun closeAll() {
        Runner.stop()
        Pending.req.value = null
        CaptureService.stop(svc)
        RunLog.add("FlowTap beendet")
        svc.disableSelf()
    }

    private var liveView: LiveView? = null

    private fun showLive() {
        if (liveView != null || Store.liveMode.value == 0) return
        val v = LiveView(svc)
        val p = fullParams().apply { flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE }
        if (runCatching { wm.addView(v, p) }.isSuccess) { liveView = v; dev.flowtap.engine.Live.visible = true }
    }

    private fun hideLive() {
        liveView?.let { v -> runCatching { wm.removeView(v) } }
        liveView = null
        dev.flowtap.engine.Live.visible = false
    }

    private fun observe() {
        scope.launch { RunLog.lines.collect { logView.text = it.takeLast(5).joinToString("\n") } }
        scope.launch {
            Runner.running.collect { r ->
                handle.text = if (r) "■" else "FT"
                handle.background = circle(if (r) 0xCCD32F2F.toInt() else 0xCC3949AB.toInt())
                runBtn.text = if (r) "■ Stop" else "▶ Start"
                // Bildschirm waehrend des Laufs wach halten
                params.flags = if (r) params.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                else params.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
                runCatching { wm.updateViewLayout(container, params) }
                if (r) setExpanded(false)
                if (r) showLive() else hideLive()
                statusView.visibility = if (r && statusView.text.isNotEmpty()) View.VISIBLE else View.GONE
            }
        }
        var prevVis = View.VISIBLE
        Live.capHook = { c ->
            container.post {
                if (!dev.flowtap.engine.Explorer.running.value) {
                    if (c) { prevVis = container.visibility; if (prevVis == View.VISIBLE) container.visibility = View.INVISIBLE }
                    else if (container.visibility == View.INVISIBLE) container.visibility = prevVis
                }
            }
        }
        scope.launch {
            dev.flowtap.engine.Explorer.running.collect { r -> container.visibility = if (r) View.GONE else View.VISIBLE }
        }
        scope.launch {
            Runner.status.collect {
                statusView.text = it
                statusView.visibility = if (Runner.running.value && it.isNotEmpty()) View.VISIBLE else View.GONE
            }
        }
        scope.launch {
            Pending.req.collect { r ->
                pendRow.visibility = if (r == null) View.GONE else View.VISIBLE
                if (r != null) { pendBtn.text = "🎯 " + r.label; setExpanded(true) }
            }
        }
        scope.launch {
            combine(Store.scripts, Store.currentScriptId) { l, id -> l.firstOrNull { it.id == id }?.let { (if (it.module) "🧩 " else "") + it.name } ?: "(kein Script)" }
                .collect { scriptLabel.text = it }
        }
    }

    private fun setExpanded(v: Boolean) {
        expanded = v
        panelScroll.visibility = if (v) View.VISIBLE else View.GONE
    }

    private fun onHandleTap() {
        if (Runner.running.value) Runner.stop() else setExpanded(!expanded)
    }

    fun onForegroundChanged(pkg: String) {
        scope.launch {
            pkgLabel.text = "App: $pkg"
            if (!Runner.running.value) {
                Store.scripts.value.firstOrNull { it.targetPackage == pkg }?.let {
                    if (Store.currentScriptId.value != it.id) {
                        Store.setCurrent(it.id)
                        RunLog.add("Script automatisch gewaehlt: ${it.name}")
                    }
                    if (it.autoStart) {
                        RunLog.add("Auto-Start in 5 s (Stop: roter Punkt)")
                        Runner.start(it, delayMs = 5000)
                    }
                }
            }
        }
    }

    // ---------- Aktionen ----------

    private fun cycle(d: Int) {
        val l = Store.scripts.value
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.id == Store.currentScriptId.value }
        Store.setCurrent(l[((if (i < 0) 0 else i) + d + l.size) % l.size].id)
    }

    private fun toggleRun() {
        if (Runner.running.value) { Runner.stop(); return }
        val s = Store.get(Store.currentScriptId.value)
        if (s == null) RunLog.add("Kein Script gewaehlt / vorhanden") else Runner.start(s)
    }

    private fun append(vararg steps: Step) {
        val cur = Store.get(Store.currentScriptId.value)
            ?: Script(name = "Aufnahme ${java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.GERMANY).format(java.util.Date())}")
                .also { Store.setCurrent(it.id) }
        Store.save(cur.copy(steps = cur.steps + steps))
        steps.forEach { RunLog.add("+ " + it.describe()) }
    }

    private fun newScript(module: Boolean) {
        val n = Store.scripts.value.count { it.module == module } + 1
        val s = Script(name = (if (module) "Baustein " else "Script ") + n, module = module)
        Store.save(s)
        Store.setCurrent(s.id)
        RunLog.add("Neu angelegt: ${s.name} (jetzt aktiv - Schritte landen hier)")
    }

    // ---------- Ort/Bereich eines bestehenden Schritts neu waehlen (Auftrag aus der App) ----------

    private fun applyStep(r: PendingReq, f: (Step) -> Step) {
        val s = Store.get(r.scriptId) ?: return
        Store.save(s.copy(
            steps = s.steps.mapDeep { if (it.id == r.targetId) f(it) else it },
            watchers = s.watchers.map { w -> w.copy(steps = w.steps.mapDeep { if (it.id == r.targetId) f(it) else it }) }
        ))
        Pending.req.value = null
        RunLog.add("Uebernommen: ${r.label}")
    }

    private fun applyCond(r: PendingReq, f: (Cond) -> Cond) {
        val s = Store.get(r.scriptId) ?: return
        val fs: (Step) -> Step = { if (it.id == r.targetId) it.copy(cond = f(it.cond)) else it }
        Store.save(s.copy(
            steps = s.steps.mapDeep(fs),
            watchers = s.watchers.map { w ->
                w.copy(cond = if (w.id == r.targetId) f(w.cond) else w.cond, steps = w.steps.mapDeep(fs))
            }
        ))
        Pending.req.value = null
        RunLog.add("Uebernommen: ${r.label}")
    }

    /** Aktueller Suchbereich des Ziel-Schritts, damit man beim Neu-Waehlen sieht, wo er jetzt liegt */
    private fun currentRegion(r: PendingReq): FloatArray? {
        val s = Store.get(r.scriptId) ?: return null
        val inSteps = s.allSteps().firstOrNull { it.id == r.targetId }?.cond?.region
        val reg = inSteps ?: s.watchers.firstOrNull { it.id == r.targetId }?.cond?.region ?: return null
        return if (reg.isFull) null else floatArrayOf(reg.x, reg.y, reg.w, reg.h)
    }

    private fun doPending() {
        val r = Pending.req.value ?: return
        when (r.kind) {
            PendingKind.POINT -> pick(PickMode.POINT, "Neuen Punkt waehlen") { _, p ->
                applyStep(r) { it.copy(x = p[0], y = p[1]) }
            }
            PendingKind.SWIPE -> pick(PickMode.SWIPE, "Neue Wisch-Linie ziehen") { _, p ->
                applyStep(r) { it.copy(x = p[0], y = p[1], x2 = p[2], y2 = p[3]) }
            }
            PendingKind.AREA -> pick(PickMode.REGION, "Suchbereich: Rahmen verschieben, Ecken ziehen, dann Uebernehmen", currentRegion(r)) { _, p ->
                applyCond(r) { it.copy(region = Region(p[0], p[1], p[2], p[3])) }
            }
            PendingKind.PIXEL -> pick(PickMode.POINT, "Punkt fuer die Farbpruefung waehlen") { bmp, p ->
                val col = bmp.getPixel((p[0] * bmp.width).toInt().coerceIn(0, bmp.width - 1), (p[1] * bmp.height).toInt().coerceIn(0, bmp.height - 1))
                applyCond(r) { it.copy(x = p[0], y = p[1], color = col) }
            }
            PendingKind.NEWIMAGE -> pick(PickMode.REGION, "Rahmen um das neue Bild ziehen") { bmp, p ->
                val crop = Vision.cropRel(bmp, p[0], p[1], p[2], p[3])
                val id = Store.saveTemplate(crop)
                val roi = Region(p[0], p[1], p[2], p[3]).padded(0.12f)
                applyCond(r) { it.copy(template = id, region = roi) }
            }
        }
    }

    // ---------- Aenderungen am aktuellen Script (mit Rueckgaengig) ----------

    private val undoStack = ArrayList<Script>()

    private fun modify(f: (List<Step>) -> List<Step>) {
        val s = Store.get(Store.currentScriptId.value) ?: run { RunLog.add("Kein Script"); return }
        undoStack.add(s)
        if (undoStack.size > 30) undoStack.removeAt(0)
        Store.save(s.copy(steps = f(s.steps)))
    }

    private fun undo() {
        val prev = undoStack.removeLastOrNull()
        if (prev == null) { RunLog.add("Nichts zum Rueckgaengigmachen"); return }
        Store.save(prev)
        RunLog.add("Rueckgaengig gemacht")
    }

    /** Element (Button/Text) per Bedienungshilfe waehlen - nur bei normalen Apps, Spiele haben meist keinen UI-Baum */
    private fun addElement() = pick(PickMode.POINT, "Tippe auf das UI-Element (Button/Text)") { _, r ->
        val n = svc.nodeAt(r[0] * svc.width, r[1] * svc.height)
        if (n == null) RunLog.add("Kein UI-Element erkannt (Spiel? Dann Bild oder Text nutzen)")
        else append(Step(type = StepType.TAP_IMAGE, cond = Cond(type = CondType.NODE, text = n.text, viewId = n.viewId), timeoutMs = 5000, ms = 400))
    }

    // ---------- Markierungen einblenden (Suchbereiche, Tap-Punkte) ----------

    private var debugView: View? = null

    private fun hideDebug() {
        debugView?.let { v -> runCatching { wm.removeView(v) } }
        debugView = null
    }

    private fun toggleDebug() {
        if (debugView != null) { hideDebug(); return }
        val s = Store.get(Store.currentScriptId.value) ?: run { RunLog.add("Kein Script"); return }
        val items = ArrayList<DebugItem>()
        fun addCond(c: Cond, label: String) {
            when (c.type) {
                CondType.IMAGE, CondType.TEXT -> if (!c.region.isFull) items.add(DebugItem(0, c.region.x, c.region.y, c.region.w, c.region.h, label))
                CondType.PIXEL -> items.add(DebugItem(1, c.x, c.y, 0f, 0f, label))
                else -> {}
            }
        }
        var n = 0
        s.allSteps().forEach { st ->
            n++
            val lb = "$n"
            when (st.type) {
                StepType.TAP, StepType.LONG_PRESS, StepType.PINCH -> items.add(DebugItem(1, st.x, st.y, 0f, 0f, lb))
                StepType.SWIPE -> items.add(DebugItem(2, st.x, st.y, st.x2, st.y2, lb))
                StepType.OCR_TO_VAR -> if (!st.cond.region.isFull) items.add(DebugItem(0, st.cond.region.x, st.cond.region.y, st.cond.region.w, st.cond.region.h, lb))
                StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE -> addCond(st.cond, lb)
                else -> {}
            }
        }
        s.watchers.forEach { addCond(it.cond, "W") }
        val v = DebugView(svc, items, dp(14).toFloat())
        wm.addView(v, fullParams().apply { flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE })
        debugView = v
        RunLog.add("${items.size} Markierungen sichtbar (10 s, Nummer = Schritt)")
        scope.launch { delay(10000); if (debugView === v) hideDebug() }
    }

    // ---------- Flow-Editor im Flyover: Schritte ansehen, sortieren, loeschen, testen ----------

    private var editorView: View? = null
    private var editorList: LinearLayout? = null
    private var editorTitle: TextView? = null
    private var editorJob: kotlinx.coroutines.Job? = null
    private var resetArmed = false

    private fun closeEditor() {
        editorJob?.cancel(); editorJob = null
        editorView?.let { v -> runCatching { wm.removeView(v) } }
        editorView = null; editorList = null; editorTitle = null
    }

    private fun openEditor() {
        if (editorView != null) { closeEditor(); return }
        val w = minOf(dp(560), (svc.width * 0.96f).toInt())
        val h = (svc.height * 0.72f).toInt()
        val title = TextView(svc).apply {
            setTextColor(Color.WHITE); textSize = sp(14f); typeface = Typeface.DEFAULT_BOLD; maxLines = 1; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val list = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(svc).apply {
            addView(list)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val resetBtn = btn("🗑 Alles loeschen") {}
        resetBtn.setOnClickListener {
            if (!resetArmed) {
                resetArmed = true
                resetBtn.text = "⚠ Sicher? Nochmal tippen"
                scope.launch { delay(3000); resetArmed = false; resetBtn.text = "🗑 Alles loeschen" }
            } else {
                resetArmed = false
                resetBtn.text = "🗑 Alles loeschen"
                modify { emptyList() }
                RunLog.add("Script geleert")
            }
        }
        val delBtn = btn("🗑 Script loeschen") {}
        delBtn.setOnClickListener {
            if (!delArmed) {
                delArmed = true
                delBtn.text = "⚠ Ganzes Script loeschen? Nochmal tippen"
                scope.launch { delay(3000); delArmed = false; delBtn.text = "🗑 Script loeschen" }
            } else {
                delArmed = false
                delBtn.text = "🗑 Script loeschen"
                val id = Store.currentScriptId.value
                val next = Store.scripts.value.firstOrNull { it.id != id }
                Store.delete(id)
                Store.setCurrent(next?.id ?: "")
                RunLog.add("Script geloescht")
            }
        }
        val root = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = round(0xF2202124.toInt(), dp(14))
            addView(row(btn("◀") { cycle(-1) }, title, btn("▶") { cycle(1) }))
            addView(row(btn("↶ Zurueck") { undo() }, resetBtn, btn("✕ Zu") { closeEditor() }))
            addView(row(delBtn))
            addView(scroll)
        }
        val p = WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        wm.addView(root, p)
        editorView = root; editorList = list; editorTitle = title
        editorJob = scope.launch {
            combine(Store.scripts, Store.currentScriptId) { _, _ -> Unit }.collect { renderEditor() }
        }
    }

    private fun renderEditor() {
        val list = editorList ?: return
        list.removeAllViews()
        val s = Store.get(Store.currentScriptId.value)
        editorTitle?.text = if (s == null) "(kein Script)" else (if (s.module) "🧩 " else "") + s.name + "  (${s.steps.size})"
        if (s == null) return
        if (s.steps.isEmpty()) {
            list.addView(TextView(svc).apply {
                text = "Noch leer. Nimm im Panel Schritte auf (＋ Tap, 🖼 Bild, ● Rec ...)."
                setTextColor(0xFFBDC1C6.toInt()); textSize = sp(12f); setPadding(dp(6), dp(10), dp(6), dp(10))
            })
        }
        var n = 0
        fun addRows(steps: List<Step>, depth: Int) {
            for (st in steps) {
                n++
                list.addView(stepRow(n, st, depth))
                addRows(st.body, depth + 1)
                addRows(st.elseBody, depth + 1)
            }
        }
        addRows(s.steps, 0)
    }

    private fun repickKinds(st: Step): List<Pair<String, PendingKind>> = when (st.type) {
        StepType.TAP, StepType.LONG_PRESS, StepType.PINCH -> listOf("🎯" to PendingKind.POINT)
        StepType.SWIPE -> listOf("🎯" to PendingKind.SWIPE)
        StepType.OCR_TO_VAR -> listOf("▭" to PendingKind.AREA)
        StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE -> when (st.cond.type) {
            CondType.IMAGE -> listOf("🖼" to PendingKind.NEWIMAGE, "▭" to PendingKind.AREA)
            CondType.TEXT -> listOf("▭" to PendingKind.AREA)
            CondType.PIXEL -> listOf("🎯" to PendingKind.PIXEL)
            else -> emptyList()
        }
        else -> emptyList()
    }

    private fun startRepick(st: Step, kind: PendingKind) {
        Pending.req.value = PendingReq(Store.currentScriptId.value, st.id, kind, st.describe().take(24))
        closeEditor()
        doPending()
    }

    private fun adjustMs(id: String, dir: Int) = modify { steps ->
        steps.mapDeep { x ->
            if (x.id != id) x else {
                val d = if (x.ms >= 2000) 500L else if (x.ms >= 500) 250L else 100L
                x.copy(ms = (x.ms + dir * d).coerceAtLeast(0))
            }
        }
    }

    private fun testStep(st: Step) {
        val s = Store.get(Store.currentScriptId.value) ?: return
        closeEditor()
        Runner.start(s, listOf(st), delayMs = 3000)
    }

    private fun stepRow(n: Int, st: Step, depth: Int): View {
        val active = Runner.currentStepId.value == st.id
        val txt = TextView(svc).apply {
            text = "  ".repeat(depth) + "$n. " + (if (st.enabled) "" else "(aus) ") + st.describe()
            setTextColor(if (st.enabled) Color.WHITE else 0xFF80868B.toInt()); textSize = sp(12f)
        }
        val line = LinearLayout(svc).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(btn(if (st.enabled) "◉" else "○") { modify { l -> l.mapDeep { x -> if (x.id == st.id) x.copy(enabled = !x.enabled) else x } } })
            addView(btn("↑") { modify { l -> l.moveDeep(st.id, -1) } })
            addView(btn("↓") { modify { l -> l.moveDeep(st.id, 1) } })
            addView(btn("⧉") { modify { l -> l.dupDeep(st.id) } })
            addView(btn("✕") { modify { l -> l.removeDeep(st.id) } })
            addView(btn("−⏱") { adjustMs(st.id, -1) })
            addView(btn("+⏱") { adjustMs(st.id, 1) })
            if (st.type == StepType.TAP_IMAGE || st.type == StepType.WAIT_COND || st.type == StepType.ENSURE) {
                addView(btn("−⌛") { adjustTimeout(st.id, -1) })
                addView(btn("+⌛") { adjustTimeout(st.id, 1) })
            }
            addView(btn("▶") { testStep(st) })
            repickKinds(st).forEach { k -> addView(btn(k.first) { startRepick(st, k.second) }) }
        }
        return LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            background = round(if (active) 0xFF1A73E8.toInt() else 0xFF303134.toInt(), dp(8))
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(0, dp(3), 0, dp(3)) }
            addView(txt)
            addView(HorizontalScrollView(svc).apply { addView(line) })
        }
    }

    /** Fuegt "App starten" fuer die gerade geoeffnete App ein (danach 4 s warten) */
    /** Screenshot + Bedienelemente + Texte -> Analyse in der Bibliothek */
    /** 5 s Vorlauf, dann 16 kleine Bilder in ca. 4 s (640 px, JPEG): zum Auswerten von Metin-Leuchten (Flackern, Farben) ohne Videodatei */
    private var keepView: View? = null

    private fun closeKeepDialog() {
        keepView?.let { v -> runCatching { wm.removeView(v) } }
        keepView = null
    }

    /** Behalten-Liste fuers Inventar-Aufraeumen: Namen antippen = entfernen, Feld = hinzufuegen, "Aus offenem Item" liest den Namen vom Popup */
    private fun openKeepDialog() {
        if (keepView != null) { closeKeepDialog(); return }
        val items = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        val input = android.widget.EditText(svc).apply {
            hint = "Item-Name"; setTextColor(Color.WHITE); setHintTextColor(0xFF9AA0A6.toInt()); textSize = sp(13f)
            setSingleLine(true); background = round(0xFF3C4043.toInt(), dp(8)); setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun refresh() {
            items.removeAllViews()
            Store.keepIcons.value.sortedBy { Store.iconName(it.first).lowercase() }.forEach { (id, rows) ->
                val bmp = Store.keepIconBitmap(id)
                items.addView(row(
                    android.widget.ImageView(svc).apply { setImageBitmap(bmp); layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)); setBackgroundColor(0xFF000000.toInt()) },
                    TextView(svc).apply { text = "  " + Store.iconName(id).ifBlank { "Bild (ohne Name)" }; textSize = sp(13f); setTextColor(Color.WHITE); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) },
                    btn("↕ $rows") { Store.setKeepRows(id, if (rows >= 3) 1 else rows + 1); refresh() },
                    btn("✕") { Store.removeKeepIcon(id); refresh() }
                ))
            }
            Store.keepItems.value.forEach { name ->
                items.addView(row(
                    TextView(svc).apply { text = name; textSize = sp(13f); setTextColor(Color.WHITE); setPadding(dp(6), dp(5), dp(6), dp(5)); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) },
                    btn("✕") { Store.setKeep(Store.keepItems.value - name); refresh() }
                ))
            }
        }
        val bonusBox = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        val bonusInput = android.widget.EditText(svc).apply {
            hint = "Bonus-Text, z.B. Chance auf EXP"; setTextColor(Color.WHITE); setHintTextColor(0xFF9AA0A6.toInt()); textSize = sp(13f)
            setSingleLine(true); background = round(0xFF3C4043.toInt(), dp(8)); setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun refreshBonus() {
            bonusBox.removeAllViews()
            if (Store.keepBonus.value.isEmpty()) bonusBox.addView(TextView(svc).apply { text = "(keine - Boni zaehlen nicht)"; textSize = sp(12f); setTextColor(0xFF9AA0A6.toInt()) })
            Store.keepBonus.value.forEach { b ->
                bonusBox.addView(row(
                    TextView(svc).apply { text = b; textSize = sp(13f); setTextColor(0xFF8AB4F8.toInt()); setPadding(dp(6), dp(5), dp(6), dp(5)); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) },
                    btn("✕") { Store.setKeepBonus(Store.keepBonus.value - b); refreshBonus() }
                ))
            }
        }
        fun addBonus(n: String) {
            val t = n.trim()
            if (t.isNotEmpty() && Store.keepBonus.value.none { it.equals(t, true) }) Store.setKeepBonus(Store.keepBonus.value + t)
            refreshBonus()
        }
        fun add(n: String) {
            val t = n.trim()
            if (t.isNotEmpty() && Store.keepItems.value.none { it.equals(t, true) }) Store.setKeep(Store.keepItems.value + t)
            refresh()
        }
        val picker = LinearLayout(svc).apply { orientation = LinearLayout.VERTICAL }
        fun pickIcons() {
            scope.launch {
                keepView?.visibility = View.GONE; container.visibility = View.GONE
                delay(450)
                val b = svc.screenshot()
                keepView?.visibility = View.VISIBLE; container.visibility = View.VISIBLE
                if (b == null) { RunLog.add("Kein Screenshot moeglich"); return@launch }
                val cx0 = (b.width * 0.55f).toInt(); val cy0 = (b.height * 0.04f).toInt()
                val crop = Bitmap.createBitmap(b, cx0, cy0, b.width - cx0, (b.height * 0.34f).toInt())
                val res = runCatching { Ocr.recognize(crop) }.getOrNull()
                val ln = res?.textBlocks?.flatMap { it.lines }?.firstOrNull { it.text.lowercase().contains("inventar") && it.boundingBox != null }
                if (ln == null) { RunLog.add("Inventar nicht offen - erst Inventar (Tab II) oeffnen"); return@launch }
                val tx = cx0 + ln.boundingBox!!.exactCenterX(); val ty = cy0 + ln.boundingBox!!.exactCenterY()
                val W = b.width.toFloat(); val H = b.height.toFloat()
                val thumbs = ArrayList<Bitmap>()
                for (r in 0 until 8) for (c in 0 until 6) {
                    val fx = (tx + (-0.1013f + c * 0.0386f) * W) / W; val fy = (ty + (0.122f + r * 0.0838f) * H) / H
                    if (InventoryVision.slotFilled(b, fx, fy, 0.0386f, 0.0838f)) InventoryVision.slotCrop(b, fx, fy, 0.0386f, 0.0838f)?.let { thumbs.add(it) }
                }
                picker.removeAllViews()
                if (thumbs.isEmpty()) { RunLog.add("Keine Items im Inventar gefunden"); return@launch }
                picker.addView(TextView(svc).apply { text = "Tippe das Item, das bleiben soll:"; textSize = sp(12f); setTextColor(0xFF9AA0A6.toInt()) })
                thumbs.chunked(5).forEach { rowT ->
                    picker.addView(row(*rowT.map { t ->
                        android.widget.ImageView(svc).apply {
                            setImageBitmap(t); setBackgroundColor(0xFF000000.toInt())
                            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
                            setOnClickListener {
                                val nm = input.text.toString().trim()
                                if (nm.isEmpty()) { RunLog.add("Erst oben den Item-Namen eintragen, dann das Bild antippen"); android.widget.Toast.makeText(svc, "Erst oben den Item-Namen eintragen, dann das Bild antippen", android.widget.Toast.LENGTH_LONG).show() }
                                else { add(nm); input.setText(""); Store.addKeepIcon(t, 1, nm); picker.removeAllViews(); refresh(); RunLog.add("Item-Bild zu \"$nm\" gespeichert") }
                            }
                        } as View
                    }.toTypedArray()))
                }
            }
        }
        fun fromPopup() {
            scope.launch {
                keepView?.visibility = View.GONE; container.visibility = View.GONE
                delay(450)
                val b = svc.screenshot()
                keepView?.visibility = View.VISIBLE; container.visibility = View.VISIBLE
                if (b == null) { RunLog.add("Kein Screenshot moeglich"); return@launch }
                val x0 = (b.width * 0.30f).toInt(); val y0 = (b.height * 0.10f).toInt()
                val crop = Bitmap.createBitmap(b, x0, y0, (b.width * 0.40f).toInt(), (b.height * 0.30f).toInt())
                val res = runCatching { Ocr.recognize(crop) }.getOrNull()
                val line = res?.textBlocks?.flatMap { it.lines }?.filter { it.boundingBox != null }?.minByOrNull { it.boundingBox!!.top }
                val name = line?.text?.replace(Regex("\\s*\\+\\s*\\d+\\s*$"), "")?.trim().orEmpty()
                if (name.length < 3) RunLog.add("Kein Item-Popup erkannt - erst ein Item im Inventar antippen") else { add(name); RunLog.add("Behalten: $name") }
            }
        }
        refresh(); refreshBonus()
        // Liste kann laenger als der Bildschirm werden: Inhalt scrollt, Titel und "Fertig" bleiben stehen
        val content = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            addView(items)
            addView(row(input, btn("＋") { add(input.text.toString()); input.setText("") }))
            addView(TextView(svc).apply { text = "Boni (Item mit diesem Text im Popup bleibt)"; textSize = sp(13f); setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD); setPadding(0, dp(8), 0, 0) })
            addView(bonusBox)
            addView(row(bonusInput, btn("＋") { addBonus(bonusInput.text.toString()); bonusInput.setText("") }))
            addView(picker)
            addView(row(btn("🖼 Item aus Inventar") { pickIcons() }, btn("📷 Name aus Popup") { fromPopup() }))
        }
        val scroll = android.widget.ScrollView(svc).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            addView(content)
        }
        val panel = LinearLayout(svc).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = round(0xF2202124.toInt(), dp(14))
            addView(TextView(svc).apply { text = "🎒 Behalten (alles andere wird gedroppt)"; textSize = sp(13f); setTextColor(Color.WHITE); setTypeface(null, Typeface.BOLD) })
            addView(scroll)
            addView(row(btn("Fertig") { closeKeepDialog() }))
        }
        val p = WindowManager.LayoutParams(
            minOf(dp(300), (svc.width * 0.8f).toInt()), (svc.height * 0.86f).toInt(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(16); softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE }
        runCatching { wm.addView(panel, p); keepView = panel }
    }

    private fun sceneCapture() {
        if (Runner.running.value) { RunLog.add("Erst den laufenden Flow stoppen"); return }
        scope.launch {
            setExpanded(false)
            android.widget.Toast.makeText(svc, "Szene-Aufnahme startet in 5 s - Metin im Bild halten, Charakter nicht bewegen", android.widget.Toast.LENGTH_LONG).show()
            delay(5000)
            container.visibility = View.GONE
            delay(450)
            val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
            val dir = java.io.File(svc.cacheDir, "szene_$ts").also { it.mkdirs() }
            var n = 0
            for (i in 0 until 16) {
                val b = svc.screenshot()
                if (b != null) {
                    withContext(Dispatchers.Default) {
                        val sm = android.graphics.Bitmap.createScaledBitmap(b, 640, (b.height * 640f / b.width).toInt(), true)
                        java.io.File(dir, "f_%02d.jpg".format(i)).outputStream().use { sm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, it) }
                        if (i == 0) java.io.File(dir, "voll.jpg").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
                    }
                    n++
                }
                delay(150)
            }
            container.visibility = View.VISIBLE
            if (n < 4) { RunLog.add("Szene: zu wenige Bilder (App sperrt Screenshots?)"); return@launch }
            val share = java.io.File(svc.cacheDir, "share").also { it.mkdirs() }
            val out = java.io.File(share, "flowtap_szene_$ts.zip")
            java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { z ->
                dir.listFiles().orEmpty().sortedBy { it.name }.forEach { f -> z.putNextEntry(java.util.zip.ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(svc, svc.packageName + ".files", out)
            val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/zip"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, "FlowTap-Szene: $n Bilder in ca. 4 s (f_00..f_15.jpg) + voll.jpg. Bitte dazuschreiben, welcher Metin (Name) zu sehen ist.")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            svc.startActivity(android.content.Intent.createChooser(i, "Szene teilen").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            dir.deleteRecursively()
        }
    }

    private fun analyze() {
        scope.launch {
            RunLog.add("Analyse: Menue blendet sich kurz aus ...")
            container.visibility = View.GONE
            delay(450)
            val shot = svc.screenshot()
            val tree = svc.dumpTree()
            val pkg = svc.currentPkg
            container.visibility = View.VISIBLE
            if (shot == null) { RunLog.add("Analyse fehlgeschlagen: kein Screenshot (App sperrt Screenshots?)"); return@launch }
            Store.saveLastFrame(shot, force = true)
            val a = withContext(Dispatchers.Default) { dev.flowtap.engine.Analyzer.run(shot, tree, pkg) }
            Store.saveAnalysis(a, shot)
            RunLog.add("Analyse gespeichert: ${a.elements.size} Elemente. Oeffne FlowTap > Bibliothek > Analysen.")
        }
    }

    /** Erkunden-Modus: Flyover verschwindet, eine eigene Leiste uebernimmt */
    private fun startExplore(hud: Boolean = false) {
        if (dev.flowtap.engine.Explorer.running.value) return
        if (Runner.running.value) { RunLog.add("Erst den laufenden Flow stoppen"); return }
        setExpanded(false)
        val bar = ExploreBar(svc)
        bar.show()
        dev.flowtap.engine.Explorer.start(svc.applicationContext, svc, bar, { svc.dumpTree() }, svc.currentPkg, hud)
    }

    private fun addLaunch() {
        val p = svc.currentPkg
        if (p.isEmpty()) { RunLog.add("Keine App erkannt - oeffne erst die App"); return }
        append(Step(type = StepType.LAUNCH_APP, text = p, ms = 4000))
    }

    private fun adjustTimeout(id: String, dir: Int) = modify { steps ->
        steps.mapDeep { x ->
            if (x.id != id) x else {
                val d = if (x.timeoutMs >= 10000) 5000L else 1000L
                x.copy(timeoutMs = (x.timeoutMs + dir * d).coerceAtLeast(0))
            }
        }
    }

    private fun bindApp() {
        val cur = Store.get(Store.currentScriptId.value)
        if (cur == null || svc.currentPkg.isEmpty()) { RunLog.add("Kein Script oder keine App erkannt"); return }
        Store.save(cur.copy(targetPackage = svc.currentPkg))
        RunLog.add("Script an ${svc.currentPkg} gebunden")
    }

    private fun addTap() = pick(PickMode.POINT, "Tippe/ziehe auf den Punkt, loslassen = fertig") { _, r ->
        append(Step(type = StepType.TAP, x = r[0], y = r[1], ms = 400))
    }

    private fun addSwipe() = pick(PickMode.SWIPE, "Wisch-Linie ziehen: Start -> Ende") { _, r ->
        append(Step(type = StepType.SWIPE, x = r[0], y = r[1], x2 = r[2], y2 = r[3], holdMs = 350, ms = 400))
    }

    private fun addPixel() = pick(PickMode.POINT, "Punkt waehlen, dessen Farbe geprueft werden soll") { bmp, r ->
        val col = bmp.getPixel((r[0] * bmp.width).toInt().coerceIn(0, bmp.width - 1), (r[1] * bmp.height).toInt().coerceIn(0, bmp.height - 1))
        append(Step(type = StepType.WAIT_COND, cond = Cond(type = CondType.PIXEL, x = r[0], y = r[1], color = col), timeoutMs = 10000, ms = 300))
    }

    /** Rahmen um Bild ziehen -> Template + automatisch eingegrenzter Suchbereich (ROI) */
    private fun addImage(waitOnly: Boolean) = pick(PickMode.REGION, "Rahmen um das Icon/Bild ziehen, bei Bedarf verschieben oder Ecken ziehen, dann Uebernehmen") { bmp, r ->
        scope.launch {
            val crop = Vision.cropRel(bmp, r[0], r[1], r[2], r[3])
            val id = Store.saveTemplate(crop)
            val roi = Region(r[0], r[1], r[2], r[3]).padded(0.12f) // Auto-ROI: Umgebung der Fundstelle
            val score = withContext(Dispatchers.Default) { Vision.find(bmp, crop, roi)?.score ?: 0f }
            val cond = Cond(type = CondType.IMAGE, template = id, region = roi, threshold = 0.85f)
            append(Step(type = if (waitOnly) StepType.WAIT_COND else StepType.TAP_IMAGE, cond = cond, timeoutMs = 5000, ms = 400))
            RunLog.add("Selbsttest %.2f (Bereich automatisch eingegrenzt)".format(score))
        }
    }

    /** Rahmen um Text -> OCR liest den Text und baut direkt die "Warte auf Text"-Bedingung */
    private fun addText() = pick(PickMode.REGION, "Rahmen um den Text ziehen") { bmp, r ->
        scope.launch {
            val crop = Vision.cropRel(bmp, r[0], r[1], r[2], r[3])
            val t = runCatching { Ocr.read(crop) }.getOrDefault("").replace("\n", " ").trim()
            if (t.isEmpty()) RunLog.add("Kein Text erkannt")
            else {
                val cond = Cond(type = CondType.TEXT, text = t, region = Region(r[0], r[1], r[2], r[3]).padded(0.03f))
                append(Step(type = StepType.WAIT_COND, cond = cond, timeoutMs = 5000, ms = 300))
            }
        }
    }

    /** Testet alle Bilder des Scripts gegen den aktuellen Bildschirm und zeigt die Scores (zum Schwellwert-Tuning) */
    private fun scan() {
        val s = Store.get(Store.currentScriptId.value) ?: run { RunLog.add("Kein Script"); return }
        val conds = s.allConds().filter { it.type == CondType.IMAGE }.distinctBy { it.template + it.region }
        if (conds.isEmpty()) { RunLog.add("Script enthaelt keine Bild-Bedingungen"); return }
        container.visibility = View.INVISIBLE
        scope.launch {
            delay(300)
            val bmp = svc.screenshot()
            container.visibility = View.VISIBLE
            if (bmp == null) { RunLog.add("Screenshot fehlgeschlagen"); return@launch }
            withContext(Dispatchers.Default) {
                conds.forEach { c ->
                    val tpl = Store.template(c.template)
                    val m = if (tpl != null) Vision.find(bmp, tpl, c.region) else null
                    RunLog.add(if (m == null) "Scan ${c.template.take(4)}: nicht im Bereich" else
                        "Scan ${c.template.take(4)}: %.2f bei (%d%%,%d%%) %s".format(m.score, (m.cx * 100 / bmp.width).toInt(), (m.cy * 100 / bmp.height).toInt(), if (m.score >= c.threshold) "OK" else "zu niedrig"))
                }
            }
        }
    }

    // ---------- Picker (eingefrorener Screenshot als Auswahlflaeche) ----------

    private fun fullParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            svc.width, svc.height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = 0
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

    private fun pick(mode: PickMode, hint: String, initial: FloatArray? = null, done: (Bitmap, FloatArray) -> Unit) {
        container.visibility = View.INVISIBLE
        scope.launch {
            delay(300)
            val bmp = svc.screenshot()
            if (bmp == null) {
                container.visibility = View.VISIBLE
                RunLog.add("Screenshot fehlgeschlagen - ist die Erfassung aktiv?")
                return@launch
            }
            Store.saveLastFrame(bmp, force = true)
            val fl = FrameLayout(svc)
            fun close() { runCatching { wm.removeView(fl) }; container.visibility = View.VISIBLE }
            val pv = PickerView(svc, bmp, mode, initial) { r -> close(); if (r != null) done(bmp, r) }
            fl.addView(pv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            fl.addView(TextView(svc).apply {
                text = hint; setTextColor(Color.WHITE); textSize = 13f
                setPadding(dp(10), dp(6), dp(10), dp(6)); background = round(0xCC000000.toInt(), dp(8))
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(40) })
            val bar = LinearLayout(svc).apply {
                orientation = LinearLayout.HORIZONTAL
                if (mode == PickMode.REGION) addView(btn("✓ Uebernehmen") { if (pv.current() != null) pv.confirm() else RunLog.add("Erst einen Rahmen ziehen") })
                addView(btn("✕ Abbrechen") { close() })
            }
            fl.addView(bar, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(60) })
            wm.addView(fl, fullParams())
        }
    }

    // ---------- Recorder ----------

    private fun startRec() {
        if (Runner.running.value) return
        container.visibility = View.INVISIBLE
        val fl = FrameLayout(svc)
        fl.setBackgroundColor(0x22FF0000)
        val steps = ArrayList<Step>()
        val p = fullParams()
        var lastEnd = 0L
        val stopBtn = btn("■ Aufnahme beenden (0)") {}

        fun setTouchable(t: Boolean) {
            p.flags = if (t) p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() else p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { wm.updateViewLayout(fl, p) }
        }

        val touch = object : View(svc) {
            var dx = 0f; var dy = 0f; var dt = 0L
            override fun onTouchEvent(e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { dx = e.x; dy = e.y; dt = SystemClock.uptimeMillis() }
                    MotionEvent.ACTION_UP -> {
                        val now = SystemClock.uptimeMillis()
                        val dur = now - dt
                        val w = width.toFloat(); val h = height.toFloat()
                        val isSwipe = hypot(e.x - dx, e.y - dy) > dp(24)
                        if (lastEnd > 0 && steps.isNotEmpty()) {
                            val gap = (dt - lastEnd).coerceIn(100, 600000)
                            steps[steps.size - 1] = steps.last().copy(ms = gap)
                        }
                        val st = when {
                            isSwipe -> Step(type = StepType.SWIPE, x = dx / w, y = dy / h, x2 = e.x / w, y2 = e.y / h, holdMs = dur.coerceIn(100, 3000), ms = 300)
                            dur >= 450 -> Step(type = StepType.LONG_PRESS, x = dx / w, y = dy / h, holdMs = dur, ms = 300)
                            else -> Step(type = StepType.TAP, x = dx / w, y = dy / h, ms = 300)
                        }
                        steps.add(st)
                        lastEnd = now
                        stopBtn.text = "■ Aufnahme beenden (${steps.size})"
                        // Geste an die darunterliegende App weitergeben, damit das Spiel normal weiterlaeuft
                        val x1 = dx; val y1 = dy; val x2 = e.x; val y2 = e.y
                        setTouchable(false)
                        scope.launch {
                            if (isSwipe) svc.swipe(x1, y1, x2, y2, dur.coerceIn(100, 3000)) else svc.tap(x1, y1, dur.coerceIn(30, 3000))
                            setTouchable(true)
                        }
                    }
                }
                return true
            }
        }
        fl.addView(touch, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        stopBtn.setOnClickListener {
            runCatching { wm.removeView(fl) }
            container.visibility = View.VISIBLE
            if (steps.isNotEmpty()) append(*steps.toTypedArray())
            RunLog.add("Aufnahme: ${steps.size} Schritte")
        }
        fl.addView(stopBtn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(40) })
        wm.addView(fl, p)
        RunLog.add("Aufnahme laeuft - tippe/wische wie gewohnt")
    }
}

/**
 * Vollbild-Auswahlflaeche ueber einem eingefrorenen Screenshot.
 * POINT/SWIPE: eine Geste = fertig. REGION: Rahmen ziehen, dann verschieben (innen ziehen) und Ecken ziehen, mit "Uebernehmen" bestaetigen.
 */
class PickerView(
    ctx: Context,
    private val bmp: Bitmap,
    private val mode: PickMode,
    initial: FloatArray?,
    private val onDone: (FloatArray?) -> Unit,
) : View(ctx) {
    private var x0 = 0f; private var y0 = 0f; private var x1 = 0f; private var y1 = 0f
    private var dragging = false
    // REGION: aktueller Rahmen in Pixeln (null = noch keiner)
    private var rl = 0f; private var rt = 0f; private var rr = 0f; private var rb = 0f
    private var hasRect = false
    private var grip = 0 // 0 keiner, 1 neu, 2 verschieben, 3 TL, 4 TR, 5 BL, 6 BR
    private var lastX = 0f; private var lastY = 0f
    private var pendingInitial: FloatArray? = initial
    private val d = ctx.resources.displayMetrics.density
    private val dim = Paint().apply { color = 0x99000000.toInt() }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 4f
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF5252.toInt() }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4DF0B4.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13 * ctx.resources.displayMetrics.scaledDensity; typeface = Typeface.DEFAULT_BOLD }

    /** Rahmen als relative Werte (x, y, w, h) oder null, wenn noch keiner steht */
    fun current(): FloatArray? {
        if (!hasRect) return null
        val w = width.toFloat(); val h = height.toFloat()
        return floatArrayOf(rl / w, rt / h, (rr - rl) / w, (rb - rt) / h)
    }

    fun confirm() { current()?.let { onDone(it) } }

    override fun onDraw(c: Canvas) {
        c.drawBitmap(bmp, null, Rect(0, 0, width, height), null)
        val ini = pendingInitial
        if (ini != null && width > 0) {
            rl = ini[0] * width; rt = ini[1] * height; rr = (ini[0] + ini[2]) * width; rb = (ini[1] + ini[3]) * height
            hasRect = true; pendingInitial = null
        }
        when (mode) {
            PickMode.REGION -> {
                if (!hasRect) return
                c.drawRect(0f, 0f, width.toFloat(), rt, dim)
                c.drawRect(0f, rb, width.toFloat(), height.toFloat(), dim)
                c.drawRect(0f, rt, rl, rb, dim)
                c.drawRect(rr, rt, width.toFloat(), rb, dim)
                c.drawRect(rl, rt, rr, rb, stroke)
                val hs = 12 * d
                for ((px, py) in listOf(rl to rt, rr to rt, rl to rb, rr to rb)) c.drawRect(px - hs, py - hs, px + hs, py + hs, handle)
                c.drawText("${((rr - rl) / width * 100).toInt()} x ${((rb - rt) / height * 100).toInt()} %", rl + 8, maxOf(rt - 10, txt.textSize), txt)
            }
            PickMode.POINT -> {
                if (!dragging) return
                c.drawLine(x1, 0f, x1, height.toFloat(), stroke)
                c.drawLine(0f, y1, width.toFloat(), y1, stroke)
                c.drawCircle(x1, y1, 14f, fill)
            }
            PickMode.SWIPE -> {
                if (!dragging) return
                c.drawLine(x0, y0, x1, y1, stroke)
                c.drawCircle(x0, y0, 14f, fill)
                c.drawCircle(x1, y1, 14f, stroke)
            }
        }
    }

    private fun gripFor(x: Float, y: Float): Int {
        if (!hasRect) return 1
        val slop = 36 * d
        val cs = listOf(3 to (rl to rt), 4 to (rr to rt), 5 to (rl to rb), 6 to (rr to rb))
        val near = cs.minByOrNull { hypot(it.second.first - x, it.second.second - y) }!!
        if (hypot(near.second.first - x, near.second.second - y) <= slop) return near.first
        return if (x in rl..rr && y in rt..rb) 2 else 1
    }

    private fun regionTouch(e: MotionEvent) {
        val minS = 24 * d
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                grip = gripFor(e.x, e.y); lastX = e.x; lastY = e.y
                if (grip == 1) { x0 = e.x; y0 = e.y; rl = e.x; rr = e.x; rt = e.y; rb = e.y; hasRect = true }
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - lastX; val dy = e.y - lastY
                when (grip) {
                    1 -> { rl = min(x0, e.x).coerceIn(0f, width.toFloat()); rr = max(x0, e.x).coerceIn(0f, width.toFloat()); rt = min(y0, e.y).coerceIn(0f, height.toFloat()); rb = max(y0, e.y).coerceIn(0f, height.toFloat()) }
                    2 -> {
                        val w = rr - rl; val h = rb - rt
                        rl = (rl + dx).coerceIn(0f, width - w); rt = (rt + dy).coerceIn(0f, height - h); rr = rl + w; rb = rt + h
                    }
                    3 -> { rl = (rl + dx).coerceIn(0f, rr - minS); rt = (rt + dy).coerceIn(0f, rb - minS) }
                    4 -> { rr = (rr + dx).coerceIn(rl + minS, width.toFloat()); rt = (rt + dy).coerceIn(0f, rb - minS) }
                    5 -> { rl = (rl + dx).coerceIn(0f, rr - minS); rb = (rb + dy).coerceIn(rt + minS, height.toFloat()) }
                    6 -> { rr = (rr + dx).coerceIn(rl + minS, width.toFloat()); rb = (rb + dy).coerceIn(rt + minS, height.toFloat()) }
                }
                lastX = e.x; lastY = e.y
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (grip == 1 && (rr - rl < 12 * d || rb - rt < 12 * d)) hasRect = false
                grip = 0; invalidate()
            }
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (mode == PickMode.REGION) { regionTouch(e); return true }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; x1 = e.x; y1 = e.y; dragging = true; invalidate() }
            MotionEvent.ACTION_MOVE -> { x1 = e.x; y1 = e.y; invalidate() }
            MotionEvent.ACTION_UP -> {
                x1 = e.x; y1 = e.y; dragging = false; invalidate()
                val w = width.toFloat(); val h = height.toFloat()
                when (mode) {
                    PickMode.POINT -> onDone(floatArrayOf(x1 / w, y1 / h))
                    PickMode.SWIPE -> if (hypot(x1 - x0, y1 - y0) > 30) onDone(floatArrayOf(x0 / w, y0 / h, x1 / w, y1 / h))
                    else -> {}
                }
            }
        }
        return true
    }
}


private class DebugItem(val kind: Int, val a: Float, val b: Float, val c: Float, val d: Float, val label: String)

/** Zeichnet Suchbereiche (Rechtecke), Tap-Punkte (Fadenkreuz) und Wisch-Linien ueber den Bildschirm. */
private class DebugView(ctx: Context, private val items: List<DebugItem>, private val textPx: Float) : View(ctx) {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF00E5FF.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFEA00.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFEA00.toInt(); typeface = Typeface.DEFAULT_BOLD }

    override fun onDraw(cv: Canvas) {
        txt.textSize = textPx
        val w = width.toFloat(); val h = height.toFloat()
        for (it in items) {
            when (it.kind) {
                0 -> {
                    cv.drawRect(it.a * w, it.b * h, (it.a + it.c) * w, (it.b + it.d) * h, stroke)
                    cv.drawText(it.label, it.a * w + 8, it.b * h + textPx, txt)
                }
                1 -> {
                    val x = it.a * w; val y = it.b * h
                    cv.drawLine(x - 30, y, x + 30, y, stroke); cv.drawLine(x, y - 30, x, y + 30, stroke)
                    cv.drawCircle(x, y, 8f, fill)
                    cv.drawText(it.label, x + 14, y - 10, txt)
                }
                else -> {
                    cv.drawLine(it.a * w, it.b * h, it.c * w, it.d * h, stroke)
                    cv.drawCircle(it.a * w, it.b * h, 10f, fill)
                    cv.drawCircle(it.c * w, it.d * h, 10f, stroke)
                    cv.drawText(it.label, it.a * w + 14, it.b * h - 10, txt)
                }
            }
        }
    }
}
