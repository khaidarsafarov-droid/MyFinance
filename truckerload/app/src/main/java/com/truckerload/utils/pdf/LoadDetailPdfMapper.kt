package com.truckerload.utils.pdf

import android.content.Context
import com.truckerload.R
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.presentation.utils.MoneyFormat
import com.truckerload.utils.LoadExportMath
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Maps a single [Load] (Load Detail screen) into a clean, always-available [PdfReportSpec]. */
object LoadDetailPdfMapper {

    private const val DASH = "—"
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun build(
        context: Context,
        rawLoad: Load,
        generatedDate: String = LocalDate.now().format(dateFmt),
    ): PdfReportSpec {
        val load = rawLoad.withRouteMetrics()
        val drivenMiles = LoadExportMath.drivenMiles(load)
        val rpm = LoadExportMath.ratePerMile(load, drivenMiles)
        val stopsCount = load.stops.size.takeIf { it > 0 } ?: (load.puCount + load.delCount)
        val tripLabel = load.tripId.ifBlank { load.id }
        val route = listOf(load.pointA, load.pointB).filter { it.isNotBlank() }.joinToString(" -> ").ifBlank { DASH }

        val rateLabel = if (load.isCancelled) {
            context.getString(R.string.pdf_load_tonu)
        } else {
            context.getString(R.string.pdf_col_gross)
        }
        val kpis = listOf(
            PdfKpi(rateLabel, MoneyFormat.formatCurrency(load.totalRate, 2)),
            PdfKpi(context.getString(R.string.pdf_col_distance), MoneyFormat.formatMiles(drivenMiles)),
            PdfKpi(context.getString(R.string.pdf_col_rpm), MoneyFormat.formatRpm(rpm)),
            PdfKpi(context.getString(R.string.pdf_col_stops), stopsCount.toString()),
        )

        val detailRows = buildList {
            add(PdfMetaRow(context.getString(R.string.pdf_col_trip_id), tripLabel))
            add(PdfMetaRow(context.getString(R.string.pdf_col_date), load.date.ifBlank { DASH }))
            add(PdfMetaRow(context.getString(R.string.pdf_col_route), route))
            load.broker?.takeIf { it.isNotBlank() }?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_load_broker), it))
            }
            load.equipmentType?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_col_equipment), it.name.replace('_', ' ')))
            }
            load.pickupDate?.takeIf { it.isNotBlank() }?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_load_pickup_date), it))
            }
            load.pickupWindow?.takeIf { it.isNotBlank() }?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_load_pickup_window), it))
            }
            load.deliveryWindow?.takeIf { it.isNotBlank() }?.let {
                add(PdfMetaRow(context.getString(R.string.pdf_load_delivery_window), it))
            }
            if (load.deadheadMiles > 0.0) {
                add(PdfMetaRow(context.getString(R.string.pdf_load_deadhead), MoneyFormat.formatMiles(load.deadheadMiles)))
            }
            if (load.isCancelled) {
                add(PdfMetaRow(context.getString(R.string.pdf_col_status), context.getString(R.string.pdf_load_status_cancelled)))
            } else if (load.isActiveDispute) {
                add(PdfMetaRow(context.getString(R.string.pdf_col_status), context.getString(R.string.pdf_load_status_dispute)))
            }
            load.disputeAmount?.let { amount ->
                add(PdfMetaRow(context.getString(R.string.pdf_load_dispute_amount), MoneyFormat.formatCurrency(amount, 2)))
            }
        }

        val sections = buildList<PdfSection> {
            add(PdfSection.KeyValue(title = context.getString(R.string.pdf_load_details_section), rows = detailRows))
            if (load.stops.isNotEmpty()) {
                add(stopsTable(context, load))
            }
            if (load.penalties.isNotEmpty()) {
                add(penaltiesTable(context, load))
            }
        }

        return PdfReportSpec(
            title = context.getString(R.string.pdf_load_detail_title, tripLabel),
            subtitle = route,
            generatedAt = generatedDate,
            kpiCards = kpis,
            sections = sections,
            footer = context.getString(R.string.pdf_footer_local_only),
        )
    }

    private fun stopsTable(context: Context, load: Load): PdfSection.Table = PdfSection.Table(
        title = context.getString(R.string.pdf_col_stops),
        headers = listOf(
            "#",
            context.getString(R.string.pdf_col_type),
            context.getString(R.string.pdf_col_time),
            context.getString(R.string.pdf_col_location),
            context.getString(R.string.pdf_col_address),
            context.getString(R.string.pdf_col_note),
        ),
        weights = listOf(0.5f, 0.8f, 1.4f, 1.5f, 2.3f, 1.7f),
        rows = load.stops.sortedBy { it.stopNumber }.map { stop ->
            val loc = listOf(stop.city, stop.state).filter { it.isNotBlank() }.joinToString(", ").ifBlank { DASH }
            val note = listOfNotNull(
                stop.puNumber?.takeIf { it.isNotBlank() }?.let { "PU# $it" },
                stop.note?.takeIf { it.isNotBlank() },
            ).joinToString(" · ").ifBlank { DASH }
            listOf(
                stop.stopNumber.toString(),
                stop.type.name,
                stop.scheduledTime.ifBlank { DASH },
                loc,
                stop.fullAddress.ifBlank { DASH },
                note,
            )
        },
    )

    private fun penaltiesTable(context: Context, load: Load): PdfSection.Table = PdfSection.Table(
        title = context.getString(R.string.load_penalties),
        headers = listOf(
            context.getString(R.string.pdf_col_description),
            context.getString(R.string.pdf_col_amount),
        ),
        weights = listOf(3.5f, 1.2f),
        alignments = listOf(PdfAlign.LEFT, PdfAlign.RIGHT),
        rows = load.penalties.map { penalty ->
            listOf(
                penalty.description.ifBlank { DASH },
                MoneyFormat.formatCurrency(penalty.amount, 2),
            )
        },
    )
}
