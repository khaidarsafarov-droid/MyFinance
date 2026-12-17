package com.truckerload.domain.importing

import com.truckerload.domain.parser.ParseInputSanitizer
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.w3c.dom.Text
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.StringReader
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

/**
 * Reads worksheets of an Office Open XML (.xlsx) workbook into dense tables.
 * One pass over the ZIP. Cells are read with the platform XML parser, which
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

    internal fun parseSharedStrings(xml: String): List<String> = elementsNamed(
        document(xml),
        "si",
    ).map(::sharedItemText)

    internal fun parseSheet(xml: String, sharedStrings: List<String>): List<List<String>> {
        val parsed = mutableListOf<Pair<Int, Map<Int, String>>>()
        var previousRow = 0
        elementsNamed(document(xml), "row").forEach { row ->
            val number = row.attr("r").toIntOrNull() ?: (previousRow + 1)
            previousRow = number
            val cells = rowCells(row, sharedStrings)
            if (cells.isNotEmpty()) parsed += number to cells
        }
        if (parsed.isEmpty()) return emptyList()
        val maxCol = parsed.maxOf { it.second.keys.maxOrNull() ?: 0 }
        return parsed.sortedBy { it.first }.map { (_, cells) ->
            (0..maxCol).map { col -> cells[col].orEmpty() }
        }
    }

    internal fun columnIndex(letters: String): Int {
        var index = 0
        for (ch in letters.uppercase()) {
            index = index * ALPHABET + (ch.code - 'A'.code + 1)
        }
        return index - 1
    }

    private fun rowCells(row: Element, sharedStrings: List<String>): Map<Int, String> {
        val cells = mutableMapOf<Int, String>()
        var nextColumn = 0
        elementsNamed(row, "c").forEach { cell ->
            val letters = cell.attr("r").takeWhile { it.isLetter() }
            val column = if (letters.isEmpty()) nextColumn else columnIndex(letters)
            val text = cellText(cell, sharedStrings)
            if (text.isNotEmpty()) cells[column] = text
            nextColumn = column + 1
        }
        return cells
    }

    private fun cellText(cell: Element, sharedStrings: List<String>): String {
        val type = cell.attr("t").ifEmpty { null }
        val raw = if (type == "inlineStr") visibleText(cell) else childText(cell, "v")
        val value = if (type == "s") sharedStrings.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else raw
        return value.trim()
    }

    private fun sharedItemText(item: Element): String = visibleText(item).trim()

    private fun childText(element: Element, local: String): String =
        elementsNamed(element, local).firstOrNull()?.let(::visibleText).orEmpty()

    private fun visibleText(node: Node): String = buildString { appendVisible(node) }

    private fun StringBuilder.appendVisible(node: Node) {
        val children = node.childNodes
        for (index in 0 until children.length) {
            when (val child = children.item(index)) {
                is Text -> append(child.data)
                is Element -> if (child.localName != "rPh") appendVisible(child)
            }
        }
    }

    private fun elementsNamed(root: Node, local: String): List<Element> {
        val found = mutableListOf<Element>()
        val nodes = if (root is Element) {
            root.getElementsByTagNameNS("*", local)
        } else {
            (root as Document).getElementsByTagNameNS("*", local)
        }
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            if (node is Element) found += node
        }
        return found
    }

    private fun document(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        enableFeature(factory, XMLConstants.FEATURE_SECURE_PROCESSING, true)
        enableFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true)
        enableFeature(factory, "http://xml.org/sax/features/external-general-entities", false)
        enableFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false)
        return try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(bindPrefixes(xml))))
        } catch (error: SAXException) {
            unreadable(error)
        } catch (error: IOException) {
            unreadable(error)
        } catch (error: ParserConfigurationException) {
            unreadable(error)
        }
    }

    private fun unreadable(error: Exception): Nothing = throw IllegalStateException("unreadable_sheet", error)

    private fun enableFeature(factory: DocumentBuilderFactory, name: String, enabled: Boolean) {
        try {
            factory.setFeature(name, enabled)
        } catch (ignored: ParserConfigurationException) {
            // Some Android XML parsers do not implement every SAX feature.
        }
    }

    /** Declares unbound prefixes such as `x:c` so a strict parser can read spreadsheet XML. */
    private fun bindPrefixes(xml: String): String {
        val match = FIRST_TAG.find(xml)
        val rootEnd = match?.let { xml.indexOf('>', startIndex = it.range.first) } ?: -1
        if (match == null || rootEnd < 0) return xml
        val rootTag = xml.substring(match.range.first, rootEnd + 1)
        val declared = XMLNS_DECL.findAll(rootTag).map { it.groupValues[1] }.toSet()
        val unbound = TAG_PREFIX.findAll(xml).map { it.groupValues[1] }.toSet() - declared
        val decls = unbound.joinToString(" ") { """xmlns:$it="urn:xlsx:$it"""" }
        return if (decls.isEmpty()) xml else xml.replaceRange(match.range, "<${match.groupValues[1]} $decls")
    }

    private fun Element.attr(local: String): String = getAttribute(local)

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

    private val TAG_PREFIX = Regex("""</?([A-Za-z_][\w.-]*):""")
    private val FIRST_TAG = Regex("""<(?![!?])([A-Za-z_][\w.-]*(?::[A-Za-z_][\w.-]*)?)""")
    private val XMLNS_DECL = Regex("""\bxmlns:([A-Za-z_][\w.-]*)\s*=""")
}
