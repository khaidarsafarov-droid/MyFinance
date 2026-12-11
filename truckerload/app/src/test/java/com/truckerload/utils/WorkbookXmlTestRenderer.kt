@file:Suppress("ktlint")

package com.truckerload.utils

import com.truckerload.domain.tax.AccountantExportSection

/**
 * Test-only SpreadsheetML 2003 rendering of [AccountantWorkbookBuilder.buildSheets], so the
 * workbook tests can assert on plain XML. Production writes the same sheets with [XlsxWriter].
 */
fun AccountantWorkbookBuilder.buildXml(input: AccountantWorkbookBuilder.Input, requested: Set<AccountantExportSection>): String =
    renderSpreadsheetMl(buildSheets(input, requested))

fun AccountantWorkbookBuilder.xmlEscape(value: String): String = XlsxWriter.escape(value)

fun renderSpreadsheetMl(sheets: List<WorkbookSheet>): String = buildString {
    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
    appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
    appendLine(TEST_STYLES)
    sheets.forEach { sheet ->
        appendLine("""  <Worksheet ss:Name="${XlsxWriter.escape(sheet.name)}">""")
        appendLine("    <Table>")
        sheet.rows.forEachIndexed { index, row ->
            val rowStyle = if (sheet.headerRow && index == 0) """ ss:StyleID="Header"""" else ""
            appendLine("      <Row$rowStyle>")
            row.forEach { cell ->
                val style = cell.styleId?.let { """ ss:StyleID="$it"""" }.orEmpty()
                appendLine("""        <Cell$style><Data ss:Type="${cell.type}">${XlsxWriter.escape(cell.value)}</Data></Cell>""")
            }
            appendLine("      </Row>")
        }
        appendLine("    </Table>")
        appendLine("  </Worksheet>")
    }
    appendLine("</Workbook>")
}

private const val TEST_STYLES = """  <Styles>
    <Style ss:ID="Header"><Font ss:Bold="1"/></Style>
    <Style ss:ID="Money">
      <NumberFormat ss:Format="#,##0.00"/>
    </Style>
    <Style ss:ID="Miles">
      <NumberFormat ss:Format="0"/>
    </Style>
    <Style ss:ID="Decimal2">
      <NumberFormat ss:Format="0.00"/>
    </Style>
    <Style ss:ID="PricePerGallon">
      <NumberFormat ss:Format="0.000"/>
    </Style>
    <Style ss:ID="Integer">
      <NumberFormat ss:Format="0"/>
    </Style>
    <Style ss:ID="Date">
      <NumberFormat ss:Format="yyyy\-mm\-dd"/>
    </Style>
  </Styles>"""
