package com.truckerload.utils.pdf

import java.io.File

/** Horizontal alignment inside a PDF table cell. */
enum class PdfAlign {
    LEFT,
    RIGHT,
}

/** Label/value metadata or summary row. */
data class PdfMetaRow(
    val label: String,
    val value: String,
)

/** Highlighted KPI card shown in a horizontal strip below the letterhead. */
data class PdfKpi(
    val label: String,
    val value: String,
)

/** Payload for opening PdfSharePreviewSheet before invoking the system share sheet. */
data class PdfPreviewRequest(
    val file: File,
    val title: String,
    val subject: String = title,
    val body: String = "",
    val chooserTitle: String = "",
)

/** Declarative document block rendered in order by [PdfBoxEngine]. */
sealed interface PdfSection {
    data class KeyValue(
        val title: String? = null,
        val rows: List<PdfMetaRow>,
    ) : PdfSection

    data class Table(
        val title: String? = null,
        val headers: List<String>,
        val weights: List<Float>,
        val alignments: List<PdfAlign> = List(headers.size) { PdfAlign.LEFT },
        val rows: List<List<String>>,
        val emptyText: String? = null,
    ) : PdfSection

    data class Text(
        val content: String,
        val muted: Boolean = false,
    ) : PdfSection
}

/** Platform-agnostic declarative specification for a TruckoRig PDF report. */
data class PdfReportSpec(
    val title: String,
    val subtitle: String? = null,
    val generatedAt: String? = null,
    val metadata: List<PdfMetaRow> = emptyList(),
    val kpiCards: List<PdfKpi> = emptyList(),
    val sections: List<PdfSection> = emptyList(),
    val footer: String = "Stored only on this device until you share it.",
)
