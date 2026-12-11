@file:Suppress("ktlint")

package com.truckerload.presentation.screens.tax

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.truckerload.R
import com.truckerload.data.repository.DieselRepository
import com.truckerload.data.repository.LoadRepository
import com.truckerload.data.repository.MaintenanceRepository
import com.truckerload.data.repository.MiscExpenseRepository
import com.truckerload.data.repository.PaycheckRepository
import com.truckerload.data.repository.PerDiemOverrideRepository
import com.truckerload.domain.money.sum
import com.truckerload.domain.tax.AccountantExportSection
import com.truckerload.domain.tax.PerDiemCalculator
import com.truckerload.domain.tax.PerDiemDayOverrides
import com.truckerload.domain.tax.QuarterlyTaxDates
import com.truckerload.domain.tax.TaxEstimator
import com.truckerload.domain.units.DisplayUnits
import com.truckerload.utils.AccountantExportShare
import com.truckerload.utils.AccountantWorkbookBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.truckerload.utils.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.Calendar
import javax.inject.Inject

data class TaxTrackerUiState(
    val year: Int = Calendar.getInstance().get(Calendar.YEAR),
    val calendarMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1,
    val totalGrossIncome: Double = 0.0,
    /** True when at least one paycheck has no gross, so tax uses take-home (net). */
    val incomeUsesNet: Boolean = false,
    val dieselDeductions: Double = 0.0,
    val maintenanceDeductions: Double = 0.0,
    val miscDeductions: Double = 0.0,
    /** Diesel + maintenance + other expenses (per diem is shown separately). */
    val totalDeductions: Double = 0.0,
    val perDiemDays: Int = 0,
    val perDiemAmount: Double = 0.0,
    /** Unique on-duty YYYY-MM-DD dates for [year] (calendar dots), after manual edits. */
    val perDiemDates: Set<String> = emptySet(),
    val netProfit: Double = 0.0,
    val halfSeDeduction: Double = 0.0,
    val standardDeduction: Double = 0.0,
    /** IRS table year used; differs from [year] when that year's figures are not out yet. */
    val taxTableYear: Int = 0,
    val taxableIncome: Double = 0.0,
    val selfEmploymentTax: Double = 0.0,
    val federalTax: Double = 0.0,
    val totalTaxOwed: Double = 0.0,
    val daysUntilNextQuarterly: Int = 0,
    val nextQuarterlyDate: String = "",
    val reservedAmount: Double = 0.0,
    val shortfall: Double = 0.0,
    val isLoading: Boolean = false,
    val isExporting: Boolean = false,
    val errorMessage: String? = null,
    val exportMessage: String? = null,
    /** One-shot file ready to hand to the system share sheet. Cleared after it is consumed. */
    val shareReady: File? = null,
)

// Hilt-injected repositories: every tax input has its own source.
@Suppress("LongParameterList")
@HiltViewModel
class TaxTrackerViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val paycheckRepository: PaycheckRepository,
    private val dieselRepository: DieselRepository,
    private val loadRepository: LoadRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val perDiemOverrideRepository: PerDiemOverrideRepository,
    private val miscExpenseRepository: MiscExpenseRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TaxTrackerUiState())
    val uiState: StateFlow<TaxTrackerUiState> = _uiState.asStateFlow()
    private var autoPerDiemDates: Set<String> = emptySet()
    private var taxLoadJob: Job? = null
    private var taxGeneration = 0

    init {
        loadTaxData(Calendar.getInstance().get(Calendar.YEAR))
    }

    fun refresh() {
        loadTaxData(_uiState.value.year)
    }

    fun setYear(year: Int) {
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        _uiState.update {
            it.copy(
                year = year,
                calendarMonth = if (year == currentYear) {
                    now.get(Calendar.MONTH) + 1
                } else {
                    1
                },
            )
        }
        loadTaxData(year)
    }

    fun setCalendarMonth(year: Int, month: Int) {
        val today = LocalDate.now()
        val requested = LocalDate.of(year, month.coerceIn(1, 12), 1)
        val currentMonthStart = LocalDate.of(today.year, today.monthValue, 1)
        val clamped = if (requested.isAfter(currentMonthStart)) currentMonthStart else requested
        val previousYear = _uiState.value.year
        _uiState.update {
            it.copy(
                year = clamped.year,
                calendarMonth = clamped.monthValue,
            )
        }
        if (clamped.year != previousYear) {
            loadTaxData(clamped.year)
        }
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
            loadTaxData(_uiState.value.year)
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
    fun sendWorkbook(sections: Set<AccountantExportSection>) {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isExporting = true, exportMessage = null, errorMessage = null, shareReady = null)
            }
            val outcome = runCatchingCancellable { exportWorkbook(sections) }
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

    private suspend fun exportWorkbook(sections: Set<AccountantExportSection>): File? {
        val input = prepareWorkbookInput(sections)
        if (TaxExportSelection.isEmpty(input, sections)) return null
        return withContext(Dispatchers.IO) {
            AccountantExportShare.writeWorkbook(appContext, input, sections)
        }
    }

    /**
     * Loads year-scoped rows for the accountant workbook.
     * Call from a coroutine; empty selected sections still produce a Summary sheet.
     */
    suspend fun prepareWorkbookInput(sections: Set<AccountantExportSection>): AccountantWorkbookBuilder.Input {
        val year = _uiState.value.year
        val resolved = AccountantWorkbookBuilder.resolveSections(sections)
        val loads = if (AccountantExportSection.LOADS in resolved) {
            loadRepository.getLoadsByYear(year)
        } else {
            emptyList()
        }
        val diesel = if (AccountantExportSection.DIESEL in resolved) {
            dieselRepository.getDieselForYear(year)
        } else {
            emptyList()
        }
        val perDiemDates = if (AccountantExportSection.PER_DIEM in resolved) {
            val yearLoads = if (loads.isNotEmpty()) loads else loadRepository.getLoadsByYear(year)
            val auto = PerDiemCalculator.uniqueOnDutyDates(yearLoads, year)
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
        val miscExpenses = if (AccountantExportSection.MAINTENANCE in resolved) {
            TaxExportSelection.miscForYear(miscExpenseRepository.getAllOnce(), year)
        } else {
            emptyList()
        }
        return AccountantWorkbookBuilder.Input(
            year = year,
            loads = loads,
            diesel = diesel,
            perDiemDates = perDiemDates,
            maintenance = maintenance,
            grossIncome = _uiState.value.totalGrossIncome,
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
        )
    }

    fun isWorkbookEmpty(input: AccountantWorkbookBuilder.Input, sections: Set<AccountantExportSection>): Boolean =
        TaxExportSelection.isEmpty(input, sections)

    private fun loadTaxData(year: Int) {
        taxLoadJob?.cancel()
        val generation = ++taxGeneration
        taxLoadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatchingCancellable {
                val paychecks = paycheckRepository.getPaychecksForYear(year)
                val diesel = dieselRepository.getDieselForYear(year)
                val loads = loadRepository.getLoadsByYear(year)

                val incomeUsesNet = paychecks.any { paycheck ->
                    paycheck.grossAmount?.takeIf { it.isPositive() } == null
                }
                val totalGross = paychecks.map { paycheck ->
                    paycheck.grossAmount?.takeIf { it.isPositive() } ?: paycheck.netAmount
                }.sum().cents / 100.0
                val dieselDed = diesel.map { it.totalAmount }.sum().cents / 100.0
                val maintenanceDed = maintenanceRepository.getArchiveForYear(year)
                    .map { it.amount }.sum().cents / 100.0
                val yearPrefix = "%04d-".format(year)
                val miscDed = miscExpenseRepository.getAllOnce()
                    // Out-of-pocket only: pending / reimbursed are not the driver's deduction.
                    .filter { it.date.startsWith(yearPrefix) && it.isOperatingCost }
                    .map { it.amount }.sum().cents / 100.0
                val autoDates = PerDiemCalculator.uniqueOnDutyDates(loads, year)
                val perDiemDates = PerDiemDayOverrides.apply(
                    autoDates,
                    perDiemOverrideRepository.snapshotForYear(year),
                )
                val perDiemDays = perDiemDates.size
                val perDiemAmt = PerDiemCalculator.deductibleAmount(perDiemDays)
                val totalDed = dieselDed + maintenanceDed + miscDed
                val estimate = TaxEstimator.estimate(
                    year = year,
                    grossIncome = totalGross,
                    businessExpenses = totalDed,
                    perDiemDeduction = perDiemAmt,
                )
                val deadline = QuarterlyTaxDates.next(LocalDate.now())
                val due = deadline.date
                val nextDate = "Q${deadline.quarter} ${due.monthValue}/${due.dayOfMonth}/${due.year}"
                val reserved = 0.0
                val shortfall = (estimate.totalEstimatedTax - reserved).coerceAtLeast(0.0)
                if (generation != taxGeneration) return@runCatchingCancellable
                autoPerDiemDates = autoDates
                _uiState.update {
                    it.copy(
                        year = year,
                        totalGrossIncome = totalGross,
                        incomeUsesNet = incomeUsesNet,
                        dieselDeductions = dieselDed,
                        maintenanceDeductions = maintenanceDed,
                        miscDeductions = miscDed,
                        totalDeductions = totalDed,
                        perDiemDays = perDiemDays,
                        perDiemAmount = perDiemAmt,
                        perDiemDates = perDiemDates,
                        netProfit = estimate.netProfit,
                        halfSeDeduction = estimate.halfSeDeduction,
                        standardDeduction = estimate.standardDeduction,
                        taxTableYear = estimate.tableYear,
                        taxableIncome = estimate.taxableIncome,
                        selfEmploymentTax = estimate.selfEmploymentTax,
                        federalTax = estimate.federalIncomeTax,
                        totalTaxOwed = estimate.totalEstimatedTax,
                        daysUntilNextQuarterly = deadline.daysUntil,
                        nextQuarterlyDate = nextDate,
                        reservedAmount = reserved,
                        shortfall = shortfall,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { error ->
                if (generation != taxGeneration) return@onFailure
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: error.message ?: error.javaClass.simpleName,
                    )
                }
            }
        }
    }
}
