package com.truckerload.data.repository

import androidx.room.Room
import com.truckerload.data.local.AppDatabase
import com.truckerload.data.local.entities.LoadEntity
import com.truckerload.data.local.entities.OdometerCalibrationEntity
import com.truckerload.data.local.toDomain
import com.truckerload.data.local.toEntity
import com.truckerload.domain.model.MaintenanceReminderType
import com.truckerload.domain.model.MaintenanceTask
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** "Update odometer": estimate = calibration + loads finished after it; reminders use it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MaintenanceOdometerQueryTest {

    private lateinit var db: AppDatabase
    private val zone = ZoneId.of("America/New_York")

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.getInstance(context, "maintenance-odometer-query-test")
        AppDatabase.closeCurrent()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
        AppDatabase.closeCurrent()
    }

    @Test
    fun noReadings_noEstimate() = runBlocking {
        assertNull(MaintenanceMileageQuery.odometerEstimate(db, ms("2026-12-11", 12), zone))
    }

    @Test
    fun calibration_plusLoadsFinishedAfter_drivesMileageReminder() = runBlocking {
        val task = MaintenanceTask(
            title = "Oil change",
            startDate = "2026-11-01",
            reminderType = MaintenanceReminderType.MILES,
            intervalMiles = 15_000.0,
            odometerAtStart = 400_000.0,
            createdAt = ms("2026-11-01", 9),
        )
        db.maintenanceDao().insertTask(task.toEntity())
        db.loadDao().insert(load("T-BEFORE", 800.0, "2026-12-02", ms("2026-12-04", 17)))
        db.loadDao().insert(load("T-AFTER", 1_200.0, "2026-12-06", ms("2026-12-08", 15)))
        db.maintenanceDao().upsertCalibration(OdometerCalibrationEntity(value = 413_000L, at = ms("2026-12-05", 10)))

        val now = ms("2026-12-11", 12)
        val estimate = MaintenanceMileageQuery.odometerEstimate(db, now, zone)!!
        assertEquals(414_200L, estimate.value)
        assertEquals(1, estimate.loadsCounted)

        val tasks = db.maintenanceDao().getAllTasksOnce().map { it.toDomain() }
        val progress = MaintenanceMileageQuery.progressAll(db, tasks, now, zone).single()
        assertEquals(414_200.0, progress.estimatedOdometer!!, 0.0)
        assertEquals(800.0, progress.milesRemaining!!, 0.0)
    }

    private fun ms(date: String, hour: Int) = LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun load(tripId: String, miles: Double, date: String, lastDel: Long) = LoadEntity(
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
    )
}
