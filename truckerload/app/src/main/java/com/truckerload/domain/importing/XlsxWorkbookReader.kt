package com.truckerload.domain.importing

import android.util.Xml
import com.truckerload.domain.parser.ParseInputSanitizer
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.util.zip.ZipInputStream

/**
 * Reads worksheets of an Office Open XML (.xlsx) workbook into dense tables.
 * One pass over the ZIP. Cells are read with Android [XmlPullParser], which
 * understands namespaces, self-closing tags, and numeric character entities.
 * Classic BIFF .xls is not a ZIP and is rejected by the caller.
 */
object XlsxWorkbookReader {

    private const val MAX_ZIP_ENTRY_BYTES = 16 * 1024 * 1024
    private const val ALPHABET = 26
    private const val ZIP_SIG_0: Byte = 0x50
    private const val ZIP_SIG_1: Byte = 0x4B
    private const val MIN_ZIP_BYTES = 4

    fun readAllSheets(bytes: ByteArray): List<List<List<String>>> {
        val tooLarge = ParseInputSanitizer.rejectIfTooLarge(bytes.size)
        val notZip = bytes.size < MIN_ZIP_BYTES || bytes[0] != ZIP_SIG_0 || bytes[1] != ZIP_SIG_1
        if (tooLarge || notZip) return emptyList()
        return ParseInputSanitizer.runWithTimeout { readAllSheetsUnchecked(bytes) }.orEmpty()
    }

    private fun readAllSheetsUnchecked(bytes: ByteArray): List<List<List<String>>> {
        val packed = readWorkbookEntries(bytes)
        val shared = packed.sharedStringsXml?.let(::parseSharedStrings).orEmpty()
        return packed.sheets
            .sortedBy { sheetNumber(it.first) }
            .mapNotNull { (_, xml) -> parseSheet(xml, shared).takeIf { it.isNotEmpty() } }
    }

    /**
     * The data sheet of a multi-sheet export: the sheet whose header row recognises the most fuel
     * columns wins (help and summary sheets have few or none); ties go to the larger sheet.
     */
    fun readPrimaryTable(bytes: ByteArray): List<List<String>> = readAllSheets(bytes)
        .maxWithOrNull(compareBy({ DieselSpreadsheetParser.headerQuality(it) }, { it.size }))
        .orEmpty()

    internal fun parseSharedStrings(xml: String): List<String> = pull(xml, ::readSharedStrings)

    internal fun parseSheet(xml: String, sharedStrings: List<String>): List<List<String>> =
        pull(xml) { parser -> SheetAccumulator(sharedStrings).consume(parser).toTable() }

    internal fun columnIndex(letters: String): Int {
        var index = 0
        for (ch in letters.uppercase()) {
            index = index * ALPHABET + (ch.code - 'A'.code + 1)
        }
        return index - 1
    }

    private fun <T> pull(xml: String, read: (XmlPullParser) -> T): T = try {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))
        read(parser)
    } catch (error: XmlPullParserException) {
        throw IllegalStateException("unreadable_sheet", error)
    }

    private fun readSharedStrings(parser: XmlPullParser): List<String> {
        val items = mutableListOf<String>()
        val current = StringBuilder()
        var inItem = false
        var inText = false
        var inPhonetic = false
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.localTag()) {
                    "si" -> {
                        inItem = true
                        current.setLength(0)
                    }

                    "t" -> inText = inItem

                    "rPh" -> inPhonetic = true
                }

                XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                    if (inText && !inPhonetic) current.append(parser.text)
                }

                XmlPullParser.END_TAG -> when (parser.localTag()) {
                    "t" -> inText = false

                    "rPh" -> inPhonetic = false

                    "si" -> {
                        items += current.toString()
                        inItem = false
                    }
                }
            }
            parser.next()
        }
        return items
    }

    private class SheetAccumulator(private val sharedStrings: List<String>) {
        private val rows = mutableListOf<Pair<Int, Map<Int, String>>>()
        private var cells = mutableMapOf<Int, String>()
        private var rowNumber = 0
        private var nextColumn = 0
        private var column = 0
        private var inRow = false
        private var inCell = false
        private var inValue = false
        private var inInline = false
        private var cellType: String? = null
        private val value = StringBuilder()

        fun consume(parser: XmlPullParser): SheetAccumulator {
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> onStart(parser)
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inValue || inInline) value.append(parser.text)
                    XmlPullParser.END_TAG -> onEnd(parser)
                }
                parser.next()
            }
            return this
        }

        fun toTable(): List<List<String>> {
            if (rows.isEmpty()) return emptyList()
            val maxCol = rows.maxOf { it.second.keys.maxOrNull() ?: 0 }
            return rows.sortedBy { it.first }.map { (_, rowCells) ->
                (0..maxCol).map { col -> rowCells[col].orEmpty() }
            }
        }

        private fun onStart(parser: XmlPullParser) {
            when (parser.localTag()) {
                "row" -> startRow(parser)
                "c" -> startCell(parser)
                "v" -> if (inCell) inValue = true
                "is" -> if (inCell) inInline = true
                "t" -> if (inCell && inInline) inValue = true
            }
        }

        private fun onEnd(parser: XmlPullParser) {
            when (parser.localTag()) {
                "v", "t" -> inValue = false
                "is" -> inInline = false
                "c" -> finishCell()
                "row" -> finishRow()
            }
        }

        private fun startRow(parser: XmlPullParser) {
            inRow = true
            rowNumber = parser.attr("r")?.toIntOrNull() ?: (rowNumber + 1)
            cells = mutableMapOf()
            nextColumn = 0
        }

        private fun startCell(parser: XmlPullParser) {
            inCell = true
            cellType = parser.attr("t")
            val ref = parser.attr("r")
            column = ref?.takeWhile { it.isLetter() }?.let(::columnIndex) ?: nextColumn
            value.setLength(0)
        }

        private fun finishCell() {
            val text = cellText(value.toString().trim(), cellType)
            if (text.isNotEmpty()) cells[column] = text
            nextColumn = column + 1
            inCell = false
            inValue = false
            inInline = false
            cellType = null
        }

        private fun finishRow() {
            if (inRow && cells.isNotEmpty()) rows += rowNumber to cells.toMap()
            inRow = false
        }

        private fun cellText(raw: String, type: String?): String = when (type) {
            "s" -> sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty()
            "inlineStr" -> raw
            else -> raw
        }.trim()
    }

    private data class WorkbookEntries(val sharedStringsXml: String?, val sheets: List<Pair<String, String>>)

    private fun readWorkbookEntries(bytes: ByteArray): WorkbookEntries {
        var shared: String? = null
        val sheets = mutableListOf<Pair<String, String>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                shared = storeEntry(entry.name, zip, sheets, shared)
                entry = zip.nextEntry
            }
        }
        return WorkbookEntries(shared, sheets)
    }

    @Suppress("MaxLineLength")
    private fun storeEntry(rawName: String, zip: ZipInputStream, sheets: MutableList<Pair<String, String>>, shared: String?): String? {
        val name = rawName.removePrefix("/")
        if (name == "xl/sharedStrings.xml") {
            return readEntryCapped(zip)?.decodeToString() ?: shared
        }
        if (isWorksheet(name)) {
            val xml = readEntryCapped(zip)?.decodeToString()
            if (xml != null) sheets += name to xml
        }
        return shared
    }

    private fun isWorksheet(name: String): Boolean = name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")

    private fun readEntryCapped(zip: ZipInputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = zip.read(buffer)
            if (count <= 0) break
            total += count
            if (total > MAX_ZIP_ENTRY_BYTES) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sheetNumber(path: String): Int {
        val digits = path.substringAfterLast('/').substringAfter("sheet").substringBefore(".xml")
        return digits.toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun XmlPullParser.localTag(): String = name.substringAfter(':')

    private fun XmlPullParser.attr(local: String): String? = getAttributeValue(null, local)
}
