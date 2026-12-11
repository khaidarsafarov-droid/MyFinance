package com.truckerload.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.truckerload.data.local.entities.MaintenanceArchiveEntity
import com.truckerload.data.local.entities.MaintenancePhotoEntity
import com.truckerload.data.local.entities.MaintenanceTaskEntity
import com.truckerload.data.local.entities.OdometerCalibrationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MaintenanceDao {

    @Query("SELECT * FROM maintenance_tasks ORDER BY isCompleted ASC, createdAt DESC")
    fun watchTasks(): Flow<List<MaintenanceTaskEntity>>

    @Query("SELECT * FROM maintenance_tasks ORDER BY createdAt DESC")
    suspend fun getAllTasksOnce(): List<MaintenanceTaskEntity>

    @Query("SELECT * FROM maintenance_tasks WHERE isCompleted = 0 ORDER BY createdAt DESC")
    suspend fun getActiveTasksOnce(): List<MaintenanceTaskEntity>

    @Query("SELECT * FROM maintenance_tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Long): MaintenanceTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: MaintenanceTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<MaintenanceTaskEntity>)

    @Update
    suspend fun updateTask(task: MaintenanceTaskEntity)

    @Query("DELETE FROM maintenance_tasks WHERE id = :id")
    suspend fun deleteTask(id: Long)

    @Query("DELETE FROM maintenance_tasks")
    suspend fun deleteAllTasks()

    @Query("SELECT * FROM maintenance_archive ORDER BY serviceDate DESC, createdAt DESC")
    fun watchArchive(): Flow<List<MaintenanceArchiveEntity>>

    @Query("SELECT * FROM maintenance_archive ORDER BY serviceDate DESC, createdAt DESC")
    suspend fun getAllArchiveOnce(): List<MaintenanceArchiveEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArchive(entry: MaintenanceArchiveEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArchives(entries: List<MaintenanceArchiveEntity>)

    @Query("SELECT * FROM maintenance_archive WHERE id = :id LIMIT 1")
    suspend fun getArchiveById(id: Long): MaintenanceArchiveEntity?

    @Query("DELETE FROM maintenance_archive WHERE id = :id")
    suspend fun deleteArchive(id: Long)

    @Query("DELETE FROM maintenance_archive")
    suspend fun deleteAllArchive()

    @Query("SELECT COUNT(*) FROM maintenance_archive WHERE createdAt = :createdAt")
    suspend fun countArchiveByCreatedAt(createdAt: Long): Int

    @Query("UPDATE maintenance_archive SET photoPath = :photoPath WHERE id = :id")
    suspend fun updateArchivePhotoPath(id: Long, photoPath: String?)

    @Query("SELECT * FROM maintenance_archive WHERE createdAt = :createdAt")
    suspend fun getArchiveByCreatedAt(createdAt: Long): List<MaintenanceArchiveEntity>

    @Query("SELECT * FROM maintenance_photos ORDER BY addedAt ASC, id ASC")
    fun watchPhotos(): Flow<List<MaintenancePhotoEntity>>

    @Query("SELECT * FROM maintenance_photos ORDER BY addedAt ASC, id ASC")
    suspend fun getAllPhotosOnce(): List<MaintenancePhotoEntity>

    @Query("SELECT * FROM maintenance_photos WHERE id = :id LIMIT 1")
    suspend fun getPhotoById(id: Long): MaintenancePhotoEntity?

    @Query("SELECT * FROM maintenance_photos WHERE visitCreatedAt = :createdAt")
    suspend fun getPhotosForVisit(createdAt: Long): List<MaintenancePhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoto(photo: MaintenancePhotoEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhotos(photos: List<MaintenancePhotoEntity>)

    @Query("DELETE FROM maintenance_photos WHERE id = :id")
    suspend fun deletePhoto(id: Long)

    @Query("DELETE FROM maintenance_photos WHERE visitCreatedAt = :createdAt")
    suspend fun deletePhotosForVisit(createdAt: Long)

    @Query("DELETE FROM maintenance_photos")
    suspend fun deleteAllPhotos()

    @Query("SELECT * FROM odometer_calibration WHERE id = 1 LIMIT 1")
    fun watchCalibration(): Flow<OdometerCalibrationEntity?>

    @Query("SELECT * FROM odometer_calibration WHERE id = 1 LIMIT 1")
    suspend fun getCalibration(): OdometerCalibrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalibration(calibration: OdometerCalibrationEntity)

    @Query("DELETE FROM odometer_calibration")
    suspend fun deleteCalibration()
}
