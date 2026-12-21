@file:Suppress("MagicNumber")

package com.truckerload.utils.pdf

import android.content.Context
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.truckerload.utils.BrandConstants
import com.truckerload.utils.PdfBox
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Shared US Letter Midnight & Gold PDF renderer backed by PdfBox-Android.
 * Embeds bundled LiberationSans TTF subsets for full Cyrillic + Latin support,
 * sanitizes unsupported glyphs/emojis before width calculation, wraps table cells,
 * repeats table headers across page breaks, and stamps Page X / Y footers.
 */
object PdfBoxEngine {

    private const val REGULAR_FONT = "fonts/LiberationSans-Regular.ttf"
    private const val BOLD_FONT = "fonts/LiberationSans-Bold.ttf"

    private const val PAGE_W = 612f
    private const val PAGE_H = 792f
    private const val MARGIN_X = 36f
    private const val MARGIN_TOP = 38f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_W = PAGE_W - MARGIN_X * 2f

    private const val CELL_PAD_X = 4f
    private const val CELL_PAD_Y = 4f
    private const val KPI_GAP = 6f
    private const val KPI_HEIGHT = 40f

    private val midnight = Rgb(0x1E, 0x21, 0x50)
    private val gold = Rgb(0xC8, 0xA8, 0x67)
    private val ink = Rgb(0x1F, 0x23, 0x28)
    private val muted = Rgb(0x57, 0x60, 0x6A)
    private val headerBg = Rgb(0xE8, 0xEC, 0xF4)
    private val kpiBg = Rgb(0xF5, 0xF7, 0xFA)
    private val stripeBg = Rgb(0xF8, 0xF9, 0xFB)
    private val borderColor = Rgb(0xCF, 0xD7, 0xE3)

    fun render(context: Context, spec: PdfReportSpec): ByteArray {
        PdfBox.init(context)
        val regular = context.assets.open(REGULAR_FONT).use { it.readBytes() }
        val bold = context.assets.open(BOLD_FONT).use { it.readBytes() }
        return render(spec, regular, bold)
    }

    fun render(spec: PdfReportSpec, regularFont: ByteArray, boldFont: ByteArray): ByteArray {
        PDDocument().use { doc ->
            doc.documentInformation.title = spec.title
            val regular = PDType0Font.load(doc, ByteArrayInputStream(regularFont), true)
            val bold = PDType0Font.load(doc, ByteArrayInputStream(boldFont), true)
            val canvas = PdfCanvas(doc, regular, bold)
            try {
                drawHeader(canvas, spec)
                drawMetadata(canvas, spec.metadata)
                drawKpis(canvas, spec.kpiCards)
                spec.sections.forEach { section -> drawSection(canvas, section) }
            } finally {
                canvas.close()
            }
            stampFooters(doc, regular, spec.footer)
            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    /** Strips emojis and characters absent from [font] so getStringWidth/showText never throws. */
    internal fun sanitize(raw: String, font: PDFont): String {
        if (raw.isEmpty()) return ""
        val normalized = raw
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace("\u00A0", " ")
        val out = StringBuilder(normalized.length)
        var i = 0
        while (i < normalized.length) {
            val cp = normalized.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (isPrintableBmp(cp)) {
                val ch = String(Character.toChars(cp))
                if (canEncode(font, ch)) out.append(ch)
            }
            i += charCount
        }
        return out.toString().replace(Regex(" {2,}"), " ").trim()
    }

    private fun isPrintableBmp(cp: Int): Boolean =
        cp in 0x20..0xFFFF && cp != 0xFE0F && cp != 0xFE0E && cp != 0x200D

    private fun canEncode(font: PDFont, text: String): Boolean = runCatching {
        font.encode(text)
        true
    }.getOrDefault(false)

    internal fun wrapText(raw: String, font: PDFont, fontSize: Float, maxWidth: Float): List<String> {
        val text = sanitize(raw, font)
        if (text.isEmpty() || maxWidth <= 4f) return listOf(text)
        val words = text.split(' ').filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (textWidth(font, fontSize, candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                if (textWidth(font, fontSize, word) <= maxWidth) {
                    current = word
                } else {
                    val chunks = breakLongWord(word, font, fontSize, maxWidth)
                    lines.addAll(chunks.dropLast(1))
                    current = chunks.last()
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines.ifEmpty { listOf("") }
    }

    private fun breakLongWord(word: String, font: PDFont, fontSize: Float, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        val buf = StringBuilder()
        for (ch in word) {
            val next = buf.toString() + ch
            if (buf.isNotEmpty() && textWidth(font, fontSize, next) > maxWidth) {
                result.add(buf.toString())
                buf.clear()
            }
            buf.append(ch)
        }
        if (buf.isNotEmpty()) result.add(buf.toString())
        return result.ifEmpty { listOf(word) }
    }

    private fun textWidth(font: PDFont, fontSize: Float, text: String): Float =
        if (text.isEmpty()) 0f else font.getStringWidth(text) / 1000f * fontSize

    private fun drawHeader(c: PdfCanvas, spec: PdfReportSpec) {
        c.ensureRoom(48f)
        c.drawText(BrandConstants.DISPLAY_NAME, MARGIN_X, c.y - 10f, TextStyle(c.bold, 10f, gold))
        spec.generatedAt?.takeIf { it.isNotBlank() }?.let { gen ->
            val style = TextStyle(c.regular, 8.5f, muted)
            c.drawAligned(gen, TextBox(MARGIN_X, CONTENT_W, c.y - 10f, PdfAlign.RIGHT), style)
        }
        c.y -= 16f
        val titleStyle = TextStyle(c.bold, 16f, midnight)
        wrapText(spec.title, c.bold, 16f, CONTENT_W).forEach { line ->
            c.drawText(line, MARGIN_X, c.y - 14f, titleStyle)
            c.y -= 19f
        }
        val subStyle = TextStyle(c.regular, 9.5f, muted)
        spec.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
            wrapText(sub, c.regular, 9.5f, CONTENT_W).forEach { line ->
                c.drawText(line, MARGIN_X, c.y - 9f, subStyle)
                c.y -= 13f
            }
        }
        c.y -= 4f
        c.hLine(MARGIN_X, MARGIN_X + CONTENT_W, c.y, gold, 1.8f)
        c.y -= 12f
    }

    private fun drawMetadata(c: PdfCanvas, rows: List<PdfMetaRow>) {
        if (rows.isEmpty()) return
        val labelW = 135f
        val valueW = CONTENT_W - labelW
        val labelStyle = TextStyle(c.bold, 9f, muted)
        val valueStyle = TextStyle(c.regular, 9f, ink)
        rows.forEach { row ->
            val valueLines = wrapText(row.value, c.regular, 9f, valueW)
            val rowH = max(13f, valueLines.size * 12f + 2f)
            c.ensureRoom(rowH)
            c.drawText(sanitize(row.label, c.bold), MARGIN_X, c.y - 9f, labelStyle)
            valueLines.forEachIndexed { idx, line ->
                c.drawText(line, MARGIN_X + labelW, c.y - 9f - idx * 12f, valueStyle)
            }
            c.y -= rowH
        }
        c.y -= 8f
    }

    private fun drawKpis(c: PdfCanvas, kpis: List<PdfKpi>) {
        if (kpis.isEmpty()) return
        val labelStyle = TextStyle(c.regular, 7.5f, muted)
        val valueStyle = TextStyle(c.bold, 11f, midnight)
        kpis.chunked(4).forEach { row ->
            c.ensureRoom(KPI_HEIGHT + 8f)
            val count = row.size
            val cardW = (CONTENT_W - KPI_GAP * (count - 1)) / count
            val topY = c.y
            row.forEachIndexed { idx, kpi ->
                val x = MARGIN_X + idx * (cardW + KPI_GAP)
                val box = PdfRect(x, topY - KPI_HEIGHT, cardW, KPI_HEIGHT)
                c.fillRect(box, kpiBg)
                c.strokeRect(box, borderColor, 0.6f)
                c.fillRect(PdfRect(x, topY - 2.5f, cardW, 2.5f), gold)
                val label = wrapText(kpi.label, c.regular, 7.5f, cardW - 10f).firstOrNull().orEmpty()
                val value = wrapText(kpi.value, c.bold, 11f, cardW - 10f).firstOrNull().orEmpty()
                c.drawText(label, x + 5f, topY - 14f, labelStyle)
                c.drawText(value, x + 5f, topY - 30f, valueStyle)
            }
            c.y = topY - KPI_HEIGHT - 8f
        }
        c.y -= 4f
    }

    private fun drawSection(c: PdfCanvas, section: PdfSection) {
        when (section) {
            is PdfSection.KeyValue -> drawKeyValueSection(c, section)
            is PdfSection.Table -> drawTableSection(c, section)
            is PdfSection.Text -> drawTextSection(c, section)
        }
    }

    private fun drawSectionTitle(c: PdfCanvas, title: String) {
        c.ensureRoom(24f)
        c.drawText(sanitize(title, c.bold), MARGIN_X, c.y - 11f, TextStyle(c.bold, 11f, midnight))
        c.y -= 15f
        c.hLine(MARGIN_X, MARGIN_X + CONTENT_W, c.y, borderColor, 0.7f)
        c.y -= 6f
    }

    private fun drawKeyValueSection(c: PdfCanvas, section: PdfSection.KeyValue) {
        section.title?.takeIf { it.isNotBlank() }?.let { drawSectionTitle(c, it) }
        drawMetadata(c, section.rows)
    }

    private fun drawTextSection(c: PdfCanvas, section: PdfSection.Text) {
        val color = if (section.muted) muted else ink
        val size = if (section.muted) 8.5f else 9.5f
        val style = TextStyle(c.regular, size, color)
        wrapText(section.content, c.regular, size, CONTENT_W).forEach { line ->
            c.ensureRoom(13f)
            c.drawText(line, MARGIN_X, c.y - 9f, style)
            c.y -= 13f
        }
        c.y -= 6f
    }

    private fun drawTableSection(c: PdfCanvas, table: PdfSection.Table) {
        table.title?.takeIf { it.isNotBlank() }?.let { drawSectionTitle(c, it) }
        if (table.rows.isEmpty()) {
            val empty = table.emptyText?.takeIf { it.isNotBlank() } ?: return
            drawTextSection(c, PdfSection.Text(empty, muted = true))
            return
        }
        val colWidths = resolveColumnWidths(table.weights, table.headers.size)
        val alignments = table.alignments
        val cellStyle = TextStyle(c.regular, 8f, ink)
        drawTableHeader(c, table.headers, colWidths, alignments)
        table.rows.forEachIndexed { idx, row ->
            val wrapped = row.mapIndexed { col, cell ->
                val w = (colWidths.getOrElse(col) { 60f } - CELL_PAD_X * 2f).coerceAtLeast(10f)
                wrapText(cell, c.regular, 8f, w)
            }
            val maxLines = wrapped.maxOfOrNull { it.size } ?: 1
            val rowH = maxLines * 10.5f + CELL_PAD_Y * 2f
            if (c.y - rowH < MARGIN_BOTTOM) {
                c.newPage()
                drawTableHeader(c, table.headers, colWidths, alignments)
            }
            val topY = c.y
            if (idx % 2 == 1) {
                c.fillRect(PdfRect(MARGIN_X, topY - rowH, CONTENT_W, rowH), stripeBg)
            }
            var x = MARGIN_X
            wrapped.forEachIndexed { col, lines ->
                val w = colWidths.getOrElse(col) { 60f }
                val align = alignments.getOrElse(col) { PdfAlign.LEFT }
                lines.forEachIndexed { lineIdx, line ->
                    val baseline = topY - CELL_PAD_Y - 7.5f - lineIdx * 10.5f
                    val box = TextBox(x + CELL_PAD_X, w - CELL_PAD_X * 2f, baseline, align)
                    c.drawAligned(line, box, cellStyle)
                }
                x += w
            }
            c.hLine(MARGIN_X, MARGIN_X + CONTENT_W, topY - rowH, borderColor, 0.35f)
            c.y = topY - rowH
        }
        c.y -= 10f
    }

    private fun drawTableHeader(
        c: PdfCanvas,
        headers: List<String>,
        colWidths: List<Float>,
        alignments: List<PdfAlign>,
    ) {
        val wrapped = headers.mapIndexed { col, header ->
            val w = (colWidths.getOrElse(col) { 60f } - CELL_PAD_X * 2f).coerceAtLeast(10f)
            wrapText(header, c.bold, 8f, w)
        }
        val maxLines = wrapped.maxOfOrNull { it.size } ?: 1
        val headerH = maxLines * 10.5f + CELL_PAD_Y * 2f
        c.ensureRoom(headerH + 18f)
        val topY = c.y
        val headerStyle = TextStyle(c.bold, 8f, midnight)
        c.fillRect(PdfRect(MARGIN_X, topY - headerH, CONTENT_W, headerH), headerBg)
        var x = MARGIN_X
        wrapped.forEachIndexed { col, lines ->
            val w = colWidths.getOrElse(col) { 60f }
            val align = alignments.getOrElse(col) { PdfAlign.LEFT }
            lines.forEachIndexed { lineIdx, line ->
                val baseline = topY - CELL_PAD_Y - 7.5f - lineIdx * 10.5f
                val box = TextBox(x + CELL_PAD_X, w - CELL_PAD_X * 2f, baseline, align)
                c.drawAligned(line, box, headerStyle)
            }
            x += w
        }
        c.hLine(MARGIN_X, MARGIN_X + CONTENT_W, topY - headerH, midnight, 0.8f)
        c.y = topY - headerH
    }

    private fun resolveColumnWidths(weights: List<Float>, count: Int): List<Float> {
        val safe = if (weights.size == count && weights.all { it > 0f }) weights else List(count) { 1f }
        val sum = safe.sum().coerceAtLeast(1f)
        return safe.map { CONTENT_W * (it / sum) }
    }

    private fun stampFooters(doc: PDDocument, font: PDFont, footerText: String) {
        val total = doc.numberOfPages
        val cleanFooter = sanitize(footerText, font)
        for (i in 0 until total) {
            val page = doc.getPage(i)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { s ->
                val lineY = MARGIN_BOTTOM - 12f
                s.setStrokingColor(borderColor.r, borderColor.g, borderColor.b)
                s.setLineWidth(0.5f)
                s.moveTo(MARGIN_X, lineY)
                s.lineTo(MARGIN_X + CONTENT_W, lineY)
                s.stroke()

                val textY = MARGIN_BOTTOM - 23f
                s.setNonStrokingColor(muted.r, muted.g, muted.b)
                if (cleanFooter.isNotEmpty()) {
                    s.beginText()
                    s.setFont(font, 7.5f)
                    s.newLineAtOffset(MARGIN_X, textY)
                    s.showText(cleanFooter)
                    s.endText()
                }
                val pageLabel = "${i + 1} / $total"
                val w = textWidth(font, 7.5f, pageLabel)
                s.beginText()
                s.setFont(font, 7.5f)
                s.newLineAtOffset(MARGIN_X + CONTENT_W - w, textY)
                s.showText(pageLabel)
                s.endText()
            }
        }
    }

    private data class Rgb(val r: Int, val g: Int, val b: Int)
    private data class TextStyle(val font: PDFont, val size: Float, val color: Rgb)
    private data class TextBox(val x: Float, val width: Float, val baselineY: Float, val align: PdfAlign)
    private data class PdfRect(val x: Float, val bottomY: Float, val width: Float, val height: Float)

    private class PdfCanvas(
        private val doc: PDDocument,
        val regular: PDFont,
        val bold: PDFont,
    ) {
        var y: Float = PAGE_H - MARGIN_TOP
        private var stream: PDPageContentStream? = null

        init {
            newPage()
        }

        fun newPage() {
            stream?.close()
            val page = PDPage(PDRectangle(PAGE_W, PAGE_H))
            doc.addPage(page)
            stream = PDPageContentStream(doc, page)
            y = PAGE_H - MARGIN_TOP
        }

        fun ensureRoom(needed: Float) {
            if (y - needed < MARGIN_BOTTOM) newPage()
        }

        fun drawText(text: String, x: Float, baselineY: Float, style: TextStyle) {
            if (text.isEmpty()) return
            val s = requireNotNull(stream)
            s.setNonStrokingColor(style.color.r, style.color.g, style.color.b)
            s.beginText()
            s.setFont(style.font, style.size)
            s.newLineAtOffset(x, baselineY)
            s.showText(text)
            s.endText()
        }

        fun drawAligned(text: String, box: TextBox, style: TextStyle) {
            val startX = if (box.align == PdfAlign.RIGHT) {
                (box.x + box.width - textWidth(style.font, style.size, text)).coerceAtLeast(box.x)
            } else {
                box.x
            }
            drawText(text, startX, box.baselineY, style)
        }

        fun fillRect(rect: PdfRect, color: Rgb) {
            val s = requireNotNull(stream)
            s.setNonStrokingColor(color.r, color.g, color.b)
            s.addRect(rect.x, rect.bottomY, rect.width, rect.height)
            s.fill()
        }

        fun strokeRect(rect: PdfRect, color: Rgb, widthPx: Float) {
            val s = requireNotNull(stream)
            s.setStrokingColor(color.r, color.g, color.b)
            s.setLineWidth(widthPx)
            s.addRect(rect.x, rect.bottomY, rect.width, rect.height)
            s.stroke()
        }

        fun hLine(x1: Float, x2: Float, yPos: Float, color: Rgb, widthPx: Float) {
            val s = requireNotNull(stream)
            s.setStrokingColor(color.r, color.g, color.b)
            s.setLineWidth(widthPx)
            s.moveTo(x1, yPos)
            s.lineTo(x2, yPos)
            s.stroke()
        }

        fun close() {
            stream?.close()
            stream = null
        }
    }
}
