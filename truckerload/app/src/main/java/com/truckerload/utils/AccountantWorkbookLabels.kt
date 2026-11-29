package com.truckerload.utils

import android.content.Context
import com.truckerload.R

/** Builds workbook labels and unit headers from the current app language. */
object AccountantWorkbookLabels {

    fun from(context: Context): AccountantWorkbookBuilder.Labels {
        fun s(id: Int): String = context.getString(id)
        return AccountantWorkbookBuilder.Labels(
            summarySheet = s(R.string.workbook_sheet_summary),
            loadsSheet = s(R.string.workbook_sheet_loads),
            dieselSheet = s(R.string.workbook_sheet_diesel),
            perDiemSheet = s(R.string.workbook_sheet_per_diem),
            maintenanceSheet = s(R.string.workbook_sheet_maintenance),
            miscSheet = s(R.string.workbook_sheet_misc),
            title = s(R.string.workbook_title),
            year = s(R.string.workbook_year),
            gross = s(R.string.workbook_gross),
            loadsCount = s(R.string.workbook_loads_count),
            loadsTotal = s(R.string.workbook_loads_total),
            dieselCount = s(R.string.workbook_diesel_count),
            dieselTotal = s(R.string.workbook_diesel_total),
            perDiemDays = s(R.string.workbook_per_diem_days),
            perDiemRate = s(R.string.workbook_per_diem_rate),
            perDiemTotal = s(R.string.workbook_per_diem_total),
            perDiemFull = s(R.string.workbook_per_diem_full),
            perDiemDeductible = s(R.string.workbook_per_diem_deductible),
            maintCount = s(R.string.workbook_maint_count),
            maintTotal = s(R.string.workbook_maint_total),
            miscCount = s(R.string.workbook_misc_count),
            miscTotal = s(R.string.workbook_misc_total),
            hintLabel = s(R.string.workbook_hint_label),
            hint = s(R.string.workbook_hint),
            colDate = s(R.string.workbook_col_date),
            colTripId = s(R.string.workbook_col_trip_id),
            colRoute = s(R.string.workbook_col_route),
            colRate = s(R.string.workbook_col_rate),
            colRpm = s(R.string.workbook_col_rpm),
            colDaysOnTrip = s(R.string.workbook_col_days_on_trip),
            colWeek = s(R.string.workbook_col_week),
            colYear = s(R.string.workbook_col_year),
            colWeekStart = s(R.string.workbook_col_week_start),
            colWeekEnd = s(R.string.workbook_col_week_end),
            colAmount = s(R.string.workbook_col_amount),
            colSavings = s(R.string.workbook_col_savings),
            colLocation = s(R.string.workbook_col_location),
            colOnDutyDate = s(R.string.workbook_col_on_duty_date),
            colDeductible = s(R.string.workbook_col_deductible),
            colService = s(R.string.workbook_col_service),
            colDescription = s(R.string.workbook_col_description),
            colMaintDate = s(R.string.workbook_col_maint_date),
            total = s(R.string.workbook_total),
            totalDays = s(R.string.workbook_total_days),
        )
    }

    fun apply(context: Context, input: AccountantWorkbookBuilder.Input): AccountantWorkbookBuilder.Input {
        val metric = input.metric
        return input.copy(
            labels = from(context),
            distanceHeader = context.getString(
                if (metric) R.string.workbook_col_distance_km else R.string.workbook_col_distance,
            ),
            volumeHeader = context.getString(
                if (metric) R.string.workbook_col_volume_km else R.string.workbook_col_volume,
            ),
            priceHeader = context.getString(
                if (metric) R.string.workbook_col_price_km else R.string.workbook_col_price,
            ),
            discountHeader = context.getString(
                if (metric) R.string.workbook_col_discount_km else R.string.workbook_col_discount,
            ),
        )
    }
}
