package com.truckerload.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "loads",
    indices = [
        Index(value = ["tripId"], unique = true),
        Index(value = ["date"]),
        Index(value = ["weekNumber", "year"]),
        Index(value = ["parsedAt"]),
        Index(value = ["updatedAt"]),
        Index(value = ["firstPuCityState"]),
        Index(value = ["isDispute", "disputeCompleted"]),
    ]
)
data class LoadEntity(
    @PrimaryKey val id: String,
    val tripId: String,
    val date: String,
    /** Gross pay in cents. */
    val totalRate: Long,
    val totalMiles: Double,
    val pointA: String,
    val pointB: String,
    val puCount: Int,
    val delCount: Int,
    val weekNumber: Int,
    val year: Int,
    val rawMessage: String,
    val parsedAt: Long,
    val updatedAt: Long,
    /** Earliest PU (epoch ms), denormalized for SQL yield. */
    val firstPuMillis: Long? = null,
    /** Latest DEL (epoch ms), denormalized for SQL yield. */
    val lastDelMillis: Long? = null,
    val route: String = "",
    val firstPuCityState: String = "",
    val lastDelCityState: String = "",
    val durationDays: Double = 0.0,
    /** Dollars per day, in cents. */
    val pace: Long = 0L,
    val stopCount: Int = 0,
    /** Груз помечен как диспют (или был диспютом). */
    val isDispute: Boolean = false,
    /** Дата ответа по диспюту (YYYY-MM-DD). */
    val disputeResponseDate: String? = null,
    /** Диспют закрыт пользователем. */
    val disputeCompleted: Boolean = false,
    /** Заявленная сумма диспута; null = не указана. */
    /** Claimed dispute payout in cents; null when unset. */
    val disputeAmount: Long? = null,
    /** Добавить [disputeAmount] к totalRate при закрытии диспута. */
    val disputeApplyToLoad: Boolean = false,
    /** Сумма уже включена в totalRate. */
    val disputeAmountApplied: Boolean = false,
    /** Фактическая дата окончания (YYYY-MM-DD); null = из последнего DEL. */
    val actualFinishDate: String? = null,
    /** Trailer type; null = not set (legacy rows). Stored as [EquipmentType] name. */
    val equipmentType: String? = null,
    /** Empty miles to the pickup. 0 for loads saved before this column existed. */
    val deadheadMiles: Double = 0.0,
    /** Broker/shipper cancelled the load; [totalRate] then holds the TONU pay. */
    @ColumnInfo(defaultValue = "0")
    val isCancelled: Boolean = false,
    /** When the load was marked cancelled (epoch ms). */
    val cancelledAt: Long? = null,
    /** Rate in cents before the cancellation, for undo. */
    val originalRate: Long? = null,
    /** Loaded miles before the cancellation, for undo. */
    val originalMiles: Double? = null,
    /** First pickup day `yyyy-MM-dd` read from a document; null for loads saved before this column. */
    val pickupDate: String? = null,
    /** Rate confirmation file name in the scans folder; null = none attached. */
    val rateConFileName: String? = null,
    /** Broker or shipper name (v52). */
    val broker: String? = null,
    /** Pickup appointment "HH:mm" or window "HH:mm-HH:mm" (v52). */
    val pickupWindow: String? = null,
    /** Delivery appointment "HH:mm" or window "HH:mm-HH:mm" (v52). */
    val deliveryWindow: String? = null,
)
