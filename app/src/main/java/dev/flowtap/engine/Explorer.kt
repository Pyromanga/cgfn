package dev.flowtap.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import dev.flowtap.data.Store
import dev.flowtap.model.TreeNode
import kotlinx.serialization.decodeFromString
import dev.flowtap.service.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Erkunden: FlowTap tippt sich selbst durch Menues, merkt sich jeden Bildschirm und jeden Uebergang,
 * zeigt vorher live, was es antippt, und fragt den Menschen nur, wenn es nicht weiterkommt.
 * Ergebnis: Ordner/ZIP mit Screenshots, Graph und Report, auf dem eine KI aufbauen kann.
 */
object Explorer {
    interface Ui {
        fun status(t: String)
        /** Leiste und Vorschau fuer Screenshots und Tipps unsichtbar und durchlaessig machen */
        fun setHidden(h: Boolean)
        /** Leiste in die Bildschirmhaelfte legen, die nicht das Ziel (y relativ) verdeckt */
        fun place(targetY: Float)
        /** Index der gewaehlten Antwort, -1 = Stopp */
        suspend fun ask(q: String, opts: List<String>): Int
        suspend fun pickPoint(hint: String): Pair<Float, Float>?
        fun close()
    }

    @Serializable class Cand(
        val key: String, val label: String, val x: Float, val y: Float, val w: Float, val h: Float, val src: String,
        var state: String = "offen", var to: String = ""
    )
    @Serializable class Scr(
        val id: String, val texts: List<String>, val cands: MutableList<Cand> = ArrayList(),
        val parent: String = "", var exit: String = "", var title: String = ""
    )
    @Serializable class Edge(val from: String, val label: String, val x: Float, val y: Float, val to: String)
    @Serializable class Graph(
        val app: String, val device: String, val actions: Int, val seconds: Int,
        val screens: List<Scr>, val edges: List<Edge>, val questions: List<String>
    )
    class Info(val id: String, val at: Long, val summary: String)

    /** Vorschlag zum Bestaetigen: ein Element, das beim Tippen etwas bewirkt hat, samt Bild */
    @Serializable class Sug(val id: String, val name: String, val x: Float, val y: Float, val w: Float, val h: Float, val from: String, val to: String, val src: String, val kind: String = "button")

    fun suggestions(ctx: Context, run: String): List<Sug> = runCatching {
        Store.json.decodeFromString<List<Sug>>(File(File(root(ctx), run), "suggestions.json").readText())
    }.getOrDefault(emptyList())

    fun suggestionImage(ctx: Context, run: String, id: String): Bitmap? =
        BitmapFactory.decodeFile(File(File(root(ctx), run), "elements/$id.png").path)

    private fun decFile(ctx: Context, run: String) = File(File(root(ctx), run), "decisions.txt")
    fun decisions(ctx: Context, run: String): Map<String, String> = runCatching {
        decFile(ctx, run).readLines().mapNotNull { l -> l.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
    }.getOrDefault(emptyMap())
    fun decide(ctx: Context, run: String, id: String, v: String) { decFile(ctx, run).appendText("$id=$v\n") }

    /** Bestaetigt: Bild speichern, Baustein "Oeffne <Name>" anlegen. Gibt die Baustein-Id zurueck */
    fun accept(ctx: Context, run: String, s: Sug, name: String, display: Boolean = false): String? {
        val bmp = suggestionImage(ctx, run, s.id) ?: return null
        val tid = Store.saveTemplate(bmp)
        val region = dev.flowtap.model.Region(s.x - s.w * 0.5f, s.y - s.h * 0.5f, s.w * 2f, s.h * 2f).let {
            val x = it.x.coerceIn(0f, 0.95f); val y = it.y.coerceIn(0f, 0.95f)
            dev.flowtap.model.Region(x, y, it.w.coerceAtMost(1f - x), it.h.coerceAtMost(1f - y))
        }
        val cond = dev.flowtap.model.Cond(type = dev.flowtap.model.CondType.IMAGE, template = tid, threshold = 0.8f, region = region)
        val step = if (display) dev.flowtap.model.Step(type = dev.flowtap.model.StepType.WAIT_COND, cond = cond, timeoutMs = 5000, ms = 200, note = name)
        else dev.flowtap.model.Step(type = dev.flowtap.model.StepType.TAP_IMAGE, cond = cond, timeoutMs = 3000, ms = 900, note = name)
        val sc = dev.flowtap.model.Script(
            name = (if (display) "Warte auf " else if (s.kind == "hud") "Tippe " else "Oeffne ") + name, module = true, steps = listOf(step),
            description = if (display) "Automatisch erkannte Anzeige \"$name\": wartet, bis sie sichtbar ist. Noch nicht bestaetigt."
            else "Automatisch erkannter Knopf \"$name\"${if (s.to.isNotBlank()) " (fuehrt zu ${s.to})" else ""}. Noch nicht bestaetigt."
        )
        Store.save(sc)
        return sc.id
    }

    val running = MutableStateFlow(false)
    @Volatile var skip = false
    @Volatile var never = false
    @Volatile var teach = false
    @Volatile var pause = false
    @Volatile var stop = false
    @Volatile var countdownMs = 2200L
    /** Knoepfe ohne Text per Kantenerkennung mitprobieren (unsicher, deshalb aus) */
    @Volatile var symbolsOn = true

    private var job: Job? = null
    @Volatile var retreat = false
    /** Wie tief es hinter Menues gehen darf: 1 = nur Startbildschirm, 2 = ein Menue tief (Standard) */
    @Volatile var maxDepth = 2

    /** Vom Nutzer mit "Nie" gesperrte Beschriftungen - gelten ueberall und bleiben gespeichert */
    val tabu: MutableSet<String> = HashSet()
    private fun tabuFile(ctx: Context) = File(root(ctx), "tabu.txt")
    fun loadTabu(ctx: Context) { tabu.clear(); runCatching { tabuFile(ctx).readLines().filter { it.isNotBlank() }.forEach { tabu += it } } }
    fun addTabu(ctx: Context, label: String) { val n = norm(label); if (n.isNotBlank() && tabu.add(n)) runCatching { tabuFile(ctx).appendText(n + "\n") } }
    private var uiRef: Ui? = null

    fun start(ctx: Context, dev: Device, ui: Ui, tree: () -> List<TreeNode>, pkg: String, hud: Boolean = false) {
        if (running.value) return
        skip = false; never = false; teach = false; pause = false; stop = false; retreat = false
        loadTabu(ctx)
        running.value = true
        uiRef = ui
        Live.force = true
        job = CoroutineScope(Dispatchers.Default).launch {
            var s: Session? = null
            try { s = Session(ctx, dev, ui, tree, pkg); if (hud) s.runHud() else s.run() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { RunLog.add("Erkunden-Fehler: ${e.message}") }
            finally {
                runCatching { s?.finish() }
                Live.clear(); Live.force = false
                ui.close()
                running.value = false
            }
        }
    }

    fun halt() {
        stop = true
        job?.cancel()
        // Notausgang: falls die Coroutine haengt, nach 2 s Oberflaeche trotzdem wegraeumen
        CoroutineScope(Dispatchers.Default).launch {
            delay(2000)
            if (running.value && job?.isActive != true) { Live.clear(); Live.force = false; uiRef?.close(); running.value = false }
        }
    }

    // ---------- Ablage / Teilen ----------

    private fun root(ctx: Context) = File(ctx.filesDir, "explore").also { it.mkdirs() }

    fun list(ctx: Context): List<Info> = root(ctx).listFiles { f -> f.isDirectory && File(f, "report.md").exists() }.orEmpty()
        .sortedByDescending { it.name }.map { f ->
            val at = runCatching { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).parse(f.name)!!.time }.getOrDefault(0L)
            Info(f.name, at, runCatching { File(f, "summary.txt").readText() }.getOrDefault(""))
        }

    fun report(ctx: Context, id: String): String = runCatching { File(File(root(ctx), id), "report.md").readText() }.getOrDefault("")

    fun zip(ctx: Context, id: String): File {
        val share = File(ctx.cacheDir, "share").also { it.mkdirs() }
        val out = File(share, "flowtap_erkundung_$id.zip")
        val src = File(root(ctx), id)
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            src.walkTopDown().filter { it.isFile }.forEach { f ->
                z.putNextEntry(ZipEntry(f.relativeTo(src).path.replace('\\', '/')))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
        return out
    }

    fun share(ctx: Context, id: String) {
        val f = zip(ctx, id)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "FlowTap-Erkundung. Bitte lies zuerst report.md und schau dir die Screens an.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Erkundung teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- Woerter ----------

    private val DANGER = listOf(
        "kauf", "buy", "purchase", "bezahl", "shop", "store", "premium", "vip", "abo", "spende", "donat",
        "loesch", "lösch", "delete", "entfern", "abmeld", "logout", "ausloggen", "beenden", "verlassen", "exit", "quit",
        "zurücksetzen", "zuruecksetzen", "reset", "konto", "account", "werbung", "video ansehen", "watch",
        "datenschutz", "passwort", "password", "privacy", "wiki", "freund", "einladen", "support", "kundendienst", "charakter ändern", "charakter aendern", "retten", "sprache", "language", "bedingungen", "verkauf", "sell", "zerst", "destroy", "zerleg", "verbessern", "upgrade", "aufwert", "€", "\$"
    )
    private val CLOSE = setOf("x", "✕", "×", "✖", "schließen", "schliessen", "close", "zurück", "zurueck", "back", "abbrechen", "cancel", "nein", "no", "nicht jetzt", "später", "spaeter")
    private val CONFIRM = setOf("ja", "nein", "yes", "no", "abbrechen", "cancel", "bestätigen", "bestaetigen", "ok")

    private fun norm(s: String) = s.lowercase().trim().trim('.', '!', '?', ':', ' ')
    private fun isDangerLabel(l: String) = DANGER.any { norm(l).contains(it) }
    private fun isClose(l: String) = norm(l) in CLOSE

    private class Session(val ctx: Context, val dev: Device, val ui: Ui, val tree: () -> List<TreeNode>, val pkg0: String) {
        val id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val dir = File(root(ctx), id).also { File(it, "screens").mkdirs() }
        val t0 = System.currentTimeMillis()
        val screens = ArrayList<Scr>()
        val sigs = HashMap<String, IntArray>()
        val edges = ArrayList<Edge>()
        val timeline = ArrayList<String>()
        val questions = ArrayList<String>()
        val sugs = ArrayList<Sug>()
        var lastTitle = ""
        val path = ArrayList<Scr>()
        var actions = 0
        val MAX_ACTIONS = 150
        val MAX_MS = 25 * 60 * 1000L

        fun log(s: String) {
            timeline += "+%6.1fs  %s".format(Locale.US, (System.currentTimeMillis() - t0) / 1000.0, s)
            RunLog.add("Erkunden: $s")
        }

        // ----- Sehen -----

        suspend fun shot(): Bitmap? {
            repeat(3) {
                Live.capturing = true
                ui.setHidden(true)
                delay(110)
                val b = try { dev.screenshot() } finally { Live.capturing = false; ui.setHidden(false) }
                if (b != null) return b
                delay(400)
            }
            return null
        }

        fun sig(b: Bitmap): IntArray {
            val sm = Bitmap.createScaledBitmap(b, 24, 24, true)
            val px = IntArray(576); sm.getPixels(px, 0, 24, 0, 0, 24, 24)
            return IntArray(576) { val c = px[it]; (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10 }
        }

        fun diff(a: IntArray, b: IntArray): Float { var s = 0L; for (i in a.indices) s += kotlin.math.abs(a[i] - b[i]); return s / (a.size * 255f) }

        fun jacc(a: List<String>, b: List<String>): Float {
            val x = a.map { norm(it) }.toSet(); val y = b.map { norm(it) }.toSet()
            if (x.isEmpty() || y.isEmpty()) return 0f
            return x.intersect(y).size.toFloat() / x.union(y).size
        }

        /** Warten, bis das Bild ruhig ist (Animation, Laden) */
        suspend fun settle(first: Long = 900): Bitmap? {
            delay(first)
            var b = shot() ?: return null
            repeat(4) {
                delay(400)
                val n = shot() ?: return b
                val same = diff(sig(b), sig(n)) < 0.02f
                b = n
                if (same) return n
            }
            return b
        }

        fun isDanger(s: Scr): Boolean {
            val t = s.texts.joinToString(" ")
            return s.texts.any { norm(it) in CONFIRM } && isDangerLabel(t)
        }

        suspend fun analyze(b: Bitmap): Pair<List<String>, List<Cand>> {
            val texts = ArrayList<String>(); val out = ArrayList<Cand>()
            var titleY = 9f; lastTitle = ""
            val res = runCatching { Ocr.recognize(b) }.getOrNull()
            val W = b.width.toFloat(); val H = b.height.toFloat()
            res?.textBlocks?.flatMap { it.lines }?.forEach { ln ->
                val bb = ln.boundingBox ?: return@forEach
                val t = ln.text.trim()
                if (t.isEmpty()) return@forEach
                if (texts.size < 60) texts += t.take(60)
                if (bb.exactCenterY() / H < 0.3f && t.count { it.isLetter() } >= 4 && !t.contains("Lv") && bb.exactCenterY() / H < titleY) { titleY = bb.exactCenterY() / H; lastTitle = t.take(30) }
                if (t.length > 32 || (t.none { it.isLetter() } && !isClose(t))) return@forEach
                val cx = (bb.exactCenterX() / W).coerceIn(0f, 1f); val cy = (bb.exactCenterY() / H).coerceIn(0f, 1f)
                out += mk(t, cx, cy, bb.width() / W, bb.height() / H, "text")
            }
            runCatching { tree() }.getOrDefault(emptyList()).filter { it.clickable && it.w * it.h < 0.5f && it.w > 0f }.forEach { n ->
                val cx = n.x + n.w / 2; val cy = n.y + n.h / 2
                if (out.any { kotlin.math.abs(it.x - cx) < 0.04f && kotlin.math.abs(it.y - cy) < 0.04f }) return@forEach
                val l = n.text.ifBlank { n.desc }.ifBlank { n.viewId.substringAfterLast('/') }.ifBlank { "Element" }
                out += mk(l.take(32), cx, cy, n.w, n.h, "ui")
            }
            val ordered = out.sortedWith(compareBy({ (it.y * 20).toInt() }, { it.x })).take(18).toMutableList()
            if (Explorer.symbolsOn) ordered += symbols(b, out).map { mk("Symbol", it.x, it.y, it.w, it.h, "symbol") }
            return texts to ordered
        }

        fun mk(label: String, cx: Float, cy: Float, w: Float, h: Float, src: String): Cand {
            val key = "${norm(label).take(14)}@${(cx * 25).toInt()},${(cy * 25).toInt()}"
            val st = when {
                isDangerLabel(label) || norm(label) in tabu -> "gemieden"
                isClose(label) -> "schliessen"
                else -> "offen"
            }
            return Cand(key, label, cx, cy, w, h, src, st)
        }

        /** Symbole ohne Text (Knoepfe mit Bild): Kantenbloecke in Knopfgroesse */
        fun symbols(b: Bitmap, avoid: List<Cand>): List<Cand> = runCatching {
            Vision.ensure()
            val W = 480
            val sm = Bitmap.createScaledBitmap(b, W, (b.height * W / b.width.toFloat()).toInt(), true)
            val src = Mat(); Utils.bitmapToMat(sm, src)
            val g = Mat(); Imgproc.cvtColor(src, g, Imgproc.COLOR_RGBA2GRAY)
            val e = Mat(); Imgproc.Canny(g, e, 60.0, 150.0)
            Imgproc.dilate(e, e, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(3.0, 3.0)))
            val cs = ArrayList<MatOfPoint>()
            Imgproc.findContours(e, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            val hh = sm.height.toFloat()
            val found = ArrayList<Cand>()
            for (c in cs) {
                val r = Imgproc.boundingRect(c)
                val rw = r.width / W.toFloat(); val rh = r.height / hh
                val asp = r.width.toFloat() / r.height
                if (rw !in 0.035f..0.11f || rh !in 0.035f..0.2f || asp !in 0.6f..1.7f) continue
                val cx = (r.x + r.width / 2f) / W; val cy = (r.y + r.height / 2f) / hh
                if (!(cx < 0.16f || cx > 0.6f || cy < 0.13f || cy > 0.84f)) continue  // nur Randzone: dort sitzt die Bedienoberflaeche
                if (avoid.any { kotlin.math.abs(it.x - cx) < 0.05f && kotlin.math.abs(it.y - cy) < 0.06f }) continue
                if (found.any { kotlin.math.abs(it.x - cx) < 0.04f && kotlin.math.abs(it.y - cy) < 0.05f }) continue
                found += Cand("sym", "Symbol", cx, cy, rw, rh, "symbol")
            }
            src.release(); g.release(); e.release()
            found.sortedByDescending { it.w * it.h }.take(6).sortedWith(compareBy({ (it.y * 20).toInt() }, { it.x }))
        }.getOrDefault(emptyList())

        // ----- Merken -----

        fun match(b: Bitmap, texts: List<String>? = null): Pair<Scr?, IntArray> {
            val sg = sig(b)
            val m = screens.firstOrNull { s ->
                val d = diff(sg, sigs[s.id]!!)
                d < 0.035f || (d < 0.12f && texts != null && s.texts.size >= 3 && jacc(texts, s.texts) >= 0.8f)
            }
            return m to sg
        }

        suspend fun register(b: Bitmap, parent: Scr?): Pair<Scr, Boolean> {
            val (texts, cands) = analyze(b)
            val (m, sg) = match(b, texts)
            if (m != null) {
                cands.forEach { c -> if (m.cands.none { it.key == c.key }) m.cands += c }
                return m to false
            }
            val s = Scr("S${screens.size + 1}", texts, cands.toMutableList(), parent?.id ?: "", title = lastTitle)
            screens += s; sigs[s.id] = sg
            runCatching {
                val sc = 900f / b.width
                val small = if (sc < 1f) Bitmap.createScaledBitmap(b, 900, (b.height * sc).toInt(), true) else b
                File(dir, "screens/${s.id}.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            }
            log("Neuer Screen ${s.id}: " + texts.take(6).joinToString(" | ").ifBlank { "(kein Text)" })
            if (screens.size % 3 == 0) save(false)
            return s to true
        }

        fun fixPath(s: Scr) {
            val i = path.indexOf(s)
            if (i >= 0) while (path.size > i + 1) path.removeAt(path.size - 1) else { path.clear(); path.add(s) }
        }

        // ----- Entscheiden -----

        fun isDeadEnd(s: Scr): Boolean {
            val t = s.texts.joinToString(" ").lowercase()
            return listOf("datenschutz", "passwort", "password", "privacy", "konto", "support").any { t.contains(it) } && path.size > 1
        }

        fun nextCand(s: Scr): Cand? {
            if (path.size > maxDepth || isDeadEnd(s)) return null
            if (isDanger(s)) return s.cands.firstOrNull { (it.state == "schliessen" || it.state == "offen") && isClose(it.label) }
            val done = s.cands.count { it.state == "wirkt" || it.state == "ohne Wirkung" }
            if (done >= (if (path.size > 1) 5 else 14)) return null
            return s.cands.firstOrNull { it.state == "offen" && norm(it.label) !in tabu }
        }

        suspend fun announce(c: Cand): String {
            Live.queue = listOf(Live.Marker(1, 0, c.x, c.y, 0f, 0f, 0f, 0f, c.label.take(26)))
            val t = Live.now(); Live.waitStart = t; Live.waitEnd = t + countdownMs
            ui.place(c.y)
            ui.status("${actions + 1}. Tipp gleich: \"${c.label.take(24)}\"")
            while (Live.now() < Live.waitEnd) {
                if (stop) return "stop"
                if (skip) { skip = false; return "skip" }
                if (never) { never = false; return "never" }
                if (teach) return "teach"
                if (pause) return "pause"
                if (retreat) { retreat = false; return "retreat" }
                delay(50)
            }
            return "go"
        }

        suspend fun tapPoint(x: Float, y: Float) {
            ui.setHidden(true); delay(80)
            dev.tap(x * dev.width, y * dev.height, 60)
            ui.setHidden(false)
            Live.ripple(x, y)
            Live.queue = emptyList(); Live.waitEnd = 0
        }

        /** Tippt, misst die Wirkung, haelt Graph und Pfad aktuell. null = Abbruch */
        suspend fun doTap(cur: Scr, c: Cand): Scr? {
            actions++
            val before = shot()
            tapPoint(c.x, c.y)
            val b = settle() ?: run { c.state = "kein Screenshot"; return cur }
            guardApp()
            val (next, isNew) = register(b, cur)
            if (next === cur) {
                c.state = "ohne Wirkung"
                log("${cur.id}: \"${c.label}\" (%.2f,%.2f) -> keine sichtbare Wirkung".format(Locale.US, c.x, c.y))
                return cur
            }
            c.state = "wirkt"; c.to = next.id
            if (before != null) runCatching { addSuggestion(before, cur, c, next) }
            edges += Edge(cur.id, c.label, c.x, c.y, next.id)
            log("${cur.id}: \"${c.label}\" (%.2f,%.2f) -> ${next.id}${if (isNew) " (neu)" else ""}".format(Locale.US, c.x, c.y))
            if (isNew) path.add(next) else fixPath(next)
            return next
        }

        /** Bild des getippten Elements ausschneiden und als Vorschlag zum Bestaetigen ablegen */
        fun addSuggestion(b: Bitmap, from: Scr, c: Cand, to: Scr) {
            if (sugs.any { it.from == from.id && kotlin.math.abs(it.x - c.x) < 0.03f && kotlin.math.abs(it.y - c.y) < 0.03f }) return
            val W = b.width; val H = b.height
            var bw = if (c.w > 0.03f) c.w else 0.075f; var bh = if (c.h > 0.03f) c.h else 0.075f
            if (c.src == "text" || c.src == "ui") { bw = minOf(c.w + 0.01f, 0.5f); bh = minOf(c.h + 0.01f, 0.2f) }
            else { val s = maxOf(bw, bh * H / W); bw = s; bh = s * W / H }
            val l = ((c.x - bw / 2) * W).toInt().coerceIn(0, W - 8); val t = ((c.y - bh / 2) * H).toInt().coerceIn(0, H - 8)
            val cw = (bw * W).toInt().coerceIn(8, W - l); val ch = (bh * H).toInt().coerceIn(8, H - t)
            val crop = Bitmap.createBitmap(b, l, t, cw, ch)
            val id = "E${sugs.size + 1}"
            File(dir, "elements").mkdirs()
            File(dir, "elements/$id.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val name = when {
                c.src == "text" || c.src == "ui" -> c.label
                to.title.isNotBlank() -> to.title
                else -> "Symbol ${(c.x * 100).toInt()}-${(c.y * 100).toInt()}"
            }
            sugs += Sug(id, name, c.x, c.y, cw / W.toFloat(), ch / H.toFloat(), from.id, to.id, c.src)
        }

        suspend fun guardApp() {
            val fg = dev.foregroundPackage()
            if (pkg0.isNotBlank() && !pkg0.contains("launcher") && fg.isNotBlank() && fg != pkg0 && !fg.contains("systemui") && !fg.contains("inputmethod")) {
                log("App verlassen ($fg) - starte $pkg0 neu")
                dev.launch(pkg0); delay(4000)
            }
        }

        suspend fun exec(how: String) {
            when {
                how == "back" -> dev.back()
                how.startsWith("tap:") -> {
                    val p = how.removePrefix("tap:").split(",")
                    tapPoint(p[0].toFloat(), p[1].toFloat())
                }
            }
        }

        /** Von s zurueck zu parent. null = Abbruch */
        suspend fun goBack(s: Scr, parent: Scr): Scr? {
            val ways = ArrayList<String>()
            if (s.exit.isNotBlank()) ways += s.exit
            else {
                s.cands.filter { it.state == "schliessen" }.sortedBy { it.y - it.x * 0.3f }.take(3).forEach { ways += "tap:%.4f,%.4f".format(Locale.US, it.x, it.y) }
                ways += "back"
                s.cands.filter { it.src == "symbol" && it.state == "offen" && it.x > 0.6f && it.y < 0.4f }.take(2).forEach { ways += "tap:%.4f,%.4f".format(Locale.US, it.x, it.y) }
            }
            for (w in ways) {
                if (stop) return null
                ui.status("Zurueck von ${s.id} nach ${parent.id}: $w")
                exec(w)
                val b = settle() ?: continue
                val (m, _) = match(b, analyze(b).first)
                when {
                    m === parent -> { s.exit = w; log("${s.id} -> zurueck ${parent.id} per $w"); return parent }
                    m === s -> continue
                    m != null -> { log("${s.id} -> ${m.id} (statt ${parent.id}) per $w"); return m }
                    else -> {
                        val (n, isNew) = register(b, s)
                        if (isNew && isDanger(n)) {
                            val safe = nextCand(n)
                            if (safe != null) { tapPoint(safe.x, safe.y); safe.state = "wirkt"; log("Sicherheitsabfrage ${n.id}: \"${safe.label}\" getippt"); settle() }
                            continue
                        }
                        if (isNew) { path.add(n); log("${s.id}: $w fuehrte zu neuem Screen ${n.id}"); return n }
                    }
                }
            }
            // Mensch fragen
            for (round in 0 until 3) {
                questions += "Wie komme ich von ${s.id} zurueck zu ${parent.id}?"
                val a = ui.ask("Ich komme von ${s.id} nicht zurueck zu ${parent.id}. Was soll ich tun?", listOf("Punkt zeigen", "Ich gehe selbst zurueck", "Beenden"))
                when (a) {
                    0 -> {
                        val p = ui.pickPoint("Tippe auf den Knopf, der zurueckfuehrt") ?: continue
                        val how = "tap:%.4f,%.4f".format(Locale.US, p.first, p.second)
                        exec(how)
                        val b = settle() ?: continue
                        val (r, isNew) = register(b, s)
                        if (r === parent) { s.exit = how; log("${s.id} -> ${parent.id} per Nutzer-Punkt"); return parent }
                        if (r !== s) { if (isNew) path.add(r); return r }
                    }
                    1 -> {
                        ui.ask("Geh selbst zurueck, dann tippe Weiter.", listOf("Weiter"))
                        val b = shot() ?: return null
                        val (r, isNew) = register(b, null)
                        if (isNew) path.clear()
                        return r
                    }
                    else -> return null
                }
            }
            return null
        }

        suspend fun run() {
            for (i in 4 downTo 1) { ui.status("Start in $i s - wechsle ins Spiel"); delay(1000); if (stop) return }
            val b0 = shot() ?: run { log("Kein Screenshot moeglich (Erfassung pruefen)"); return }
            var cur = register(b0, null).first
            path.add(cur)
            while (!stop && actions < MAX_ACTIONS && System.currentTimeMillis() - t0 < MAX_MS) {
                if (pause) {
                    ui.status("Pausiert - spiel selbst, dann Weiter")
                    while (pause && !stop) delay(200)
                    if (stop) break
                    val b = shot() ?: break
                    cur = register(b, null).first
                    fixPath(cur); continue
                }
                if (retreat) { retreat = false; if (path.size > 1) { val r = goBack(cur, path[path.size - 2]) ?: break; cur = r; fixPath(r) } else { dev.back(); delay(1200) }; continue }
                val c = nextCand(cur)
                if (c == null) {
                    if (path.size <= 1) break
                    val r = goBack(cur, path[path.size - 2]) ?: break
                    cur = r; fixPath(r); continue
                }
                when (announce(c)) {
                    "stop" -> break
                    "skip" -> { c.state = "uebersprungen"; continue }
                    "never" -> { c.state = "tabu"; addTabu(ctx, c.label); log("Tabu (ueberall): \"${c.label}\""); continue }
                    "pause" -> continue
                    "retreat" -> {
                        if (path.size > 1) { val r = goBack(cur, path[path.size - 2]) ?: break; cur = r; fixPath(r) } else { dev.back(); delay(1200) }
                        continue
                    }
                    "teach" -> {
                        teach = false; Live.queue = emptyList()
                        val p = ui.pickPoint("Tippe auf das, was ich ausprobieren soll") ?: continue
                        val uc = Cand("user$actions", "vom Nutzer", p.first, p.second, 0.06f, 0.06f, "user")
                        cur.cands += uc
                        cur = doTap(cur, uc) ?: break
                        continue
                    }
                }
                cur = doTap(cur, c) ?: break
            }
        }

        // ----- HUD-Scan: Bedienelemente ohne Tippen finden -----

        suspend fun runHud() {
            for (i in 3 downTo 1) { ui.status("HUD-Scan in $i s - Spiel ohne offene Fenster zeigen"); delay(1000); if (stop) return }
            val frames = ArrayList<Bitmap>()
            var full: Bitmap? = null
            val swipes = listOf(floatArrayOf(0.30f, 0.28f, 0.66f, 0.28f), floatArrayOf(0.66f, 0.30f, 0.30f, 0.30f), floatArrayOf(0.50f, 0.18f, 0.50f, 0.40f))
            for (i in 0 until 7) {
                if (stop) return
                ui.status("HUD-Scan: Bild ${i + 1} von 7 (Kamera wird bewegt)")
                val b = shot() ?: continue
                if (full == null) full = b
                frames += Bitmap.createScaledBitmap(b, 640, (b.height * 640f / b.width).toInt(), true)
                val sw = swipes[i % 3]
                ui.setHidden(true); delay(80)
                dev.swipe(sw[0] * dev.width, sw[1] * dev.height, sw[2] * dev.width, sw[3] * dev.height, 450)
                ui.setHidden(false); delay(800)
            }
            val f0 = full ?: run { log("Kein Screenshot"); return }
            if (frames.size < 4) { log("Zu wenige Bilder"); return }
            ui.status("HUD-Scan: Auswertung ...")
            register(f0, null)
            val boxes = runCatching { hudBoxes(frames) }.getOrElse { log("Fehler: ${it.message}"); emptyList() }
            File(dir, "elements").mkdirs()
            boxes.forEach { r ->
                val pad = 0.004f
                val l = ((r[0] - pad) * f0.width).toInt().coerceIn(0, f0.width - 8); val t = ((r[1] - pad) * f0.height).toInt().coerceIn(0, f0.height - 8)
                val cw = ((r[2] + 2 * pad) * f0.width).toInt().coerceIn(8, f0.width - l); val ch = ((r[3] + 2 * pad) * f0.height).toInt().coerceIn(8, f0.height - t)
                val crop = Bitmap.createBitmap(f0, l, t, cw, ch)
                val id = "E${sugs.size + 1}"
                File(dir, "elements/$id.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val cx = r[0] + r[2] / 2; val cy = r[1] + r[3] / 2
                val name = "Symbol " + (if (cx < 0.33f) "links" else if (cx > 0.66f) "rechts" else "mitte") + " " + (if (cy < 0.33f) "oben" else if (cy > 0.66f) "unten" else "mitte")
                sugs += Sug(id, name, cx, cy, cw / f0.width.toFloat(), ch / f0.height.toFloat(), "S1", "", "hud", "hud")
            }
            log("HUD-Scan: ${sugs.size} Elemente gefunden")
        }

        /** Was ueber alle Bilder gleich bleibt (trotz bewegter Kamera), ist Bedienoberflaeche. Gibt relative Boxen x,y,w,h zurueck. */
        fun hudBoxes(frames: List<Bitmap>): List<FloatArray> {
            Vision.ensure()
            val W = 640; val H = frames[0].height; val n = frames.size
            val px = frames.map { b -> IntArray(W * H).also { b.getPixels(it, 0, W, 0, 0, W, H) } }
            val st = ByteArray(W * H)
            val a = IntArray(n); val bb = IntArray(n); val c = IntArray(n)
            for (p in 0 until W * H) {
                for (i in 0 until n) { val v = px[i][p]; a[i] = (v shr 16) and 255; bb[i] = (v shr 8) and 255; c[i] = v and 255 }
                val ma = a.sorted()[n / 2]; val mb = bb.sorted()[n / 2]; val mc = c.sorted()[n / 2]
                var cnt = 0
                for (i in 0 until n) if (maxOf(kotlin.math.abs(a[i] - ma), kotlin.math.abs(bb[i] - mb), kotlin.math.abs(c[i] - mc)) <= 18) cnt++
                if (cnt * 10 >= n * 7) st[p] = 255.toByte()
            }
            val base = Mat(H, W, CvType.CV_8UC1); base.put(0, 0, st)
            fun k(s: Int) = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(s.toDouble(), s.toDouble()))
            val all = ArrayList<IntArray>()
            for ((close, er) in listOf(5 to 3, 3 to 5, 1 to 7)) {
                val m = Mat()
                Imgproc.morphologyEx(base, m, Imgproc.MORPH_OPEN, k(3))
                if (close > 1) Imgproc.morphologyEx(m, m, Imgproc.MORPH_CLOSE, k(close))
                Imgproc.erode(m, m, k(er))
                val cs = ArrayList<MatOfPoint>()
                Imgproc.findContours(m, cs, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
                for (ct in cs) {
                    val r = Imgproc.boundingRect(ct)
                    val w = r.width + er; val h = r.height + er
                    if (w.toFloat() / W !in 0.03f..0.2f || h.toFloat() / H !in 0.06f..0.3f || w.toFloat() / h !in 0.55f..1.8f) continue
                    all += intArrayOf(r.x - er / 2, r.y - er / 2, w, h)
                }
                m.release()
            }
            base.release()
            fun inter(p: IntArray, q: IntArray): Int {
                val x1 = maxOf(p[0], q[0]); val y1 = maxOf(p[1], q[1]); val x2 = minOf(p[0] + p[2], q[0] + q[2]); val y2 = minOf(p[1] + p[3], q[1] + q[3])
                return maxOf(0, x2 - x1) * maxOf(0, y2 - y1)
            }
            val keep = all.filter { p ->
                all.count { q -> q !== p && inter(p, q) > 0.8f * q[2] * q[3] && q[2] * q[3] < p[2] * p[3] * 0.7f } < 2
            }
            val fin = ArrayList<IntArray>()
            for (p in keep.sortedBy { it[2] * it[3] }) {
                if (fin.any { q -> inter(p, q) > 0.5f * minOf(p[2] * p[3], q[2] * q[3]) }) continue
                fin += p
            }
            return fin.sortedWith(compareBy({ it[1] / 30 }, { it[0] })).map { floatArrayOf(it[0].toFloat() / W, it[1].toFloat() / H, it[2].toFloat() / W, it[3].toFloat() / H) }
        }

        // ----- Ergebnis -----

        fun cell(s: String) = s.replace("|", "/").replace("\n", " ")

        fun save(final: Boolean) {
            val secs = ((System.currentTimeMillis() - t0) / 1000).toInt()
            val dev0 = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}"
            val g = Graph(pkg0, dev0, actions, secs, screens, edges, questions)
            File(dir, "suggestions.json").writeText(Store.json.encodeToString(sugs.toList()))
            File(dir, "graph.json").writeText(Store.json.encodeToString(g))
            val md = buildString {
                appendLine("# FlowTap Erkundung $id")
                appendLine("App: ${pkg0.ifBlank { "?" }} (Hinweis: bei Unity-Spielen meldet Android oft nur den Launcher)  ")
                appendLine("Geraet: $dev0  ")
                appendLine("Dauer: ${secs}s, Aktionen: $actions, Screens: ${screens.size}  ")
                appendLine()
                appendLine("## So liest du das")
                appendLine("- Koordinaten sind relativ zum Bildschirm: x 0 = links, 1 = rechts; y 0 = oben, 1 = unten.")
                appendLine("- Zu jedem Screen gibt es screens/Sn.jpg (Original) und screens/Sn_map.jpg (alle Kandidaten mit Nummer; gruen = hat etwas bewirkt, grau = keine Wirkung, rot = bewusst gemieden/tabu, gelb = nicht probiert, blau = Schliessen-Knopf, violett = vom Nutzer gezeigt).")
                appendLine("- elements/En.png = Bild jedes Elements, das beim Tippen etwas bewirkt hat (suggestions.json: Name, Ort, Ziel-Screen). Der Nutzer bestaetigt sie in der App unter Bibliothek > Vorschlaege.")
                appendLine("- graph.json enthaelt dasselbe maschinenlesbar. Zustaende: wirkt, ohne Wirkung, gemieden (Gefahrwort wie Kaufen/Loeschen/Beenden), tabu (Nutzer), uebersprungen, schliessen, offen.")
                appendLine("- Texte stammen aus Texterkennung und koennen Fehler enthalten. \"Symbol\" = Knopf ohne Text, per Kantenerkennung gefunden.")
                appendLine()
                appendLine("## Uebergaenge")
                if (edges.isEmpty()) appendLine("(keine)")
                edges.forEach { appendLine("- ${it.from} --[\"${it.label}\" @ %.2f,%.2f]--> ${it.to}".format(Locale.US, it.x, it.y)) }
                appendLine()
                appendLine("## Screens")
                screens.forEach { s ->
                    appendLine("### ${s.id}${if (s.parent.isNotBlank()) " (entdeckt von ${s.parent})" else " (Start)"}")
                    appendLine("Zurueck: ${s.exit.ifBlank { "nicht ermittelt" }}  ")
                    appendLine("Texte: " + s.texts.take(40).joinToString(" | ").ifBlank { "(keine)" })
                    appendLine()
                    appendLine("| Nr | Label | Quelle | x | y | Ergebnis |")
                    appendLine("|---|---|---|---|---|---|")
                    s.cands.forEachIndexed { i, c ->
                        appendLine("| ${i + 1} | ${cell(c.label)} | ${c.src} | %.3f | %.3f | ${c.state}${if (c.to.isNotBlank()) " -> " + c.to else ""} |".format(Locale.US, c.x, c.y))
                    }
                    appendLine()
                }
                appendLine("## Offene Fragen an den Nutzer")
                if (questions.isEmpty()) appendLine("(keine)") else questions.distinct().forEach { appendLine("- $it") }
                appendLine("- Welche Screens/Knoepfe waren wichtig, welche sollen nie getippt werden?")
                appendLine()
                appendLine("## Verlauf")
                timeline.forEach { appendLine("    $it") }
            }
            File(dir, "report.md").writeText(md)
            File(dir, "summary.txt").writeText("${screens.size} Screens, $actions Aktionen, ${secs}s")
            if (final) maps()
        }

        fun maps() = screens.forEach { s ->
            runCatching {
                val f = File(dir, "screens/${s.id}.jpg")
                val bm = BitmapFactory.decodeFile(f.path).copy(Bitmap.Config.ARGB_8888, true)
                val cv = Canvas(bm)
                val W = bm.width.toFloat(); val H = bm.height.toFloat()
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f }
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; typeface = Typeface.DEFAULT_BOLD }
                val bg = Paint().apply { style = Paint.Style.FILL }
                s.cands.forEachIndexed { i, c ->
                    val col = when (c.state) {
                        "wirkt" -> 0xFF2EE59D.toInt(); "ohne Wirkung" -> 0xFF9AA0A6.toInt()
                        "gemieden", "tabu" -> 0xFFFF5252.toInt(); "schliessen" -> 0xFF4DA3FF.toInt()
                        else -> if (c.src == "user") 0xFFA58BFF.toInt() else 0xFFFFC857.toInt()
                    }
                    val bw = maxOf(c.w, 0.03f) * W; val bh = maxOf(c.h, 0.03f) * H
                    val l = c.x * W - bw / 2; val t = c.y * H - bh / 2
                    p.color = col; cv.drawRect(l, t, l + bw, t + bh, p)
                    bg.color = col; cv.drawRect(l, t - 30f, l + 14f + 16f * (i + 1).toString().length, t, bg)
                    tp.color = Color.BLACK; cv.drawText((i + 1).toString(), l + 6f, t - 5f, tp)
                }
                File(dir, "screens/${s.id}_map.jpg").outputStream().use { bm.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            }
        }

        fun finish() {
            log("Beendet: ${screens.size} Screens, $actions Aktionen")
            save(true)
            root(ctx).listFiles { f -> f.isDirectory }.orEmpty().sortedByDescending { it.name }.drop(3).forEach { it.deleteRecursively() }
            Notifier.finished("FlowTap: Erkundung fertig", "${screens.size} Screens, $actions Aktionen. Start > Erkundungen > ZIP teilen.")
        }
    }
}
