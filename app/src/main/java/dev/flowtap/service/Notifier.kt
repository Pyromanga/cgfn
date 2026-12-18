package dev.flowtap.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.speech.tts.TextToSpeech
import dev.flowtap.data.Store
import java.util.Locale

/** Benachrichtigungen (laufend mit Stop-Knopf, am Ende Ergebnis), Vibration und Sprachausgabe. */
object Notifier {
    private const val RUN_ID = 1001
    private const val DONE_ID = 1002

    private fun ctx(): Context? = FlowAccessibilityService.instance

    private fun nm(c: Context): NotificationManager {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("run", "Lauf-Status", NotificationManager.IMPORTANCE_LOW))
        m.createNotificationChannel(NotificationChannel("done", "Lauf beendet", NotificationManager.IMPORTANCE_DEFAULT))
        return m
    }

    fun running(name: String, text: String) {
        val c = ctx() ?: return
        val stop = PendingIntent.getBroadcast(
            c, 0, Intent(c, StopReceiver::class.java).setAction("dev.flowtap.STOP"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val n = Notification.Builder(c, "run")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("FlowTap laeuft: $name")
            .setContentText(text.lines().lastOrNull().orEmpty())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stop)
            .build()
        nm(c).notify(RUN_ID, n)
    }

    fun finished(title: String, text: String) {
        val c = ctx() ?: return
        val m = nm(c)
        m.cancel(RUN_ID)
        val n = Notification.Builder(c, "done")
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        m.notify(DONE_ID, n)
    }

    fun buzz() {
        val c = ctx() ?: return
        runCatching {
            c.getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}

object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var queued: String? = null

    fun say(text: String) {
        if (!Store.speak.value) return
        val c = FlowAccessibilityService.instance ?: return
        if (tts == null) {
            tts = TextToSpeech(c.applicationContext) { st ->
                ready = st == TextToSpeech.SUCCESS
                if (ready) {
                    tts?.language = Locale.GERMAN
                    queued?.let { tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "ft") }
                    queued = null
                }
            }
        }
        if (ready) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ft") else queued = text
    }
}

class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Runner.stop()
    }
}

/** Kachel in den Schnelleinstellungen: Start/Stop des aktiven Scripts (auch ohne Flyover erreichbar). */
class RunTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        if (Runner.running.value) Runner.stop()
        else Store.get(Store.currentScriptId.value)?.let { Runner.start(it, delayMs = 3000) }
        refresh()
    }

    private fun refresh() {
        qsTile?.apply {
            state = if (Runner.running.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (Runner.running.value) "FlowTap stoppen" else "FlowTap starten"
            updateTile()
        }
    }
}
