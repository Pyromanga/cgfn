package dev.flowtap.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.DisplayMetrics
import android.graphics.Rect
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import dev.flowtap.data.Store
import dev.flowtap.engine.Device
import dev.flowtap.engine.Engine
import dev.flowtap.engine.NodeHit
import dev.flowtap.engine.RunLog
import dev.flowtap.model.Script
import dev.flowtap.model.Step
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object Runner {
    private var job: Job? = null
    val running = MutableStateFlow(false)
    /** Id des gerade laufenden Schritts (App hebt ihn hervor) und Klartext-Status (Flyover zeigt ihn) */
    val currentStepId = MutableStateFlow("")
    val status = MutableStateFlow("")

    /**
     * @param steps  nur diese Schritte ausfuehren (Test eines Schritts / "ab hier"), sonst das ganze Script
     * @param delayMs Vorlauf mit Countdown, damit man vom Editor ins Spiel wechseln kann
     */
    fun start(s: Script, steps: List<Step>? = null, delayMs: Long = 0) {
        val d = FlowAccessibilityService.instance
        if (d == null) { RunLog.add("Bedienungshilfe nicht aktiv"); return }
        stop()
        val steps0 = steps ?: s.steps
        val problems = dev.flowtap.engine.Preflight.check(s, steps0)
        if (problems.isNotEmpty()) {
            RunLog.add("Nicht gestartet: Der Flow ist unvollstaendig.")
            problems.take(5).forEach { RunLog.add("• $it") }
            Speaker.say("Flow unvollstaendig")
            return
        }
        job = CoroutineScope(Dispatchers.Default).launch {
            running.value = true
            dev.flowtap.engine.RunRecorder.begin(s)
            val t0 = SystemClock.uptimeMillis()
            RunLog.add("Start: ${s.name}")
            Notifier.buzz()
            Speaker.say("Start")
            var lastN = 0L
            var lastLog = SystemClock.uptimeMillis()
            // Waechter: bleibt das Protokoll lange stumm, wird der haengende Schritt vermerkt (Diagnose)
            val wd = launch {
                while (true) {
                    delay(60_000)
                    val quiet = (SystemClock.uptimeMillis() - lastLog) / 1000
                    if (quiet >= 180) { val w = "WAECHTER: seit ${quiet}s keine Aktivitaet, Schritt ${currentStepId.value}: ${status.value}"; dev.flowtap.engine.RunRecorder.line(w); RunLog.add(w); lastLog = SystemClock.uptimeMillis() - 120_000 }
                }
            }
            try {
                if (delayMs > 0) {
                    var left = delayMs / 1000
                    while (left > 0) {
                        status.value = "Start in $left s - wechsle ins Spiel"
                        delay(1000)
                        left--
                    }
                }
                Engine(d, { m -> lastLog = SystemClock.uptimeMillis(); dev.flowtap.engine.RunRecorder.line(m); RunLog.add(m) }) { id, text ->
                    currentStepId.value = id
                    status.value = text
                    val t = SystemClock.uptimeMillis()
                    if (t - lastN > 2000) { lastN = t; Notifier.running(s.name, text) }
                }.run(s, steps ?: s.steps)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                RunLog.add("Fehler: ${e.message}")
            } finally {
                wd.cancel()
                val last = RunLog.lines.value.lastOrNull().orEmpty()
                running.value = false
                dev.flowtap.engine.Live.clear()
                dev.flowtap.engine.RunRecorder.end(last)
                currentStepId.value = ""
                status.value = ""
                RunLog.add("Beendet")
                Store.addRun(s.id, SystemClock.uptimeMillis() - t0)
                Notifier.buzz()
                Notifier.finished("FlowTap: ${s.name} beendet", last)
                Speaker.say("Beendet")
            }
        }
    }

    fun stop() { job?.cancel() }
}

class FlowAccessibilityService : AccessibilityService(), Device {
    companion object {
        @Volatile var instance: FlowAccessibilityService? = null
    }

    var currentPkg = ""
        private set
    var overlay: Overlay? = null
        private set
    private var lastShot = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Store.init(this)
        overlay = Overlay(this).also { it.show() }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val p = e.packageName?.toString() ?: return
        if (p == packageName || p == "com.android.systemui" || p.contains("inputmethod") || p.contains("keyboard")) return
        if (p != currentPkg) {
            currentPkg = p
            overlay?.onForegroundChanged(p)
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        Runner.stop()
        overlay?.destroy()
        overlay = null
        instance = null
        return super.onUnbind(intent)
    }

    // ---------- Device ----------

    @Suppress("DEPRECATION")
    private fun real(): DisplayMetrics {
        val dm = DisplayMetrics()
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        return dm
    }

    override val width: Int get() = real().widthPixels
    override val height: Int get() = real().heightPixels

    override suspend fun screenshot(): Bitmap? =
        // Schnelle Erfassung nur, wenn sie wirklich laeuft. Sonst automatisch Bedienungshilfe-Screenshot: keine Freigabe noetig.
        if (Build.VERSION.SDK_INT < 30 || (Store.useProjection.value && CaptureService.active.value)) CaptureService.grab() else accShot()

    @RequiresApi(30)
    private suspend fun accShot(): Bitmap? {
        // Android erlaubt nur ca. 1 Screenshot pro 333 ms
        val wait = 340 - (SystemClock.uptimeMillis() - lastShot)
        if (wait > 0) delay(wait)
        val bmp = kotlinx.coroutines.withTimeoutOrNull(6000L) { suspendCancellableCoroutine<Bitmap?> { c ->
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(r: ScreenshotResult) {
                    val hb = r.hardwareBuffer
                    val b = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                    hb.close()
                    if (c.isActive) c.resume(b)
                }

                override fun onFailure(errorCode: Int) {
                    if (c.isActive) c.resume(null)
                }
            })
        } }
        lastShot = SystemClock.uptimeMillis()
        return bmp
    }

    /** Mit Zeitlimit: kommt die Rueckmeldung des Systems nie (Lauf hing so einmal 5 Stunden), geht es nach 12 s weiter */
    private suspend fun dispatch(g: GestureDescription): Boolean = kotlinx.coroutines.withTimeoutOrNull(12000L) {
        suspendCancellableCoroutine<Boolean> { c ->
            val ok = dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) { if (c.isActive) c.resume(true) }
                override fun onCancelled(gestureDescription: GestureDescription?) { if (c.isActive) c.resume(false) }
            }, null)
            if (!ok && c.isActive) c.resume(false)
        }
    } ?: run { dev.flowtap.engine.RunRecorder.line("Geste ohne Rueckmeldung (12 s) - weiter"); false }

    private suspend fun gesture(path: Path, dur: Long): Boolean =
        dispatch(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, dur.coerceAtLeast(1))).build())

    override suspend fun pinch(cx: Float, cy: Float, r1: Float, r2: Float, durMs: Long) {
        val a = Path().apply { moveTo(cx - r1, cy); lineTo(cx - r2, cy) }
        val b = Path().apply { moveTo(cx + r1, cy); lineTo(cx + r2, cy) }
        val d = durMs.coerceAtLeast(50)
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(a, 0, d))
                .addStroke(GestureDescription.StrokeDescription(b, 0, d))
                .build()
        )
    }

    override suspend fun combo(hx: Float, hy: Float, totalMs: Long, tx: Float, ty: Float, taps: Int) {
        val b = GestureDescription.Builder()
        val total = totalMs.coerceIn(200, 8000)
        if (hx >= 0f) b.addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(hx, hy) }, 0, total))
        val n = taps.coerceIn(1, if (hx >= 0f) 18 else 19)
        val gap = (total - 150) / n
        for (i in 0 until n) {
            b.addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(tx, ty) }, 80 + i * gap, 60))
        }
        dispatch(b.build())
    }

    override fun findNode(text: String, viewId: String): NodeHit? {
        val root = rootInActiveWindow ?: return null
        var list: List<AccessibilityNodeInfo> = emptyList()
        if (viewId.isNotBlank()) list = root.findAccessibilityNodeInfosByViewId(viewId)
        if (list.isEmpty() && text.isNotBlank()) list = root.findAccessibilityNodeInfosByText(text)
        val n = list.firstOrNull { it.isVisibleToUser } ?: list.firstOrNull() ?: return null
        val r = Rect()
        n.getBoundsInScreen(r)
        return NodeHit(r.exactCenterX(), r.exactCenterY(), (n.text ?: n.contentDescription)?.toString().orEmpty(), n.viewIdResourceName.orEmpty())
    }

    /** Alle sichtbaren Elemente des aktuellen Fensters als flache Liste (relative Koordinaten) */
    fun dumpTree(): List<dev.flowtap.model.TreeNode> {
        val root = rootInActiveWindow ?: return emptyList()
        val w = width.toFloat(); val h = height.toFloat()
        val out = ArrayList<dev.flowtap.model.TreeNode>()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || out.size > 400) return
            if (n.isVisibleToUser) {
                val r = Rect()
                n.getBoundsInScreen(r)
                val t = n.text?.toString().orEmpty()
                val d = n.contentDescription?.toString().orEmpty()
                val id = n.viewIdResourceName.orEmpty()
                if ((t.isNotBlank() || d.isNotBlank() || id.isNotBlank() || n.isClickable) && r.width() > 8 && r.height() > 8) {
                    out += dev.flowtap.model.TreeNode(
                        text = t, desc = d, viewId = id, cls = n.className?.toString()?.substringAfterLast('.').orEmpty(),
                        clickable = n.isClickable,
                        x = (r.left / w).coerceIn(0f, 1f), y = (r.top / h).coerceIn(0f, 1f),
                        w = (r.width() / w).coerceIn(0f, 1f), h = (r.height() / h).coerceIn(0f, 1f)
                    )
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return out
    }

    override fun nodeAt(x: Float, y: Float): NodeHit? {
        val root = rootInActiveWindow ?: return null
        var best: NodeHit? = null
        var bestArea = Long.MAX_VALUE
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40) return
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.contains(x.toInt(), y.toInt())) {
                val t = (n.text ?: n.contentDescription)?.toString().orEmpty()
                val id = n.viewIdResourceName.orEmpty()
                if (t.isNotBlank() || id.isNotBlank()) {
                    val area = r.width().toLong() * r.height()
                    if (area <= bestArea) { bestArea = area; best = NodeHit(r.exactCenterX(), r.exactCenterY(), t, id) }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return best
    }

    override fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val n = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    // ---------- Lautstaerke-Tasten: beide zusammen = Start/Stop ----------

    private var volUp = false
    private var volDown = false
    private var comboFired = false

    override fun onKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        when (e.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> volUp = down
            KeyEvent.KEYCODE_VOLUME_DOWN -> volDown = down
            else -> return false
        }
        if (!volUp || !volDown) { comboFired = false; return false }
        if (down && !comboFired) {
            comboFired = true
            if (Runner.running.value) Runner.stop()
            else if (Store.volumeStart.value) Store.get(Store.currentScriptId.value)?.let { Runner.start(it, delayMs = 2000) }
            return true
        }
        return false
    }

    override suspend fun tap(x: Float, y: Float, durMs: Long) {
        val p = Path().apply { moveTo(x, y) }
        gesture(p, durMs)
    }

    override suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durMs: Long) {
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        gesture(p, durMs)
    }

    override fun back() { performGlobalAction(GLOBAL_ACTION_BACK) }
    override fun home() { performGlobalAction(GLOBAL_ACTION_HOME) }

    override fun launch(pkg: String): Boolean {
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
        return true
    }

    override fun foregroundPackage(): String = currentPkg
}
