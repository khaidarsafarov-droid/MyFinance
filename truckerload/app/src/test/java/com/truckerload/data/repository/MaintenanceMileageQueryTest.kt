package com.truckerload.data.repository

import androidx.room.Room
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.entities.LoadEntity
import com.truckerload.domain.maintenance.MaintenanceMileageUseCase
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The SQL ТО sum must give the same miles and load count as the in-memory rule. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MaintenanceMileageQueryTest {

    private lateinit var db: AppDatabase
    private val zone = ZoneId.of("America/New_York")
    private val now = LocalDate.of(2026, 7, 28).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.getInstance(context, "maintenance-mileage-query-test")
        AppDatabase.closeCurrent()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        AppDatabase.closeCurrent()
    }

    @Test
    fun sqlSum_matchesInMemoryRule_onEdgeCases() = runBlocking {
        val rows = listOf(
            row("T-OLD", 5_000.0, "2026-07-20", finish = "2026-07-22"),
            row("T-FIN-24", 1_778.0, "2026-07-24", finish = "2026-07-24"),
            row("T-FIN-24-AM", 1_000.0, "2026-07-24", finish = "2026-07-24", lastDel = millis("2026-07-24", 9, 0)),
            row("T-FIN-24-PM", 1_001.0, "2026-07-24", finish = "2026-07-24", lastDel = millis("2026-07-24", 18, 0)),
            row("T-B", 1_502.4, "2026-07-28", finish = "2026-07-28"),
            row("T-HALF", 0.5, "2026-07-25"),
            row("T-TINY", 0.4, "2026-07-25"),
            row("T-ZERO", 0.0, "2026-07-25"),
            row("T-NEG", -40.0, "2026-07-25"),
            row("T-HUGE", 99_999.0, "2026-07-25"),
            row("T-FUTURE", 900.0, "2027-07-25"),
            row("T-FUTURE-FINISH", 901.0, "2026-07-27", finish = "2026-08-30"),
            row("T-PADDED", 300.0, "2026-07-01", finish = "  2026-07-26  "),
            row("T-SHORT-FINISH", 200.0, "2026-07-26", finish = "2026-07"),
            row("T-DEL-IN", 250.0, "2026-07-10", lastDel = millis("2026-07-24", 12, 0)),
            row("T-DEL-EARLY", 251.0, "2026-07-10", lastDel = millis("2026-07-24", 7, 0)),
            row("T-DEL-BEFORE", 260.0, "2026-07-26", lastDel = millis("2026-07-23", 23, 59)),
            row("T-DEL-TODAY-PAST", 270.0, "2026-07-01", lastDel = millis("2026-07-28", 9, 0)),
            row("T-DEL-TODAY-LATER", 271.0, "2026-07-01", lastDel = millis("2026-07-28", 23, 0)),
            row("T-DEL-AFTER", 280.0, "2026-07-26", lastDel = millis("2026-08-02", 0, 0)),
            row("T-DATE-25", 100.0, "2026-07-25"),
            row("T-DATE-24", 101.0, "2026-07-24"),
            row("T-BAD-DATE", 100.0, "2026-7-2"),
        )
        rows.forEach { db.loadDao().insert(it) }
        listOf(
            "2026-07-24" to millis("2026-07-24", 8, 0),
            "2026-07-24" to millis("2026-07-24", 13, 0),
            "2026-07-24" to millis("2026-07-24", 23, 59),
            "2026-07-01" to millis("2026-07-01", 6, 0),
            "2026-07-20" to millis("2026-07-25", 6, 0),
            "2026-08-10" to millis("2026-07-28", 6, 0),
        ).forEach { (startDate, createdAt) -> assertSame(rows, startDate, createdAt) }
    }

    @Test
    fun sqlSum_matchesInMemoryRule_onRandomJournal() = runBlocking {
        val random = Random(42)
        val rows = (0 until 400).map { i ->
            val day = LocalDate.of(2026, 1, 1).plusDays(random.nextLong(0, 300))
            val finish = when (random.nextInt(4)) {
                0 -> day.plusDays(random.nextLong(0, 5)).toString()
                1 -> ""
                else -> null
            }
            val lastDel = if (random.nextBoolean()) {
                day.plusDays(random.nextLong(0, 4)).atStartOfDay(zone).toInstant().toEpochMilli() +
                    random.nextLong(0, 86_400_000)
            } else {
                null
            }
            row("T-$i", random.nextDouble(-10.0, 20_000.0), day.toString(), finish, lastDel)
        }
        rows.forEach { db.loadDao().insert(it) }
        listOf("2026-01-01", "2026-03-15", "2026-06-30", "2026-07-26", "2026-09-01").forEach { startDate ->
            val created = LocalDate.parse(startDate).atTime(random.nextInt(0, 24), random.nextInt(0, 60))
                .atZone(zone).toInstant().toEpochMilli()
            assertSame(rows, startDate, created)
            // Back-dated record: created days after the service date.
            assertSame(rows, startDate, created + 3 * 86_400_000L)
        }
    }

    @Test
    fun sqlSum_screenshotScenario_isZeroThenCountsTomorrowsLoad() = runBlocking {
        val ny = ZoneId.of("America/New_York")
        fun ms(date: String, h: Int) = LocalDate.parse(date).atTime(h, 0).atZone(ny).toInstant().toEpochMilli()
        db.loadDao().insert(row("T-FINISHED-AM", 618.0, "2026-12-08", lastDel = ms("2026-12-10", 9)))
        db.loadDao().insert(row("T-TOMORROW", 388.0, "2026-12-11", lastDel = ms("2026-12-11", 18)))
        val task = MaintenanceTask(
            title = "Oil change",
            startDate = "2026-12-10",
            reminderType = MaintenanceReminderType.MILES,
            intervalMiles = 15_000.0,
            odometerAtStart = 930_293.0,
            createdAt = ms("2026-12-10", 14),
        )
        val tonight = MaintenanceMileageQuery.progress(db.loadDao(), task, ms("2026-12-10", 21), ny)
        assertEquals(0.0, tonight.milesDrivenSinceStart, 0.0)
        assertEquals(15_000.0, tonight.milesRemaining!!, 0.0)
        val tomorrow = MaintenanceMileageQuery.progress(db.loadDao(), task, ms("2026-12-11", 19), ny)
        assertEquals(388.0, tomorrow.milesDrivenSinceStart, 0.0)
        assertEquals(14_612.0, tomorrow.milesRemaining!!, 0.0)
    }

    @Test
    fun progress_dateTaskSkipsMiles() = runBlocking {
        db.loadDao().insert(row("T-1", 500.0, "2026-07-25"))
        val task = MaintenanceTask(
            title = "Inspection",
            reminderType = MaintenanceReminderType.DATE,
            startDate = "2026-07-01",
            dueDate = "2026-07-30",
        )
        val now = millis("2026-07-28", 12, 0)
        val sql = MaintenanceMileageQuery.progress(db.loadDao(), task, now, zone)
        val memory = MaintenanceMileageUseCase.progressForTask(task, emptyList(), now, zone)
        assertEquals(memory, sql)
    }

    private suspend fun assertSame(rows: List<LoadEntity>, startDate: String, createdAt: Long) {
        val inputs = rows.map {
            MaintenanceMileageUseCase.LoadInput(
                tripId = it.tripId,
                id = it.id,
                miles = it.totalMiles,
                date = it.date,
                actualFinishDate = it.actualFinishDate,
                lastDelMillis = it.lastDelMillis,
            )
        }
        val service = MaintenanceMileageUseCase.serviceMoment(startDate, createdAt, zone)
        val expected = MaintenanceMileageUseCase.calculate(0L, 0L, service, inputs, now, zone)
        val actual = MaintenanceMileageQuery.serviceMiles(db.loadDao(), service, now, zone)
        assertEquals("miles since $startDate/$createdAt", expected.milesSinceService, actual.miles)
        assertEquals("loads since $startDate/$createdAt", expected.loadCount, actual.loadCount)
    }

    private fun millis(date: String, hour: Int, minute: Int): Long =
        LocalDate.parse(date).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun row(
        tripId: String,
        miles: Double,
        date: String,
        finish: String? = null,
        lastDel: Long? = null,
    ) = LoadEntity(
        id = "id-$tripId",
        tripId = tripId,
        date = date,
        totalRate = 100_00L,
        totalMiles = miles,
        pointA = "A",
        pointB = "B",
        puCount = 1,
        delCount = 1,
        weekNumber = 1,
        year = 2026,
        rawMessage = "",
        parsedAt = 1L,
        updatedAt = 1L,
        lastDelMillis = lastDel,
        actualFinishDate = finish,
    )
}
