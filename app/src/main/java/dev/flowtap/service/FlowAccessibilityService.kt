package dev.flowtap.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import dev.flowtap.data.Store
import dev.flowtap.engine.Device
import dev.flowtap.engine.Engine
import dev.flowtap.engine.RunLog
import dev.flowtap.model.Script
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

    fun start(s: Script) {
        val d = FlowAccessibilityService.instance
        if (d == null) { RunLog.add("Bedienungshilfe nicht aktiv"); return }
        stop()
        job = CoroutineScope(Dispatchers.Default).launch {
            running.value = true
            RunLog.add("Start: ${s.name}")
            try {
                Engine(d, RunLog::add) { id, text -> currentStepId.value = id; status.value = text }.run(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                RunLog.add("Fehler: ${e.message}")
            } finally {
                running.value = false
                currentStepId.value = ""
                status.value = ""
                RunLog.add("Beendet")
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
        if (Store.useProjection.value || Build.VERSION.SDK_INT < 30) CaptureService.grab() else accShot()

    @RequiresApi(30)
    private suspend fun accShot(): Bitmap? {
        // Android erlaubt nur ca. 1 Screenshot pro 333 ms
        val wait = 340 - (SystemClock.uptimeMillis() - lastShot)
        if (wait > 0) delay(wait)
        val bmp = suspendCancellableCoroutine<Bitmap?> { c ->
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
        }
        lastShot = SystemClock.uptimeMillis()
        return bmp
    }

    private suspend fun gesture(path: Path, dur: Long): Boolean = suspendCancellableCoroutine { c ->
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur.coerceAtLeast(1)))
            .build()
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) { if (c.isActive) c.resume(true) }
            override fun onCancelled(gestureDescription: GestureDescription?) { if (c.isActive) c.resume(false) }
        }, null)
        if (!ok && c.isActive) c.resume(false)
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
