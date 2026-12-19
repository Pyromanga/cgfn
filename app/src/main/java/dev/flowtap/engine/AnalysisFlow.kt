package dev.flowtap.engine

import android.graphics.Bitmap
import dev.flowtap.data.Store
import dev.flowtap.model.*

/** Baut aus den eingeordneten Elementen einer Analyse einen Flow. */
object AnalysisFlow {
    fun varName(label: String, fallback: String): String {
        val s = label.lowercase().map { if (it.isLetterOrDigit()) it else '_' }.joinToString("").trim('_').take(20)
        return if (s.isEmpty() || s[0].isDigit()) fallback.lowercase() else s
    }

    /** Liefert den neuen Flow und die Analyse mit eingetragenen Bild-Ids. */
    fun build(a: Analysis, shot: Bitmap?): Pair<Script, Analysis> {
        val steps = ArrayList<Step>()
        val updated = ArrayList<Element>()
        a.elements.forEach { e ->
            var el = e
            fun tpl(): String {
                if (el.template.isNotEmpty() && Store.template(el.template) != null) return el.template
                if (shot == null) return ""
                val id = Store.saveTemplate(Vision.crop(shot, el.region))
                el = el.copy(template = id)
                return id
            }
            val name = el.label.ifBlank { el.id }
            when (el.kind) {
                ElKind.CLICK -> {
                    val useNode = el.source == "ui" && (el.viewId.isNotBlank() || el.label.isNotBlank())
                    val cond = if (useNode) Cond(type = CondType.NODE, text = el.label, viewId = el.viewId)
                    else {
                        val t = tpl()
                        if (t.isEmpty()) Cond(type = CondType.TEXT, text = el.ocr.ifBlank { el.label }, region = el.region.padded(0.12f))
                        else Cond(type = CondType.IMAGE, template = t, region = el.region.padded(0.12f))
                    }
                    steps += Step(type = StepType.TAP_IMAGE, cond = cond, timeoutMs = 5000, ms = 600, note = name)
                }
                ElKind.IMAGE -> {
                    val t = tpl()
                    if (t.isNotEmpty()) steps += Step(
                        type = StepType.WAIT_COND, cond = Cond(type = CondType.IMAGE, template = t, region = el.region.padded(0.12f)),
                        timeoutMs = 10000, ms = 300, note = "Warte auf $name"
                    )
                }
                ElKind.DISPLAY -> {
                    val v = varName(name, "wert_" + el.id)
                    steps += Step(type = StepType.OCR_TO_VAR, name = v, cond = Cond(type = CondType.TEXT, region = el.region.padded(0.01f)), note = name)
                    steps += Step(type = StepType.LOG, text = "$name: {$v}", ms = 0)
                }
                ElKind.INPUT -> {
                    steps += Step(type = StepType.TAP, x = el.region.x + el.region.w / 2, y = el.region.y + el.region.h / 2, ms = 500, note = "Feld $name")
                    steps += Step(type = StepType.TYPE_TEXT, text = "", ms = 400, note = "Text fuer $name eintragen")
                }
                ElKind.SUGGEST, ElKind.IGNORE -> {}
            }
            updated += el
        }
        val script = Script(
            name = "Aus " + a.name, targetPackage = a.pkg, steps = steps,
            description = "Erzeugt aus einer Bildschirm-Analyse. Pruefe die Schritte und passe Zeiten an."
        )
        return script to a.copy(elements = updated)
    }
}
