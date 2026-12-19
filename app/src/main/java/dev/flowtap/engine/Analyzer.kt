package dev.flowtap.engine

import android.graphics.Bitmap
import dev.flowtap.model.*

/** Macht aus Screenshot + UI-Baum + Texterkennung eine Liste vorgeschlagener Elemente. */
object Analyzer {
    private fun inter(a: Region, b: Region): Float {
        val x1 = maxOf(a.x, b.x); val y1 = maxOf(a.y, b.y)
        val x2 = minOf(a.x + a.w, b.x + b.w); val y2 = minOf(a.y + a.h, b.y + b.h)
        return if (x2 <= x1 || y2 <= y1) 0f else (x2 - x1) * (y2 - y1)
    }

    private fun area(r: Region) = r.w * r.h

    suspend fun run(shot: Bitmap, tree: List<TreeNode>, pkg: String): Analysis {
        val els = ArrayList<Element>()
        // 1) klickbare UI-Elemente
        tree.filter { it.clickable && it.w * it.h < 0.6f }.forEach { n ->
            val label = n.text.ifBlank { n.desc }.ifBlank { n.viewId.substringAfterLast('/') }
            els += Element(
                id = "", kind = ElKind.CLICK, label = label.take(60), region = Region(n.x, n.y, n.w, n.h),
                viewId = n.viewId, source = "ui"
            )
        }
        // 2) Texte per OCR
        val ocr = runCatching { Ocr.recognize(shot) }.getOrNull()
        ocr?.textBlocks?.flatMap { it.lines }?.forEach { line ->
            val bb = line.boundingBox ?: return@forEach
            val r = Region(
                (bb.left.toFloat() / shot.width).coerceIn(0f, 1f), (bb.top.toFloat() / shot.height).coerceIn(0f, 1f),
                (bb.width().toFloat() / shot.width).coerceIn(0f, 1f), (bb.height().toFloat() / shot.height).coerceIn(0f, 1f)
            )
            if (area(r) <= 0f) return@forEach
            val host = els.indexOfFirst { it.source == "ui" && inter(it.region, r) / area(r) > 0.6f }
            if (host >= 0) {
                if (els[host].ocr.isBlank()) els[host] = els[host].copy(ocr = line.text)
            } else {
                els += Element(id = "", kind = ElKind.SUGGEST, label = line.text.take(60), ocr = line.text, region = r, source = "ocr")
            }
        }
        // 3) Lesereihenfolge, Ids vergeben
        val sorted = els.sortedWith(compareBy({ (it.region.y * 50).toInt() }, { it.region.x })).take(80)
            .mapIndexed { i, e -> e.copy(id = "E${i + 1}") }
        return Analysis(
            name = "Analyse " + java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.GERMANY).format(java.util.Date()),
            pkg = pkg, width = shot.width, height = shot.height, elements = sorted, tree = tree.take(300)
        )
    }
}
