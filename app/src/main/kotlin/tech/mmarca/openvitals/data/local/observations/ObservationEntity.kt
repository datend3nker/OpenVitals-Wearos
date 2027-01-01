package tech.mmarca.openvitals.data.local.observations

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * One observation OpenWatch handed over OpenLink (`getObservations`): a morning sleep rating, a
 * flag that an alarm was set. Health Connect has no record type for them. A row is its key, its
 * time and its device, so reading one twice stores it once; the newest `at_millis` of a key is the
 * cursor the next read starts from.
 */
@Entity(
    tableName = "observations",
    primaryKeys = ["key", "at_millis", "device_id"],
)
data class ObservationEntity(
    @ColumnInfo(name = "key") val key: String,
    @ColumnInfo(name = "at_millis") val atMillis: Long,
    /** OpenWatch's device id; empty when the host named none. */
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "value") val value: Double,
    @ColumnInfo(name = "duration_millis") val durationMillis: Long,
)

@Dao
interface ObservationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rows: List<ObservationEntity>)

    /** The newest observation a watch sent: what was entered here must not move the read cursor past it. */
    @Query("SELECT MAX(at_millis) FROM observations WHERE `key` = :key AND device_id != 'openvitals'")
    suspend fun newestAt(key: String): Long?

    /** The observations of [key] from [fromMillis] up to, not including, [toMillis], oldest first, and at the same time by device id. */
    @Query("SELECT * FROM observations WHERE `key` = :key AND at_millis >= :fromMillis AND at_millis < :toMillis ORDER BY at_millis, device_id")
    suspend fun between(key: String, fromMillis: Long, toMillis: Long): List<ObservationEntity>
}
