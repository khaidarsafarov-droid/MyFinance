package com.truckerload.utils

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.truckerload.domain.maintenance.MaintenanceVisit
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Letter-size list of the visits currently on screen. Cyrillic uses Liberation Sans.
 */
object MaintenanceHistoryPdf {

    private const val MARGIN = 48f
    private const val TITLE_SIZE = 16f
    private const val BODY_SIZE = 10f
    private const val LINE = 14f
    private const val PAGE_TAIL_LINES = 3f
    private const val INK_R = 0.13f
    private const val INK_G = 0.13f
    private const val INK_B = 0.32f

    fun render(title: String, visits: List<MaintenanceVisit>, regular: ByteArray, bold: ByteArray): ByteArray {
        PDDocument().use { doc ->
            val body = PDType0Font.load(doc, ByteArrayInputStream(regular), true)
            val strong = PDType0Font.load(doc, ByteArrayInputStream(bold), true)
            val page = PDPage(PDRectangle.LETTER)
            doc.addPage(page)
            var stream = PDPageContentStream(doc, page)
            var y = page.mediaBox.height - MARGIN
            stream.setNonStrokingColor(INK_R, INK_G, INK_B)
            stream.beginText()
            stream.setFont(strong, TITLE_SIZE)
            stream.newLineAtOffset(MARGIN, y)
            stream.showText(safe(title, strong))
            stream.endText()
            y -= LINE * 2
            if (visits.isEmpty()) {
                stream.beginText()
                stream.setFont(body, BODY_SIZE)
                stream.newLineAtOffset(MARGIN, y)
                stream.showText(safe("—", body))
                stream.endText()
            }
            visits.forEach { visit ->
                if (y < MARGIN + LINE * PAGE_TAIL_LINES) {
                    stream.close()
                    val next = PDPage(PDRectangle.LETTER)
                    doc.addPage(next)
                    stream = PDPageContentStream(doc, next)
                    y = next.mediaBox.height - MARGIN
                    stream.setNonStrokingColor(INK_R, INK_G, INK_B)
                }
                val notes = visit.lines.firstOrNull { !it.notes.isNullOrBlank() }?.notes.orEmpty()
                val category = visit.lines.firstOrNull { !it.category.isNullOrBlank() }?.category.orEmpty()
                val amount = String.format(Locale.US, "$%.2f", visit.total)
                val head = listOf(visit.serviceDate, visit.shopName, category, amount)
                    .filter { it.isNotBlank() }
                    .joinToString("  ·  ")
                stream.beginText()
                stream.setFont(strong, BODY_SIZE)
                stream.newLineAtOffset(MARGIN, y)
                stream.showText(safe(head, strong))
                stream.endText()
                y -= LINE
                if (notes.isNotBlank()) {
                    stream.beginText()
                    stream.setFont(body, BODY_SIZE)
                    stream.newLineAtOffset(MARGIN, y)
                    stream.showText(safe(notes, body))
                    stream.endText()
                    y -= LINE
                }
                y -= LINE / 2
            }
            stream.close()
            val out = ByteArrayOutputStream()
            doc.save(out)
            return out.toByteArray()
        }
    }

    private fun safe(text: String, font: PDType0Font): String =
        text.map { ch -> if (font.hasGlyph(ch.code)) ch else ' ' }
            .joinToString("")
            .ifBlank { " " }
}
