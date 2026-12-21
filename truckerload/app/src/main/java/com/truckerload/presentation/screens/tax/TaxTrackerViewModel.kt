@file:Suppress("ktlint")

package com.truckerload.presentation.screens.tax

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.repository.FinanceRecordsRepository
import com.truckerload.data.repository.FinanceSnapshot
import com.truckerload.data.repository.MiscExpenseRepository
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.data.repository.PerDiemOverrideRepository
import com.truckerload.data.repository.TaxRepository
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.domain.tax.DriverType
import com.truckerload.domain.tax.FilingStatus
import com.truckerload.domain.tax.PerDiemCalculator
import com.truckerload.domain.tax.PerDiemDayOverrides
import com.truckerload.domain.tax.QuarterlyMode
import com.truckerload.domain.tax.QuarterlyPlan
import com.truckerload.domain.tax.QuarterlyTaxDates
import com.truckerload.domain.tax.TaxDeductions
import com.truckerload.domain.tax.TaxEngine
import com.truckerload.domain.tax.TaxIncome
import com.truckerload.domain.tax.TaxIncomeRules
import com.truckerload.domain.tax.TaxInput
import com.truckerload.domain.tax.TaxPayment
import com.truckerload.domain.tax.TaxQuarterlyPlanner
import com.truckerload.domain.tax.TaxResult
import com.truckerload.domain.tax.TaxSettings
import com.truckerload.domain.tax.YearShifts
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.utils.AccountantExportFormat
import com.truckerload.utils.AccountantExportShare
import com.truckerload.utils.AccountantWorkbookBuilder
import com.truckerload.utils.runCatchingCancellable
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

data class TaxTrackerUiState(
    val year: Int = LocalDate.now().year,
    val calendarMonth: Int = LocalDate.now().monthValue,
    /** Driver type in effect (picked, or inferred when [driverTypeInferred]). */
    val driverType: DriverType = DriverType.OWNER_OPERATOR_LEASED,
    val driverTypeInferred: Boolean = true,
    val filingStatus: FilingStatus = FilingStatus.SINGLE,
    /** Net is used for a paycheck with no gross only when this is on (shown with a warning). */
    val allowNetFallback: Boolean = false,
    val income: TaxIncome = TaxIncome(0L, DriverType.OWNER_OPERATOR_LEASED),
    val deductions: TaxDeductions = TaxDeductions(0L, 0L, 0L),
    val perDiemDays: Int = 0,
    /** Deductible (80%) per diem, cents, each day at its own IRS rate. */
    val perDiemCents: Long = 0L,
    /** On-duty YYYY-MM-DD dates for [year] (calendar dots), after manual edits. */
    val perDiemDates: Set<String> = emptySet(),
    val result: TaxResult? = null,
    val settings: TaxSettings = TaxSettings(),
    val plan: QuarterlyPlan? = null,
    /** Payments recorded for [year]. */
    val payments: List<TaxPayment> = emptyList(),
    /** Paychecks counted in a different year here (cash basis) than on Salary. */
    val yearShifts: YearShifts = YearShifts(0, 0L, 0, 0L),
    /** Days added by hand on the per-diem calendar (export source "Manual"). */
    val manualPerDiemDates: Set<String> = emptySet(),
    val daysUntilNextQuarterly: Int = 0,
    val nextQuarterlyDate: String = "",
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val errorMessage: String? = null,
    val exportMessage: String? = null,
    /** One-shot file ready to hand to the system share sheet. Cleared after it is consumed. */
    val shareReady: File? = null,
) {
    val summaryOnly: Boolean get() = driverType == DriverType.COMPANY_W2
}

// Hilt-injected repositories: every tax input has its own source.
@Suppress("LongParameterList")
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class TaxTrackerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val financeRecordsRepository: FinanceRecordsRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val perDiemOverrideRepository: PerDiemOverrideRepository,
    private val miscExpenseRepository: MiscExpenseRepository,
    private val taxRepository: TaxRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaxTrackerUiState())
    val uiState: StateFlow<TaxTrackerUiState> = _uiState.asStateFlow()
    private val yearFlow = MutableStateFlow(LocalDate.now().year)
    private val overridesVersion = MutableStateFlow(0)
    private var autoPerDiemDates: Set<String> = emptySet()

    init {
        viewModelScope.launch {
            combine(
                financeRecordsRepository.observeWithLoads(),
                yearFlow,
                taxRepository.observeSettings(),
                taxRepository.observePayments(),
                overridesVersion,
            ) { snapshot, year, settings, payments, _ -> Inputs(snapshot, year, settings, payments) }
                .mapLatest(::compute)
                .catch { error ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = error.localizedMessage ?: error.javaClass.simpleName)
                    }
                }
                .collect { computed ->
                    autoPerDiemDates = computed.autoDates
                    _uiState.update { computed.apply(it) }
                }
        }
    }

    /** Live Room flow: pull-to-refresh only re-reads per-diem overrides. */
    fun refresh() {
        overridesVersion.update { it + 1 }
    }

    fun setYear(year: Int) {
        val today = LocalDate.now()
        _uiState.update {
            it.copy(year = year, calendarMonth = if (year == today.year) today.monthValue else 1, isLoading = true)
        }
        yearFlow.value = year
    }

    fun setCalendarMonth(year: Int, month: Int) {
        val today = LocalDate.now()
        val requested = LocalDate.of(year, month.coerceIn(1, 12), 1)
        val currentMonthStart = LocalDate.of(today.year, today.monthValue, 1)
        val clamped = if (requested.isAfter(currentMonthStart)) currentMonthStart else requested
        _uiState.update { it.copy(year = clamped.year, calendarMonth = clamped.monthValue) }
        yearFlow.value = clamped.year
    }

    fun setDriverType(type: DriverType) = updateSettings { it.copy(driverType = type) }

    fun setFilingStatus(status: FilingStatus) = updateSettings { it.copy(filingStatus = status) }

    fun setAllowNetFallback(allow: Boolean) = updateSettings { it.copy(allowNetFallback = allow) }

    fun setQuarterlyMode(mode: QuarterlyMode) = updateSettings { it.copy(quarterlyMode = mode) }

    /** Prior-year total tax for [taxYear]'s safe harbor; stored under taxYear − 1. Null clears it. */
    fun setPriorYear(taxYear: Int, taxCents: Long?, highAgi: Boolean) = updateSettings { s ->
        val year = taxYear - 1
        val taxes = s.priorYearTaxCentsByYear
        s.copy(
            priorYearTaxCentsByYear = if (taxCents == null) taxes - year else taxes + (year to taxCents),
            priorYearHighAgiByYear = s.priorYearHighAgiByYear + (year to highAgi),
        )
    }

    fun recordPayment(quarter: Int, amountCents: Long, paidDate: LocalDate, note: String) {
        if (quarter !in 1..4 || amountCents <= 0L) return
        val year = _uiState.value.year
        viewModelScope.launch {
            taxRepository.savePayment(TaxPayment("", year, quarter, amountCents, paidDate.toString(), note.trim()))
        }
    }

    fun deletePayment(id: String) {
        viewModelScope.launch { taxRepository.deletePayment(id) }
    }

    private fun updateSettings(transform: (TaxSettings) -> TaxSettings) {
        viewModelScope.launch { taxRepository.updateSettings(transform) }
    }

    fun togglePerDiemDate(isoDate: String) {
        isoDate.takeIf { it.length == 10 && it[4] == '-' && it[7] == '-' }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.takeUnless { it.isAfter(LocalDate.now()) }
            ?: return
        viewModelScope.launch {
            val mutation = PerDiemDayOverrides.mutationForToggle(
                isoDate = isoDate,
                autoDates = autoPerDiemDates,
                effectiveDates = _uiState.value.perDiemDates,
            )
            perDiemOverrideRepository.applyMutation(isoDate, mutation)
            overridesVersion.update { it + 1 }
        }
    }

    private class Computed(
        val autoDates: Set<String>,
        val apply: (TaxTrackerUiState) -> TaxTrackerUiState,
    )

    private class Inputs(
        val snapshot: FinanceSnapshot,
        val year: Int,
        val settings: TaxSettings,
        val payments: List<TaxPayment>,
    )

    @Suppress("LongMethod")
    private suspend fun compute(inputs: Inputs): Computed {
        val snapshot = inputs.snapshot
        val year = inputs.year
        val profile = inputs.settings
        val records = snapshot.records
        val driverType = profile.driverType
            ?: DriverType.inferred(records.loads.isNotEmpty(), records.paychecks.isNotEmpty())
        val strict = TaxIncomeRules.income(records, year, driverType, allowNetFallback = false)
        val allowFallback = profile.allowNetFallback ?: (strict.missingGrossCount > 0)
        val income = TaxIncomeRules.income(records, year, driverType, allowFallback)
        val deductions = TaxIncomeRules.deductions(records, year)
        val today = LocalDate.now()
        val autoDates = PerDiemCalculator.uniqueOnDutyDates(snapshot.loads, year, today)
        val overrides = perDiemOverrideRepository.snapshotForYear(year)
        val perDiemDates = PerDiemDayOverrides.apply(autoDates, overrides)
        val perDiem = PerDiemCalculator.totals(perDiemDates)
        val result = TaxEngine.estimate(
            TaxInput(
                year = year,
                filingStatus = profile.filingStatus,
                driverType = driverType,
                incomeCents = income.incomeCents,
                fuelCents = deductions.fuelCents,
                maintenanceCents = deductions.maintenanceCents,
                otherExpensesCents = deductions.otherExpensesCents,
                perDiemCents = perDiem.deductibleCents,
            ),
        )
        val payments = inputs.payments.filter { it.taxYear == year }
        val plan = TaxQuarterlyPlanner.plan(
            taxYear = year,
            mode = profile.quarterlyMode,
            ytdTaxCents = result.totalEstimatedTaxCents,
            priorYearTaxCents = profile.priorYearTaxFor(year),
            priorYearHighAgi = profile.priorYearHighAgiFor(year),
            payments = payments,
            today = today,
        ).takeUnless { result.summaryOnly }
        val shifts = TaxIncomeRules.yearShifts(records, year)
        val deadline = QuarterlyTaxDates.next(today)
        val due = deadline.date
        val nextDate = "Q${deadline.quarter} ${due.monthValue}/${due.dayOfMonth}/${due.year}"
        return Computed(autoDates) { state ->
            if (state.year != year) {
                state
            } else {
                state.copy(
                    driverType = driverType,
                    driverTypeInferred = profile.driverType == null,
                    filingStatus = profile.filingStatus,
                    allowNetFallback = allowFallback,
                    income = income,
                    deductions = deductions,
                    perDiemDays = perDiem.days,
                    perDiemCents = perDiem.deductibleCents,
                    perDiemDates = perDiemDates,
                    result = result,
                    settings = profile,
                    plan = plan,
                    payments = payments,
                    yearShifts = shifts,
                    manualPerDiemDates = overrides.included.filterTo(HashSet()) { it !in autoDates },
                    daysUntilNextQuarterly = deadline.daysUntil,
                    nextQuarterlyDate = nextDate,
                    isLoading = false,
                    errorMessage = null,
                )
            }
        }
    }

    fun clearExportMessage() {
        _uiState.update { it.copy(exportMessage = null) }
    }

    fun setExporting(exporting: Boolean, message: String? = null) {
        _uiState.update {
            it.copy(isExporting = exporting, exportMessage = message, errorMessage = null)
        }
    }

    /**
     * Builds the workbook on a coroutine that survives rotation, then emits [TaxTrackerUiState.shareReady] once.
     */
    fun sendWorkbook(
        sections: Set<AccountantExportSection>,
        format: AccountantExportFormat = AccountantExportFormat.EXCEL,
    ) {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isExporting = true, exportMessage = null, errorMessage = null, shareReady = null)
            }
            val outcome = runCatchingCancellable { exportWorkbook(sections, format) }
            if (!isActive) {
                _uiState.update { it.copy(isExporting = false) }
                return@launch
            }
            outcome.onSuccess { file ->
                if (file == null) {
                    setExporting(false, appContext.getString(R.string.tax_send_empty))
                } else {
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            shareReady = file,
                            exportMessage = appContext.getString(R.string.tax_export_success, file.name),
                        )
                    }
                }
            }.onFailure { err ->
                setExporting(
                    false,
                    appContext.getString(
                        R.string.tax_export_error,
                        err.message ?: err.javaClass.simpleName,
                    ),
                )
            }
        }
    }

    fun consumeShareReady() {
        _uiState.update { it.copy(shareReady = null) }
    }

    private suspend fun exportWorkbook(
        sections: Set<AccountantExportSection>,
        format: AccountantExportFormat,
    ): File? {
        val input = prepareWorkbookInput(sections)
        if (TaxExportSelection.isEmpty(input, sections)) return null
        return withContext(Dispatchers.IO) {
            when (format) {
                AccountantExportFormat.EXCEL -> AccountantExportShare.writeWorkbook(appContext, input, sections)
                AccountantExportFormat.PDF -> AccountantExportShare.writePdf(appContext, input, sections)
            }
        }
    }

    /**
     * Loads year-scoped rows for the accountant workbook.
     * Call from a coroutine; empty selected sections still produce a Summary sheet.
     */
    @Suppress("LongMethod")
    suspend fun prepareWorkbookInput(sections: Set<AccountantExportSection>): AccountantWorkbookBuilder.Input {
        val year = _uiState.value.year
        val resolved = AccountantWorkbookBuilder.resolveSections(sections)
        val prefix = "%04d-".format(year)
        val snapshot = financeRecordsRepository.observeWithLoads().first()
        // Same business dates as the estimate: loads by delivery date, diesel by fill date.
        val loadIds = snapshot.records.loads.filter { it.businessDate.startsWith(prefix) }.mapTo(HashSet()) { it.id }
        val loads = if (AccountantExportSection.LOADS in resolved) {
            snapshot.loads.filter { it.id in loadIds }
        } else {
            emptyList()
        }
        val diesel = if (AccountantExportSection.DIESEL in resolved) {
            financeRecordsRepository.dieselForBusinessYear(year)
        } else {
            emptyList()
        }
        val perDiemDates = if (AccountantExportSection.PER_DIEM in resolved) {
            val auto = PerDiemCalculator.uniqueOnDutyDates(snapshot.loads, year, LocalDate.now())
            val overrides = perDiemOverrideRepository.snapshotForYear(year)
            PerDiemDayOverrides.apply(auto, overrides)
        } else {
            emptySet()
        }
        val maintenance = if (AccountantExportSection.MAINTENANCE in resolved) {
            maintenanceRepository.getArchiveForYear(year)
        } else {
            emptyList()
        }
        val metric = DisplayUnits.isMetric
        val miscExpenses = if (AccountantExportSection.OTHER_EXPENSES in resolved) {
            TaxExportSelection.miscForYear(miscExpenseRepository.getAllOnce(), year)
        } else {
            emptyList()
        }
        val state = _uiState.value
        return AccountantWorkbookBuilder.Input(
            year = year,
            loads = loads,
            diesel = diesel,
            perDiemDates = perDiemDates,
            maintenance = maintenance,
            grossIncome = _uiState.value.income.incomeCents / CENTS_PER_DOLLAR,
            metric = metric,
            distanceHeader = appContext.getString(
                if (metric) R.string.workbook_col_distance_km else R.string.workbook_col_distance,
            ),
            volumeHeader = appContext.getString(
                if (metric) R.string.workbook_col_volume_km else R.string.workbook_col_volume,
            ),
            priceHeader = appContext.getString(
                if (metric) R.string.workbook_col_price_km else R.string.workbook_col_price,
            ),
            discountHeader = appContext.getString(
                if (metric) R.string.workbook_col_discount_km else R.string.workbook_col_discount,
            ),
            miscExpenses = miscExpenses,
            paychecks = TaxExportSelection.paycheckRows(snapshot.records.paychecks, year),
            manualPerDiemDates = state.manualPerDiemDates intersect perDiemDates,
            payments = state.payments.map {
                AccountantWorkbookBuilder.PaymentRow(it.quarter, it.paidDate, it.amountCents, it.confirmationNote)
            },
            estimatedTaxCents = state.result?.takeUnless { it.summaryOnly }?.totalEstimatedTaxCents,
            reconciliationNote = TaxExportSelection.reconciliationNote(appContext, state.yearShifts, year),
        )
    }

    fun isWorkbookEmpty(input: AccountantWorkbookBuilder.Input, sections: Set<AccountantExportSection>): Boolean =
        TaxExportSelection.isEmpty(input, sections)

    private companion object {
        const val CENTS_PER_DOLLAR = 100.0
    }
}
