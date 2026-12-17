package com.truckerload.domain.importing

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxWorkbookReaderTest {

    @Test
    fun readAllSheets_handlesAlreadyDeclaredPrefixesWithoutDuplicateXmlns() {
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <x:worksheet xmlns:x="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006">
              <x:sheetData>
                <x:row r="1">
                  <x:c r="A1" t="inlineStr"><x:is><x:t>Date</x:t></x:is></x:c>
                  <x:c r="B1" t="inlineStr"><x:is><x:t>Amount</x:t></x:is></x:c>
                </x:row>
                <x:row r="2">
                  <x:c r="A2" t="inlineStr"><x:is><x:t>2026-08-18</x:t></x:is></x:c>
                  <x:c r="B2"><x:v>150.25</x:v></x:c>
                </x:row>
              </x:sheetData>
              <mc:AlternateContent/>
            </x:worksheet>
        """.trimIndent()
        val bytes = zipEntries("xl/worksheets/sheet1.xml" to sheetXml)

        val sheets = XlsxWorkbookReader.readAllSheets(bytes)

        assertEquals(1, sheets.size)
        assertEquals(listOf("Date", "Amount"), sheets[0][0])
        assertEquals(listOf("2026-08-18", "150.25"), sheets[0][1])
    }

    private fun zipEntries(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
