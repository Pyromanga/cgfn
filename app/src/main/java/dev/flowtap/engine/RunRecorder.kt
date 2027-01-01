package dev.flowtap.engine

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import dev.flowtap.data.Store
import dev.flowtap.model.*
import kotlinx.serialization.encodeToString
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Schreibt zu jedem Lauf ein Protokoll mit Zeitachse und Fehler-Screenshots, damit man es teilen und auswerten kann. */
object RunRecorder {
    class Info(val id: String, val title: String, val at: Long, val result: String)

    private lateinit var dir: File
    private val lines = ArrayList<String>()
    private var script: Script? = null
    private var t0 = 0L
    private var curId = ""
    private var fails = 0
    private val compact = kotlinx.serialization.json.Json { encodeDefaults = false; ignoreUnknownKeys = true }

    fun init(ctx: Context) { dir = File(ctx.filesDir, "runs").also { it.mkdirs() } }

    @Synchronized fun begin(s: Script) {
        lines.clear(); fails = 0; shots = 0; views = 0; lastView = 0L
        script = s; t0 = System.currentTimeMillis()
        curId = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(t0))
        File(dir, curId).mkdirs()
    }

    @Synchronized fun line(text: String) {
        if (curId.isEmpty()) return
        val dt = (System.currentTimeMillis() - t0) / 1000.0
        lines += "+%6.1fs  %s".format(Locale.US, dt, text.replace("\n", " | "))
        if (lines.size > 1500) lines.removeAt(0)
    }

    private var shots = 0
    private var views = 0
    private var lastView = 0L

    /**
     * Ansicht ohne Treffer (z.B. beim Umschauen nach dem Kanalwechsel): zeigt, was der Bot gesehen hat. Hoechstens alle 0,7 s,
     * es bleiben die letzten 8 Bilder (ansicht_0..7.jpg, die Reihenfolge steht im Protokoll).
     */
    @Synchronized fun view(frame: Bitmap?, note: String = "") {
        val t = System.currentTimeMillis()
        if (curId.isEmpty() || frame == null || t - lastView < 700) return
        lastView = t
        val k = views % 8
        views++
        line("ANSICHT $views ohne Metin$note  [Bild ansicht_$k.jpg]")
        runCatching {
            val sc = 900f / frame.width
            val small = Bitmap.createScaledBitmap(frame, 900, (frame.height * sc).toInt(), true)
            File(File(dir, curId), "ansicht_$k.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
    }
    /** Kleines Trefferbild (480 px, JPEG 55 %, ca. 25 KB) mit Markierung merken, max. 14 pro Lauf */
    @Synchronized fun shot(text: String, frame: Bitmap?, x: Float, y: Float) {
        if (curId.isEmpty() || frame == null || shots >= 14) return
        shots++
        line("TREFFER $shots: $text  [Bild treffer_$shots.jpg]")
        runCatching {
            val sc = 480f / frame.width
            val small = Bitmap.createScaledBitmap(frame, 480, (frame.height * sc).toInt(), true).copy(Bitmap.Config.ARGB_8888, true)
            val cv = android.graphics.Canvas(small)
            val p = android.graphics.Paint().apply { color = android.graphics.Color.MAGENTA; style = android.graphics.Paint.Style.STROKE; strokeWidth = 3f }
            cv.drawCircle(x * sc, y * sc, 14f, p)
            File(File(dir, curId), "treffer_$shots.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 55, it) }
        }
        // Minikarte in voller Aufloesung (zum Pruefen der Metin-Punkte), nur bei den ersten drei Treffern
        if (shots <= 3) runCatching {
            val x0 = (0.86f * frame.width).toInt(); val y0 = (0.015f * frame.height).toInt()
            val mm = Bitmap.createBitmap(frame, x0, y0, (0.13f * frame.width).toInt().coerceAtMost(frame.width - x0), (0.265f * frame.height).toInt().coerceAtMost(frame.height - y0))
            File(File(dir, curId), "karte_$shots.png").outputStream().use { mm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Fehlerstelle merken: Zeile plus verkleinerter Screenshot */
    @Synchronized fun fail(text: String, frame: Bitmap?) {
        if (curId.isEmpty() || fails >= 6) return
        fails++
        line("FEHLER $fails: $text" + if (frame != null) "  [Bild fail_$fails.jpg]" else "")
        if (frame != null) runCatching {
            val sc = 720f / frame.width
            val small = if (sc < 1f) Bitmap.createScaledBitmap(frame, 720, (frame.height * sc).toInt(), true) else frame
            File(File(dir, curId), "fail_$fails.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }
        }
    }

    @Synchronized fun end(result: String) {
        val s = script ?: return
        if (curId.isEmpty()) return
        val d = File(dir, curId)
        val dur = (System.currentTimeMillis() - t0) / 1000
        val txt = buildString {
            appendLine("FlowTap Lauf-Protokoll")
            appendLine("Flow: ${s.name}  (App: ${s.targetPackage.ifBlank { "-" }})")
            appendLine("Zeit: ${SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMANY).format(Date(t0))}, Dauer: ${dur}s")
            appendLine("Ergebnis: $result")
            appendLine("Fehlerstellen: $fails" + if (fails > 0) " (Bilder fail_1.jpg ...)" else "")
            appendLine("Geraet: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}, Erfassung: ${if (Store.useProjection.value) "MediaProjection" else "Screenshot"}")
            appendLine()
            appendLine("--- Zeitachse ---")
            lines.forEach { appendLine(it) }
            appendLine()
            appendLine("--- Flow (JSON, Standardwerte weggelassen) ---")
            appendLine(compact.encodeToString(s.copy(updated = 0)))
        }
        File(d, "run.txt").writeText(txt)
        File(d, "result.txt").writeText(result.take(200))
        curId = ""
        // nur die letzten 10 Laeufe behalten
        dir.listFiles { f -> f.isDirectory }.orEmpty().sortedByDescending { it.name }.drop(10).forEach { it.deleteRecursively() }
    }

    fun list(): List<Info> = dir.listFiles { f -> f.isDirectory && File(f, "run.txt").exists() }.orEmpty()
        .sortedByDescending { it.name }.map { f ->
            val text = File(f, "run.txt").readText()
            val name = text.lineSequence().firstOrNull { it.startsWith("Flow: ") }?.removePrefix("Flow: ")?.substringBefore("  (").orEmpty()
            val at = runCatching { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(f.name)!!.time }.getOrDefault(0L)
            Info(f.name, name, at, runCatching { File(f, "result.txt").readText() }.getOrDefault(""))
        }

    fun text(id: String): String = runCatching { File(File(dir, id), "run.txt").readText() }.getOrDefault("")

    /** Neuester Lauf als ZIP (Protokoll + Fehlerbilder) in einem Rutsch teilen */
    fun shareLatestZip(ctx: Context): Boolean {
        val id = list().firstOrNull()?.id ?: return false
        val d = File(dir, id)
        val share = File(ctx.cacheDir, "share").also { it.mkdirs() }
        val out = File(share, "flowtap_lauf_$id.zip")
        java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { z ->
            d.listFiles().orEmpty().filter { it.isFile }.forEach { f ->
                z.putNextEntry(java.util.zip.ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", out)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"; putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "FlowTap-Lauf. Bitte run.txt lesen: Zeitachse, Fehlerstellen, Flow.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Lauf teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun share(ctx: Context, id: String, withImages: Boolean) {
        val d = File(dir, id)
        val body = "Hier ist das Protokoll eines FlowTap-Laufs. Bitte schau, wo und warum er fehlgeschlagen ist, und sag mir, was ich im Flow aendern soll.\n\n" + text(id)
        val imgs = if (withImages) d.listFiles { f -> f.name.startsWith("fail_") }.orEmpty().sortedBy { it.name } else emptyList()
        val i: Intent
        if (imgs.isEmpty()) {
            i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, body) }
        } else {
            val share = File(ctx.cacheDir, "share").also { it.deleteRecursively(); it.mkdirs() }
            val auth = ctx.packageName + ".files"
            val uris = ArrayList(imgs.map { f -> FileProvider.getUriForFile(ctx, auth, File(share, f.name).also { f.copyTo(it, true) }) })
            i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("", uris[0]).also { cd -> uris.drop(1).forEach { u -> cd.addItem(ClipData.Item(u)) } }
            }
        }
        ctx.startActivity(Intent.createChooser(i, "Lauf teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
