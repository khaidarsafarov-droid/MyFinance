package com.truckerload.utils.pdf

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.EquipmentType
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.domain.units.MeasurementUnits
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.LoadExportMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Maps all loads (Settings Export All Loads) into a multi-page [PdfReportSpec]. */
object AllLoadsPdfMapper {

    private const val CENTS = 100.0
    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun build(
        context: Context,
        loads: List<Load>,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val sorted = loads.sortedByDescending { it.date.ifBlank { "0000-00-00" } }
        val metrics = sorted.map { it.withRouteMetrics() }
        val totalGrossCents = metrics.sumOf { it.totalRate.cents }
        val totalMiles = metrics.sumOf { LoadExportMath.drivenMiles(it) }
        val avgRpm = if (totalMiles > 0.0) (totalGrossCents / CENTS) / totalMiles else 0.0
        val metric = DisplayUnits.isMetric

        val kpis = listOf(
            PdfKpi(context.getString(R.string.pdf_col_loads), metrics.size.toString()),
            PdfKpi(context.getString(R.string.pdf_col_gross), MoneyFormat.formatCurrency(totalGrossCents / CENTS, 2)),
            PdfKpi(
                context.getString(if (metric) R.string.workbook_col_distance_km else R.string.workbook_col_distance),
                MoneyFormat.formatMiles(totalMiles),
            ),
            PdfKpi(context.getString(R.string.pdf_col_rpm), MoneyFormat.formatRpm(avgRpm)),
        )

        val rows = metrics.map { m ->
            val miles = LoadExportMath.drivenMiles(m)
            val displayDist = MeasurementUnits.displayDistance(miles)
            val rpm = LoadExportMath.ratePerMile(m, miles)
            val route = listOf(m.pointA, m.pointB).filter { it.isNotBlank() }.joinToString(" -> ").ifBlank { DASH }
            listOf(
                m.date.ifBlank { DASH },
                m.tripId.ifBlank { DASH },
                route,
                equipmentLabel(m.equipmentType),
                String.format(Locale.US, "%,.0f", displayDist),
                MoneyFormat.formatCurrency(m.totalRate, 2),
                MoneyFormat.formatRpm(rpm),
                statusLabel(context, m),
            )
        }

        val table = PdfSection.Table(
            title = context.getString(R.string.pdf_all_loads_title),
            headers = listOf(
                context.getString(R.string.pdf_col_date),
                context.getString(R.string.pdf_col_trip_id),
                context.getString(R.string.pdf_col_route),
                context.getString(R.string.pdf_col_equipment),
                context.getString(if (metric) R.string.workbook_col_distance_km else R.string.workbook_col_distance),
                context.getString(R.string.pdf_col_gross),
                context.getString(R.string.pdf_col_rpm),
                context.getString(R.string.pdf_col_status),
            ),
            weights = listOf(1.15f, 1.15f, 2.3f, 1.1f, 0.9f, 1.15f, 1.05f, 1.0f),
            alignments = listOf(
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.LEFT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
                PdfAlign.RIGHT,
                PdfAlign.LEFT,
            ),
            rows = rows,
            emptyText = context.getString(R.string.no_loads_to_export),
        )

        return PdfReportSpec(
            title = context.getString(R.string.pdf_all_loads_title),
            subtitle = context.getString(R.string.pdf_all_loads_subtitle, metrics.size),
            generatedAt = generatedDate,
            kpiCards = kpis,
            sections = listOf(table),
            footer = context.getString(R.string.pdf_footer_local_only),
        )
    }

    private fun equipmentLabel(type: EquipmentType?): String = when (type) {
        EquipmentType.DRY_VAN -> "Dry Van"
        EquipmentType.REEFER -> "Reefer"
        EquipmentType.FLATBED -> "Flatbed"
        EquipmentType.POWER_ONLY -> "Power Only"
        EquipmentType.AMAZON_RELAY -> "Amazon Relay"
        EquipmentType.BOX_TRUCK -> "Box Truck"
        EquipmentType.CARGO_VAN -> "Cargo Van"
        EquipmentType.CAR_HAULER -> "Car Hauler"
        EquipmentType.OTHER -> "Other"
        null -> DASH
    }

    private fun statusLabel(context: Context, load: Load): String = when {
        load.isCancelled -> context.getString(R.string.pdf_load_status_cancelled)
        load.isActiveDispute -> context.getString(R.string.pdf_load_status_dispute)
        load.hadDispute -> context.getString(R.string.pdf_load_status_resolved)
        else -> context.getString(R.string.pdf_load_status_completed)
    }
}
