package com.truckerload.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Backup names coordinated with iOS: odometer, category, intervalDays, snoozeMiles, odometerCalibration. */
class BackupMaintenanceRedesignTest {

    @Test
    fun roundTrip_writesIntervalDaysAndLegacyRepeat_andCalibration() {
        val original = BackupTestFixtures.sampleBackup().copy(
            maintenanceTasks = listOf(
                BackupMaintenanceTask(
                    id = 7,
                    title = "Oil change",
                    startDate = "2026-01-01",
                    reminderType = "MILES",
                    intervalMiles = 15_000.0,
                    odometerAtStart = 120_000.0,
                    intervalDays = 180,
                    repeatIntervalDays = 180,
                    snoozeMiles = 500L,
                    isCompleted = false,
                    createdAt = 1L,
                    updatedAt = 2L,
                ),
            ),
            maintenanceArchive = listOf(
                BackupMaintenanceArchive(
                    id = 3,
                    serviceName = "Speedco",
                    serviceDate = "2026-03-01",
                    description = "Oil",
                    amount = 250.5,
                    createdAt = 9L,
                    odometer = 125_000L,
                    category = "oil",
                ),
            ),
            odometerCalibration = BackupOdometerCalibration(value = 130_000L, at = 1_700_000_000_000L),
        )
        val json = BackupDataCodec.toJson(original)
        assertTrue(json.contains("\"intervalDays\":180"))
        assertTrue(json.contains("\"repeatIntervalDays\":180"))
        assertTrue(json.contains("\"snoozeMiles\":500"))
        assertTrue(json.contains("\"odometer\":125000"))
        assertTrue(json.contains("\"category\":\"oil\""))
        assertTrue(json.contains("\"odometerCalibration\""))
        val restored = BackupDataCodec.decode(json)
        assertEquals(original.maintenanceTasks, restored.maintenanceTasks)
        assertEquals(original.maintenanceArchive, restored.maintenanceArchive)
        assertEquals(original.odometerCalibration, restored.odometerCalibration)
        assertEquals(180, restored.maintenanceTasks.single().toDomain().repeatIntervalDays)
        assertEquals(500L, restored.maintenanceTasks.single().toDomain().snoozeMiles)
        assertEquals("oil", restored.maintenanceArchive.single().toDomain().category)
        assertEquals(125_000L, restored.maintenanceArchive.single().toDomain().odometer)
        assertEquals(130_000L, restored.odometerCalibration!!.toDomain()!!.value)
    }

    @Test
    fun decode_fallsBackToLegacyRepeatIntervalDays_andDefaultsCategory() {
        val json = """
            {
              "schemaVersion":2,"version":2,"exportedAt":1,"appVersion":"1",
              "loads":[],"paychecks":[],"diesel":[],
              "maintenanceTasks":[{
                "id":1,"title":"DOT","startDate":"2026-01-01","reminderType":"DATE",
                "repeatIntervalDays":365,"isCompleted":false,"createdAt":1,"updatedAt":1
              }],
              "maintenanceArchive":[{
                "id":2,"serviceName":"","serviceDate":"2026-02-01","description":"x",
                "amount":1.0,"createdAt":2
              }]
            }
        """.trimIndent()
        val data = BackupDataCodec.decode(json)
        assertEquals(365, data.maintenanceTasks.single().toDomain().repeatIntervalDays)
        assertEquals(0L, data.maintenanceTasks.single().toDomain().snoozeMiles)
        assertEquals("other", data.maintenanceArchive.single().toDomain().category)
        assertNull(data.odometerCalibration)
        assertNull(data.maintenanceArchive.single().toDomain().odometer)
    }
}
