package dev.flowtap.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.FileProvider
import dev.flowtap.data.Store
import dev.flowtap.model.*
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Alles, was noetig ist, um einen analysierten Bildschirm einer KI zu zeigen. */
object AiExport {
    fun kindArgb(k: ElKind): Int = when (k) {
        ElKind.CLICK -> 0xFF4DF0B4.toInt()
        ElKind.DISPLAY -> 0xFFFFC857.toInt()
        ElKind.IMAGE -> 0xFFA58BFF.toInt()
        ElKind.INPUT -> 0xFF5CC8FF.toInt()
        ElKind.SUGGEST -> 0xFFAAB3C8.toInt()
        ElKind.IGNORE -> 0x66FFFFFF
    }

    /** Screenshot mit nummerierten Rahmen (Set-of-Mark): die KI kann sich auf "E3" beziehen. */
    fun annotated(a: Analysis, shot: Bitmap): Bitmap {
        val out = shot.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = out.width / 280f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = out.width / 30f; isFakeBoldText = true }
        a.elements.filter { it.kind != ElKind.IGNORE }.forEach { e ->
            val col = kindArgb(e.kind)
            val r = RectF(e.region.x * out.width, e.region.y * out.height, (e.region.x + e.region.w) * out.width, (e.region.y + e.region.h) * out.height)
            stroke.color = col; c.drawRect(r, stroke)
            val tw = txt.measureText(e.id) + out.width / 60f
            val th = txt.textSize * 1.25f
            val tag = RectF(r.left, (r.top - th).coerceAtLeast(0f), r.left + tw, (r.top - th).coerceAtLeast(0f) + th)
            fill.color = col; c.drawRect(tag, fill)
            c.drawText(e.id, tag.left + out.width / 120f, tag.bottom - th * 0.22f, txt)
        }
        return out
    }

    private fun pos(r: Region): String {
        val cx = r.x + r.w / 2; val cy = r.y + r.h / 2
        val h = when { cx < 0.34f -> "links"; cx > 0.66f -> "rechts"; else -> "mitte" }
        val v = when { cy < 0.34f -> "oben"; cy > 0.66f -> "unten"; else -> "mittig" }
        return "$v $h"
    }

    private fun pct(f: Float) = (f * 100).toInt()

    fun elementsText(a: Analysis): String = a.elements.filter { it.kind != ElKind.IGNORE }.joinToString("\n") { e ->
        val r = e.region
        buildString {
            append("${e.id} [${e.kind.label}] ${pos(r)}, Mitte x=${"%.2f".format(java.util.Locale.US, r.x + r.w / 2)} y=${"%.2f".format(java.util.Locale.US, r.y + r.h / 2)}")
            if (e.label.isNotBlank()) append(" - \"${e.label}\"")
            if (e.ocr.isNotBlank() && e.ocr != e.label) append(" (Text: \"${e.ocr.replace('\n', ' ')}\")")
            if (e.note.isNotBlank()) append(" | Hinweis: ${e.note}")
        }
    }

    fun treeText(a: Analysis): String = a.tree.take(120).joinToString("\n") { n ->
        val label = n.text.ifBlank { n.desc }.ifBlank { n.viewId.substringAfterLast('/') }
        "${n.cls}${if (n.clickable) " (klickbar)" else ""} \"${label.take(60)}\" bei ${pct(n.x)}%,${pct(n.y)}% Groesse ${pct(n.w)}x${pct(n.h)}%"
    }

    fun prompt(a: Analysis): String = buildString {
        appendLine("Du hilfst mir, eine Android-App zu bedienen. Ich schicke dir einen Screenshot. Auf dem markierten Bild haben die Elemente Nummern (E1, E2, ...). Eine Liste dazu steht unten.")
        appendLine()
        appendLine("App: ${a.pkg.ifBlank { "unbekannt" }}")
        appendLine("Bildschirm: ${a.width} x ${a.height} px. Alle Positionen unten sind relativ (0 = links/oben, 1 = rechts/unten).")
        if (a.note.isNotBlank()) { appendLine(); appendLine("Mein Ziel / meine Frage: ${a.note}") }
        appendLine()
        appendLine("Elemente:")
        appendLine(elementsText(a))
        appendLine()
        appendLine("Aufgaben:")
        appendLine("1. Beschreibe den Bildschirm so, dass es jemand versteht, der ihn nicht sehen kann: Was ist das fuer ein Bildschirm, was steht wo, was kann man tun?")
        appendLine("2. Schlage die Schritte vor, um mein Ziel zu erreichen. Nenne die Elemente mit ihrer Nummer.")
        appendLine("3. Gib zusaetzlich einen Flow fuer die App FlowTap aus, als ein einziges JSON in einem Codeblock, falls das sinnvoll ist.")
        appendLine()
        appendLine("Regeln fuer das FlowTap-JSON:")
        appendLine("- Aufbau: {\"name\":\"...\",\"steps\":[ ... ]}")
        appendLine("- Schritt-Typen (type): TAP (x,y relativ), TAP_IMAGE (sucht und tippt), LONG_PRESS, SWIPE (x,y -> x2,y2), WAIT (ms), WAIT_COND (wartet auf cond), TYPE_TEXT (text), BACK, HOME, LAUNCH_APP (text = Paketname), LOG (text), STOP.")
        appendLine("- Fuer TAP_IMAGE und WAIT_COND nimm cond {\"type\":\"TEXT\",\"text\":\"Beschriftung\"} (liest Text per OCR) und gib optional region {\"x\":..,\"y\":..,\"w\":..,\"h\":..} an. Bilder kann ich dir nicht mitgeben.")
        appendLine("- Ohne sichere Beschriftung nimm TAP mit der Mitte des Elements (x,y aus der Liste).")
        appendLine("- Nach jedem Schritt wartet \"ms\" Millisekunden (Standard 500). Gib nach Ladevorgaengen mehr Zeit.")
        appendLine("- Beispiel: {\"name\":\"Anmelden\",\"steps\":[{\"type\":\"TAP_IMAGE\",\"cond\":{\"type\":\"TEXT\",\"text\":\"Anmelden\"},\"timeoutMs\":5000,\"ms\":800},{\"type\":\"TAP\",\"x\":0.5,\"y\":0.82,\"ms\":500}]}")
        if (a.tree.isNotEmpty()) {
            appendLine()
            appendLine("UI-Struktur laut Android (kann in Spielen leer sein):")
            appendLine(treeText(a))
        }
    }

    fun readme(a: Analysis) = "FlowTap Analyse \"${a.name}\"\n\n" +
        "screenshot.png = Original, annotated.png = mit Nummern, elements.json = Elemente, ui_tree.txt = Android-Struktur.\n" +
        "Die Datei prompt.txt enthaelt eine fertige Aufgabe fuer eine KI.\n"

    fun zip(a: Analysis, shot: Bitmap, out: OutputStream) {
        ZipOutputStream(out).use { z ->
            fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
            fun png(b: Bitmap): ByteArray = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            put("screenshot.png", png(shot))
            put("annotated.png", png(annotated(a, shot)))
            put("elements.json", Store.json.encodeToString(a).toByteArray())
            put("ui_tree.txt", treeText(a).toByteArray())
            put("prompt.txt", prompt(a).toByteArray())
            put("README.txt", readme(a).toByteArray())
        }
    }

    fun copyPrompt(ctx: Context, a: Analysis) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("FlowTap Prompt", prompt(a)))
    }

    enum class Mode { TEXT, SMALL, FULL }

    /** Verkleinertes, markiertes Bild als JPEG (ca. 100-200 KB) */
    fun smallJpeg(a: Analysis, shot: Bitmap, maxW: Int = 720): ByteArray {
        val ann = annotated(a, shot)
        val sc = maxW.toFloat() / ann.width
        val small = if (sc < 1f) Bitmap.createScaledBitmap(ann, maxW, (ann.height * sc).toInt(), true) else ann
        return java.io.ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
    }

    fun approxKb(a: Analysis, shot: Bitmap, mode: Mode): Int = when (mode) {
        Mode.TEXT -> prompt(a).toByteArray().size / 1024 + 1
        Mode.SMALL -> (smallJpeg(a, shot).size + prompt(a).toByteArray().size) / 1024 + 1
        Mode.FULL -> shot.width * shot.height / 900
    }

    /** Teilt ueber das Android-Teilen-Menue: nur Text, Text + kleines Bild, oder volle Bilder. */
    fun share(ctx: Context, a: Analysis, shot: Bitmap, mode: Mode) {
        val i: Intent
        if (mode == Mode.TEXT) {
            i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, prompt(a)) }
        } else {
            val dir = File(ctx.cacheDir, "share").also { it.deleteRecursively(); it.mkdirs() }
            val auth = ctx.packageName + ".files"
            val uris = ArrayList<android.net.Uri>()
            if (mode == Mode.SMALL) {
                val f = File(dir, "screen_small.jpg").also { it.writeBytes(smallJpeg(a, shot)) }
                uris += FileProvider.getUriForFile(ctx, auth, f)
            } else {
                val f1 = File(dir, "annotated.png").also { f -> f.outputStream().use { annotated(a, shot).compress(Bitmap.CompressFormat.PNG, 100, it) } }
                val f2 = File(dir, "screenshot.png").also { f -> f.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                uris += FileProvider.getUriForFile(ctx, auth, f1); uris += FileProvider.getUriForFile(ctx, auth, f2)
            }
            i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = if (mode == Mode.SMALL) "image/jpeg" else "image/png"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                putExtra(Intent.EXTRA_TEXT, prompt(a))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri("", uris[0]).also { cd -> uris.drop(1).forEach { u -> cd.addItem(ClipData.Item(u)) } }
            }
        }
        ctx.startActivity(Intent.createChooser(i, "Analyse teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private val compact = kotlinx.serialization.json.Json { encodeDefaults = false; ignoreUnknownKeys = true }

    /** Flow als kurzer Text fuer eine KI (Standardwerte weggelassen) mit Bitte um Pruefung/Aenderung */
    fun flowPrompt(s: Script): String =
        "Das ist ein Flow fuer die Android-App FlowTap (JSON, Positionen relativ 0..1, Zeiten in ms). Bitte pruefe ihn auf Fehler und Luecken " +
            "und gib bei Aenderungen den ganzen verbesserten Flow wieder als ein JSON in einem Codeblock aus. Aendere nichts, was ich nicht verlange.\n\n" +
            "Mein Wunsch: (hier eintragen)\n\n" + compact.encodeToString(s.copy(updated = 0))
}

/** Liest eine KI-Antwort und holt den Flow (JSON) heraus. */
object AiImport {
    fun extractJson(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0; var inStr = false; var esc = false
        for (i in start until text.length) {
            val ch = text[i]
            if (inStr) {
                if (esc) esc = false else if (ch == '\\') esc = true else if (ch == '"') inStr = false
            } else when (ch) {
                '"' -> inStr = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return text.substring(start, i + 1) }
            }
        }
        return null
    }

    fun parse(text: String): Result<Script> = runCatching {
        val j = extractJson(text) ?: error("Kein JSON gefunden")
        val s = Store.json.decodeFromString<Script>(j)
        if (s.steps.isEmpty()) error("Der Flow hat keine Schritte")
        s.copy(id = newId())
    }

    fun missingTemplates(s: Script): Int = s.allTemplates().count { Store.template(it) == null }
}
