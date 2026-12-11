package com.truckerload.utils

/**
 * One spreadsheet cell. [type] is [TYPE_STRING], [TYPE_NUMBER] (dot decimal, no grouping)
 * or [TYPE_DATE] (`yyyy-MM-ddT00:00:00.000`). [styleId] names a number format in [XlsxWriter].
 */
data class WorkbookCell(val value: String, val type: String = TYPE_STRING, val styleId: String? = null) {
    companion object {
        const val TYPE_STRING = "String"
        const val TYPE_NUMBER = "Number"
        const val TYPE_DATE = "DateTime"
    }
}

/** One worksheet; when [headerRow] is true the first row is bold with a fill. */
data class WorkbookSheet(val name: String, val rows: List<List<WorkbookCell>>, val headerRow: Boolean)
