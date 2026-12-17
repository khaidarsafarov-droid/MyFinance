package com.truckerload.data.repository

import androidx.room.withTransaction
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map as mapPaging
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.DeletedLoadLedger
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.data.local.entities.LoadDateSpan
import com.truckerload.data.local.entities.analytics.WeeklyRevenueAgg
import com.truckerload.data.local.entities.LoadEntity
import com.truckerload.data.local.entities.LoadHistory
import com.truckerload.data.local.entities.LoadStatsAgg
import com.truckerload.data.local.entities.StopEntity
import com.truckerload.data.local.entities.WeekYieldAgg
import com.truckerload.data.local.entities.WeeklyLoadStatsAgg
import com.truckerload.domain.attach.AttachLoadSelection
import com.truckerload.domain.filter.LoadFilterUseCase
import com.truckerload.domain.goal.WeekYieldSnapshot
import com.truckerload.domain.money.Money
import com.truckerload.domain.model.Load
import com.truckerload.domain.model.Stop
import com.truckerload.domain.model.normalizeTripId
import com.truckerload.domain.parser.StopsHasher
import com.truckerload.utils.dateStringToEndOfDayMillis
import com.truckerload.utils.dateStringToStartOfDayMillis
import com.truckerload.utils.TruckingWeekTicker
import com.truckerload.utils.getCurrentWeekNumberAndYear
import com.truckerload.utils.getFirstPickUpMillis
import com.truckerload.utils.getLastDeliveryMillis
import com.truckerload.domain.goal.LoadYieldCalculator
import com.truckerload.domain.model.withRouteMetrics
import com.truckerload.utils.withReportingWeek
import com.truckerload.utils.FeedbackManager
import com.truckerload.utils.formatDateFromUnixSeconds
import com.truckerload.utils.LoadDateRepair
import com.truckerload.domain.parser.ParseUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class LoadRepository(
    private val db: AppDatabase,
    private val effects: JournalWriteEffects = JournalWriteEffects.Installed,
) {

    private val loadDao = db.loadDao()
    private val loadHistoryDao = db.loadHistoryDao()
    private val stopDao = db.stopDao()
    private val penaltyDao = db.penaltyDao()
    private val photoDao = db.photoDao()
    private val scanDao = db.scanDao()
    private val writeBatchDepth = AtomicInteger(0)

    fun getAllLoads(): Flow<List<Load>> =
        loadDao.getAllLoads().hydrateOnIo(stopDao, penaltyDao)

    fun watchTotalLoadStats(): Flow<LoadStatsAgg> =
        loadDao.watchTotalLoadStats().flowOn(Dispatchers.IO)

    /** Journal header totals for Home ALL filter (no full hydrate). */
    fun watchJournalTotals(selectedYear: Int?): Flow<LoadFilterUseCase.Totals> =
        if (selectedYear == null) {
            loadDao.watchTotalLoadStats().map { agg ->
                LoadFilterUseCase.Totals(
                    loadCount = agg.totalLoads,
                    totalRate = Money.fromCents(agg.totalRevenue),
                    totalMiles = agg.totalMiles,
                )
            }
        } else {
            loadDao.watchYearLoadStats(selectedYear.toString()).map { agg ->
                LoadFilterUseCase.Totals(
                    loadCount = agg.loadCount,
                    totalRate = Money.fromCents(agg.totalRevenue),
                    totalMiles = agg.totalMiles,
                )
            }
        }.flowOn(Dispatchers.IO)

    suspend fun getDistinctLoadYears(): List<Int> =
        loadDao.getDistinctLoadYears()
            .mapNotNull { it.toIntOrNull() }
            .sortedDescending()

    fun watchWeeklyLoadStats(weekNumber: Int, year: Int): Flow<WeeklyLoadStatsAgg> =
        loadDao.watchWeeklyLoadStats(weekNumber, year).flowOn(Dispatchers.IO)


    /** Count and gross of loads per reporting week. */
    fun watchWeeklyLoadTotals(): Flow<List<WeeklyRevenueAgg>> =
        loadDao.watchWeeklyRevenue().flowOn(Dispatchers.IO)

    fun watchLoadDateSpans(): Flow<List<LoadDateSpan>> =
        loadDao.watchLoadDateSpans().flowOn(Dispatchers.IO)

    fun watchDisputeLoadStats(): Flow<WeeklyLoadStatsAgg> =
        loadDao.watchDisputeLoadStats().flowOn(Dispatchers.IO)


    suspend fun getWeeklyLoadStatsOnce(weekNumber: Int, year: Int): WeeklyLoadStatsAgg =
        loadDao.getWeeklyLoadStatsOnce(weekNumber, year)

    /** Алиас для явной подписки (watch). Используй вместо разового getData(). */
    fun watchLoads(): Flow<List<Load>> = getAllLoads()

    /** SQL «двигатель эффективности» — пересчитывает неделю при смене календарной недели. */
    fun watchCurrentWeekYieldSnapshot(): Flow<WeekYieldSnapshot> =
        TruckingWeekTicker.currentWeek
            .flatMapLatest { (weekNumber, year) -> loadDao.watchWeekYieldAgg(weekNumber, year) }
            .map { it.toSnapshot() }
            .flowOn(Dispatchers.IO)

    /** SQLite weekday (Sunday = 0) → gross cents for loads whose date falls in the range. */
    suspend fun dailyGrossCentsByWeekday(minDate: String, maxDate: String): Map<Int, Long> =
        withContext(Dispatchers.IO) {
            loadDao.getDailyDistribution(minDate, maxDate)
                .associate { row -> row.dayOfWeek to row.gross }
        }

    /**
     * Photo/scan rows whose loadId no longer exists are **unlinked**, not deleted.
     * The row (GPS, date and time) and the file stay, so restoring an older backup or
     * a transient empty journal can never destroy evidence photos. The driver sees
     * them under unlinked media and can delete them on purpose.
     * Returns the number of rows that were unlinked.
     */
    suspend fun cleanupOrphanAttachments(): Int {
        val loadIds = loadDao.getAllLoadsOnce().map { it.id }.toSet()
        var unlinked = 0
        db.withTransaction {
            photoDao.getAllPhotosOnce()
                .filter { photo ->
                    val id = photo.loadId
                    !id.isNullOrBlank() && id !in loadIds
                }
                .forEach { photo ->
                    photoDao.updateLoadId(photo.id, null)
                    unlinked++
                }
            scanDao.getAllScansOnce()
                .filter { scan ->
                    val id = scan.loadId
                    !id.isNullOrBlank() && id !in loadIds
                }
                .forEach { scan ->
                    scanDao.updateLoadId(scan.id, null)
                    unlinked++
                }
        }
        return unlinked
    }

    fun watchActualDailyYield(weekNumber: Int, year: Int): Flow<Double> =
        loadDao.watchActualDailyYield(weekNumber, year).flowOn(Dispatchers.IO)

    fun getLoadsByMonth(monthPrefix: String): Flow<List<Load>> =
        loadDao.getLoadsByMonth(monthPrefix).hydrateOnIo(stopDao, penaltyDao)

    fun searchLoads(query: String): Flow<List<Load>> =
        loadDao.searchLoads(query).hydrateOnIo(stopDao, penaltyDao)

    fun getLoadsByWeek(weekNumber: Int, year: Int): Flow<List<Load>> =
        loadDao.getLoadsByWeek(weekNumber, year).hydrateOnIo(stopDao, penaltyDao)

    /** Точная дата (load_date). */
    fun getLoadsByDate(loadDate: String): Flow<List<Load>> =
        loadDao.getLoadsByDate(loadDate).hydrateOnIo(stopDao, penaltyDao)

    /** Диапазон дат (включительно). */
    fun getLoadsByDateRange(startDate: String, endDate: String): Flow<List<Load>> =
        loadDao.getLoadsByDateRange(startDate, endDate).hydrateOnIo(stopDao, penaltyDao)

    /**
     * Home day/month journals: overlap PU–DEL millis with the local day/range,
     * falling back to the `date` column when the span is not denormalized.
     */
    fun getLoadsOverlappingDay(isoDate: String): Flow<List<Load>> =
        getLoadsOverlappingRange(isoDate, isoDate)

    fun getLoadsOverlappingRange(startDate: String, endDate: String): Flow<List<Load>> {
        val startMillis = dateStringToStartOfDayMillis(startDate)
        val endMillis = dateStringToEndOfDayMillis(endDate)
        val rows = if (startMillis == null || endMillis == null) {
            loadDao.getLoadsByDateRange(startDate, endDate)
        } else {
            loadDao.getLoadsOverlappingRange(startDate, endDate, startMillis, endMillis)
        }
        return rows.hydrateOnIo(stopDao, penaltyDao)
    }

    /**
     * True Room [PagingSource] journal rows (entity → domain without stop hydrate —
     * list cards use denormalized route fields; detail screen hydrates stops).
     */
    fun pagingLoads(
        weekNumber: Int? = null,
        year: Int? = null,
        startDate: String? = null,
        endDate: String? = null,
        exactDate: String? = null,
        searchQuery: String? = null,
        disputesOnly: Boolean = false,
        journalYear: Int? = null,
    ): Flow<PagingData<Load>> {
        val trimmedSearch = searchQuery?.trim().orEmpty()
        return Pager(
            config = PagingConfig(
                pageSize = 40,
                enablePlaceholders = false,
                prefetchDistance = 20,
            ),
            pagingSourceFactory = {
                when {
                    trimmedSearch.isNotEmpty() -> loadDao.pagingSearchLoads(trimmedSearch)
                    disputesOnly -> loadDao.pagingDisputes()
                    weekNumber != null && year != null -> loadDao.pagingLoadsByWeek(weekNumber, year)
                    journalYear != null -> loadDao.pagingLoadsByYear(journalYear.toString())
                    !exactDate.isNullOrBlank() -> loadDao.pagingLoadsByDate(exactDate)
                    !startDate.isNullOrBlank() && !endDate.isNullOrBlank() ->
                        loadDao.pagingLoadsByDateRange(startDate, endDate)
                    else -> loadDao.pagingAllLoads()
                }
            },
        ).flow.map { pagingData ->
            pagingData.mapPaging { entity -> entity.toDomain() }
        }
    }

    suspend fun getLoadsByYear(year: Int): List<Load> =
        hydrateLoadEntities(loadDao.getLoadsByWeekYearOnce(year), stopDao, penaltyDao)

    suspend fun getLoadsByDateRangeOnce(startDate: String, endDate: String): List<Load> =
        getLoadsByDateRange(startDate, endDate).first()

    suspend fun getAllLoadsOnce(): List<Load> =
        hydrateLoadEntities(loadDao.getAllLoadsOnce(), stopDao, penaltyDao)

    suspend fun getLoadsForLinking(limit: Int = 50): List<Load> =
        hydrateLoadEntities(loadDao.getLoadsForLinking(limit.coerceAtLeast(1)), stopDao, penaltyDao)

    /**
     * Up to [limit] loads from the current trucking week (Sun–Sat), newest by date then
     * [Load.parsedAt]. Used by widget Camera/Scan quick pick — not global updatedAt order.
     */
    suspend fun getRecentLoadsThisWeek(limit: Int = 3): List<Load> {
        val (week, year) = getCurrentWeekNumberAndYear()
        val weekLoads = hydrateLoadEntities(loadDao.getLoadsByWeekOnce(week, year), stopDao, penaltyDao)
        return AttachLoadSelection.quickPickThisWeek(
            loads = weekLoads,
            weekNumber = week,
            year = year,
            limit = limit,
        )
    }

    suspend fun getAll(): List<Load> = getAllLoadsOnce()

    suspend fun importLoadsIfNotDuplicate(
        loads: List<Load>,
        parsedCount: Int,
    ): com.truckerload.utils.LoadImporter.ImportResult =
        importLoadsIfNotDuplicateImpl(
            loadDao = loadDao,
            runBatchWrite = ::runBatchWrite,
            insertLoad = ::insertLoad,
            loads = loads,
            parsedCount = parsedCount,
        )

    /**
     * Coalesce widget/backup side effects around a burst of writes (chat-history import).
     * Nested Room transactions join; observers emit once when the outer transaction ends.
     */
    suspend fun <T> runBatchWrite(block: suspend () -> T): T {
        writeBatchDepth.incrementAndGet()
        try {
            return db.withTransaction { block() }
        } finally {
            if (writeBatchDepth.decrementAndGet() == 0) {
                notifyWidgetDataChanged()
                scheduleAutoBackup()
            }
        }
    }

    suspend fun getLoadById(loadId: String): Load? {
        val entity = loadDao.getLoadById(loadId) ?: return null
        return entity.toDomain(stopsFor(loadId), penaltiesFor(loadId))
    }

    suspend fun getByTripId(tripId: String): Load? {
        val raw = tripId.trim()
        if (raw.isBlank()) return null
        val entity = loadDao.getByTripId(raw)
            ?: loadDao.getByTripId(normalizeTripId(raw))
            ?: return null
        return entity.toDomain(stopsFor(entity.id), penaltiesFor(entity.id))
    }

    suspend fun getByRouteAndDate(
        origin: String,
        destination: String,
        date: String,
        rate: Money,
    ): Load? {
        if (origin.isBlank() || destination.isBlank() || date.isBlank()) return null
        val entity = loadDao.getByRouteAndDate(origin, destination, date, rate.cents) ?: return null
        return entity.toDomain(stopsFor(entity.id), penaltiesFor(entity.id))
    }

    suspend fun getByStops(stops: List<Stop>, date: String): Load? {
        if (stops.isEmpty() || date.isBlank()) return null
        val targetHash = StopsHasher.calculateStopsHash(stops)
        for (entity in loadDao.getLoadsByDateOnce(date)) {
            val existingStops = stopDao.getStopsByLoadId(entity.id)
            val existingLoad = entity.toDomain(existingStops)
            if (StopsHasher.calculateStopsHash(existingLoad.stops) == targetHash) {
                return existingLoad
            }
        }
        return null
    }

    suspend fun update(load: Load) = updateLoad(load)

    suspend fun addChangeHistory(history: LoadHistory) {
        loadHistoryDao.insert(history)
    }

    suspend fun getChangeHistory(loadId: String): List<LoadHistory> =
        loadHistoryDao.getHistory(loadId)

    private suspend fun stopsFor(loadId: String) = stopDao.getStopsByLoadId(loadId)
    private suspend fun penaltiesFor(loadId: String) = penaltyDao.getPenaltiesByLoadId(loadId)

    suspend fun insertLoad(
        load: Load,
        playFeedback: Boolean = true,
        reviveDeleted: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        val parsedAt = load.parsedAt.takeIf { it >= 946_684_800_000L } ?: now
        val repaired = LoadDateRepair.repair(
            load = load.copy(parsedAt = parsedAt),
            referenceMillis = parsedAt,
        )
        val normalized = repaired.copy(tripId = normalizeTripId(repaired.tripId)).withReportingWeek().withRouteMetrics()
        val ctx = AppDatabase.hostContext()
        if (ctx != null && DeletedLoadLedger.isBlocked(ctx, normalized.id, normalized.tripId)) {
            if (!reviveDeleted) return
            DeletedLoadLedger.allowAgain(ctx, normalized.id, normalized.tripId)
        }
        db.withTransaction {
            // FIX: REPLACE on loads would orphan autogen stop/penalty rows
            stopDao.deleteByLoadId(normalized.id)
            penaltyDao.deleteByLoadId(normalized.id)
            loadDao.insert(normalized.toEntity())
            stopDao.insertAll(normalized.stops.map { it.toEntity(normalized.id) })
            penaltyDao.insertAll(normalized.penalties.map { it.toEntity(normalized.id) })
        }
        notifyWidgetDataChanged()
        scheduleAutoBackup()
        if (playFeedback) {
            FeedbackManager.onLoadAdded()
        }
    }

    /**
     * @param recomputeDerived when false, writes [load] as given. The edit screen
     * uses that so an untouched field is not reformatted by route or week math.
     */
    suspend fun updateLoad(load: Load, recomputeDerived: Boolean = true) {
        val normalized = if (recomputeDerived) {
            load.copy(tripId = normalizeTripId(load.tripId)).withReportingWeek().withRouteMetrics()
        } else {
            load
        }
        val deadheadMiles = if (recomputeDerived) {
            com.truckerload.domain.model.DeadheadMiles.normalize(normalized.deadheadMiles)
        } else {
            normalized.deadheadMiles
        }
        val updatedAt = if (recomputeDerived) System.currentTimeMillis() else normalized.updatedAt
        db.withTransaction {
            loadDao.update(
                loadId = normalized.id,
                tripId = normalized.tripId,
                loadDate = normalized.date,
                totalRate = normalized.totalRate.cents,
                totalMiles = normalized.totalMiles,
                deadheadMiles = deadheadMiles,
                pointA = normalized.pointA,
                pointB = normalized.pointB,
                puCount = normalized.puCount,
                delCount = normalized.delCount,
                weekNumber = normalized.weekNumber,
                year = normalized.year,
                rawMessage = normalized.rawMessage,
                updatedAt = updatedAt,
                firstPuMillis = getFirstPickUpMillis(normalized),
                lastDelMillis = LoadYieldCalculator.resolveFinishMillis(normalized)
                    ?: getLastDeliveryMillis(normalized),
                route = normalized.route,
                firstPuCityState = normalized.firstPuCityState,
                lastDelCityState = normalized.lastDelCityState,
                durationDays = normalized.durationDays,
                pace = normalized.pace.cents,
                stopCount = normalized.stopCount,
                isDispute = normalized.isDispute,
                disputeResponseDate = normalized.disputeResponseDate,
                disputeCompleted = normalized.disputeCompleted,
                disputeAmount = normalized.disputeAmount?.cents,
                disputeApplyToLoad = normalized.disputeApplyToLoad,
                disputeAmountApplied = normalized.disputeAmountApplied,
                actualFinishDate = normalized.actualFinishDate,
            )
            writeCancellation(normalized)
            writeBookingDetails(normalized)
            stopDao.deleteByLoadId(normalized.id)
            penaltyDao.deleteByLoadId(normalized.id)
            if (normalized.stops.isNotEmpty()) {
                stopDao.insertAll(normalized.stops.map { it.toEntity(normalized.id) })
            }
            if (normalized.penalties.isNotEmpty()) {
                penaltyDao.insertAll(normalized.penalties.map { it.toEntity(normalized.id) })
            }
        }
        notifyWidgetDataChanged()
        scheduleAutoBackup()
    }

    private suspend fun writeCancellation(load: Load) {
        with(load) { loadDao.updateCancellation(id, isCancelled, cancelledAt, originalRate?.cents, originalMiles) }
    }

    private suspend fun writeBookingDetails(load: Load) =
        with(load) { loadDao.updateBookingDetails(id, broker, pickupWindow, deliveryWindow, equipmentType?.name) }

    suspend fun deleteLoad(loadId: String) {
        val existing = runCatching { getLoadById(loadId) }.getOrNull()
        AppDatabase.hostContext()?.let { ctx ->
            DeletedLoadLedger.markDeleted(ctx, loadId, existing?.tripId)
        }
        val (photos, scans) = db.withTransaction {
            val photos = photoDao.getPhotosByLoadIdOnce(loadId)
            val scans = scanDao.getScansByLoadIdOnce(loadId)
            photoDao.deleteByLoadId(loadId)
            scanDao.deleteByLoadId(loadId)
            loadHistoryDao.deleteByLoadId(loadId)
            stopDao.deleteByLoadId(loadId)
            penaltyDao.deleteByLoadId(loadId)
            loadDao.deleteById(loadId)
            photos to scans
        }
        // Files go only after the rows are committed: a rolled-back delete must not
        // leave rows that point at files already gone.
        photos.forEach { runCatching { File(it.filePath).delete() } }
        scans.forEach { runCatching { File(it.filePath).delete() } }
        notifyWidgetDataChanged()
        scheduleAutoBackup()
    }

    suspend fun deleteAllLoads() {
        val (photos, scans) = db.withTransaction {
            val photos = photoDao.getAllPhotosOnce()
            val scans = scanDao.getAllScansOnce()
            photoDao.deleteAll()
            scanDao.deleteAll()
            loadHistoryDao.deleteAll()
            loadDao.deleteAll()
            photos to scans
        }
        photos.forEach { runCatching { File(it.filePath).delete() } }
        scans.forEach { runCatching { File(it.filePath).delete() } }
        notifyWidgetDataChanged()
    }

    suspend fun refreshReportingWeeks() {
        for (load in getAllLoadsOnce()) {
            val normalized = load.withReportingWeek()
            if (normalized.weekNumber != load.weekNumber ||
                normalized.year != load.year ||
                normalized.date != load.date
            ) {
                updateLoad(normalized)
            }
        }
    }

    /** Пересчитывает маршрут, durationDays и pace из стопов. */
    suspend fun backfillRouteMetricsFromStops() {
        for (entity in loadDao.getAllLoads().first()) {
            val stops = stopDao.getStopsByLoadId(entity.id)
            val load = entity.toDomain(stops).withReportingWeek().withRouteMetrics()
            val updated = load.toEntity()
            if (updated.durationDays != entity.durationDays ||
                updated.route != entity.route ||
                updated.pace != entity.pace ||
                updated.firstPuMillis != entity.firstPuMillis ||
                updated.lastDelMillis != entity.lastDelMillis
            ) {
                loadDao.updateEntity(updated)
            }
        }
        notifyWidgetDataChanged()
    }

    /** Заполняет firstPuMillis / lastDelMillis из стопов (после миграции БД). */
    suspend fun backfillPuDelMillisFromStops() {
        for (entity in loadDao.getAllLoads().first()) {
            if (entity.firstPuMillis != null && entity.lastDelMillis != null) continue
            val stops = stopDao.getStopsByLoadId(entity.id)
            if (stops.isEmpty()) continue
            val load = entity.toDomain(stops).withReportingWeek()
            loadDao.updateEntity(load.toEntity())
        }
    }

    suspend fun syncLoadsCdc(
        incomingLoads: List<Load>,
        messageDateSeconds: Long?,
        playFeedback: Boolean = true,
    ): SyncLoadsResult = syncLoadsCdcImpl(
        db = db,
        loadDao = loadDao,
        stopDao = stopDao,
        incomingLoads = incomingLoads,
        messageDateSeconds = messageDateSeconds,
        playFeedback = playFeedback,
        onPersisted = {
            notifyWidgetDataChanged()
            scheduleAutoBackup()
        },
    )

    private fun notifyWidgetDataChanged() {
        if (writeBatchDepth.get() > 0) return
        effects.onDataChanged()
    }

    private fun scheduleAutoBackup() {
        if (writeBatchDepth.get() > 0) return
        effects.onBackupWorthyWrite()
        effects.onMileageInputsChanged()
    }

    /**
     * Persists [LoadDateRepair] corrections so SQL week/year filters match the journal.
     * Safe to call on session start; only writes rows that actually change, in one transaction.
     */
    suspend fun repairMislabeledLoadDates(): Int = withContext(Dispatchers.IO) {
        val fixed = persistRepairedLoadDates(db)
        if (fixed > 0) {
            notifyWidgetDataChanged()
            scheduleAutoBackup()
        }
        fixed
    }

    /** Fixes inflated Relay miles (e.g. 182781 → 1827.81) for suspect rows only. */
    suspend fun repairInflatedLoadedMiles(): Int {
        val entities = loadDao.getLoadsWithSuspectInflatedMiles()
        if (entities.isEmpty()) return 0
        return runBatchWrite {
            var fixed = 0
            for (entity in entities) {
                val sanitized = ParseUtils.sanitizeLoadedMiles(entity.totalMiles, Money.fromCents(entity.totalRate))
                if (kotlin.math.abs(sanitized - entity.totalMiles) > 0.009) {
                    val stops = stopDao.getStopsByLoadId(entity.id)
                    val penalties = penaltyDao.getPenaltiesByLoadId(entity.id)
                    val load = entity.toDomain(stops, penalties).copy(totalMiles = sanitized)
                    updateLoad(load)
                    fixed++
                }
            }
            fixed
        }
    }

    /** One load, including stops and penalties, for the detail screen. */
    fun watchLoadById(loadId: String): Flow<Load?> = loadDao.watchLoadById(loadId).hydrateOneOnIo(stopDao, penaltyDao)

    private fun WeekYieldAgg.toSnapshot(): WeekYieldSnapshot =
        WeekYieldSnapshot(totalGross = Money.fromCents(totalGross), totalActiveDays = totalActiveDays)
}
