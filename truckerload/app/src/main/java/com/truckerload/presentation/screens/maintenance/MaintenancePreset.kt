package com.truckerload.presentation.screens.maintenance

import androidx.annotation.StringRes
import com.truckerload.R
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.units.DisplayUnits
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private const val OIL_MILES = 25_000.0
private const val OIL_DAYS = 180
private const val PM_MILES = 15_000.0
private const val PM_DAYS = 90
private const val TIRES_MILES = 100_000.0
private const val YEAR_DAYS = 365
private const val DPF_MILES = 300_000.0
private const val DPF_DAYS = 730

/**
 * Cascadia / DD15 starting points. Intervals are miles or days, whichever first.
 * DOT is date-only. Numbers are the Android defaults so iOS can match them.
 */
internal enum class MaintenancePreset(
    val category: String,
    @StringRes val titleRes: Int,
    val intervalMiles: Double?,
    val repeatDays: Int,
) {
    OIL("oil", R.string.maintenance_preset_oil, OIL_MILES, OIL_DAYS),
    PM("pm", R.string.maintenance_preset_pm, PM_MILES, PM_DAYS),
    TIRES("tires", R.string.maintenance_preset_tires, TIRES_MILES, YEAR_DAYS),
    AIR_DRYER("air_dryer", R.string.maintenance_preset_air_dryer, TIRES_MILES, YEAR_DAYS),
    DOT("dot", R.string.maintenance_preset_dot, null, YEAR_DAYS),
    DPF("dpf", R.string.maintenance_preset_dpf, DPF_MILES, DPF_DAYS),
    ;

    fun applyTo(draft: TaskDraft, title: String): TaskDraft {
        val due = LocalDate.now().plusDays(repeatDays.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
        return draft.copy(
            title = title,
            reminderType = MaintenanceReminderType.MILES_OR_DATE,
            intervalMiles = intervalMiles?.let { formatStoredMiles(it, DisplayUnits.isMetric) }.orEmpty(),
            repeatEveryDays = repeatDays.toString(),
            dueDate = due,
        )
    }
}
