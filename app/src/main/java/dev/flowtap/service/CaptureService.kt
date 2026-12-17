package dev.flowtap.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Optionaler schneller Screen-Capture ueber MediaProjection.
 * Muss einmal pro Neustart der Erfassung vom Nutzer per Systemdialog freigegeben werden.
 */
class CaptureService : Service() {
    companion object {
        val active = MutableStateFlow(false)
        private var projection: MediaProjection? = null
        private var vd: VirtualDisplay? = null
        private var reader: ImageReader? = null
        private var cached: Bitmap? = null
        private var dpi = 320

        fun start(ctx: Context, resultCode: Int, data: Intent) {
            val i = Intent(ctx, CaptureService::class.java).putExtra("code", resultCode).putExtra("data", data)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, CaptureService::class.java))
        }

        private fun toBitmap(img: Image): Bitmap {
            val p = img.planes[0]
            val rowPadding = p.rowStride - p.pixelStride * img.width
            val bmp = Bitmap.createBitmap(img.width + rowPadding / p.pixelStride, img.height, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(p.buffer)
            return if (rowPadding == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, img.width, img.height)
        }

        /** Rotation: Reader/Display an neue Bildschirmgroesse anpassen */
        private fun ensureSize(w: Int, h: Int) {
            val r = reader ?: return
            if (r.width == w && r.height == h) return
            val nr = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            vd?.resize(w, h, dpi)
            vd?.surface = nr.surface
            reader = nr
            r.close()
            cached = null
        }

        suspend fun grab(): Bitmap? {
            val svc = FlowAccessibilityService.instance
            if (svc != null) ensureSize(svc.width, svc.height)
            repeat(12) {
                val r = reader ?: return null
                val img = try { r.acquireLatestImage() } catch (e: Exception) { null }
                if (img != null) {
                    try { cached = toBitmap(img) } finally { img.close() }
                    return cached
                }
                // Kein neuer Frame = Bild hat sich nicht geaendert -> letzten Frame benutzen
                if (cached != null) return cached
                delay(50)
            }
            return cached
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("capture", "Bildschirm-Erfassung", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "capture")
            .setContentTitle("FlowTap")
            .setContentText("Bildschirm-Erfassung aktiv")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(1, n)

        val code = intent?.getIntExtra("code", 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("data", Intent::class.java)
        else @Suppress("DEPRECATION") intent?.getParcelableExtra("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { release() }
        }, Handler(Looper.getMainLooper()))
        projection = mp

        val dm = realMetrics()
        dpi = dm.densityDpi
        val r = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
        reader = r
        vd = mp.createVirtualDisplay("flowtap", dm.widthPixels, dm.heightPixels, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, null)
        active.value = true
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun realMetrics(): android.util.DisplayMetrics {
        val dm = android.util.DisplayMetrics()
        (getSystemService(WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(dm)
        return dm
    }

    private fun release() {
        active.value = false
        vd?.release(); vd = null
        reader?.close(); reader = null
        projection?.stop(); projection = null
        cached = null
        stopSelf()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }
}
