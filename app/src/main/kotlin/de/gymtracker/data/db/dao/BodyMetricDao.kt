package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.gymtracker.data.db.entity.BodyMetricEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BodyMetricDao {
    /** Gleiche `externalId` ersetzt die vorhandene Zeile (Dedupe beim erneuten Sync). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<BodyMetricEntity>)

    @Query("SELECT * FROM body_metric WHERE weightKg IS NOT NULL ORDER BY timestampMs DESC LIMIT :n")
    fun observeLastWeights(n: Int): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metric WHERE weightKg IS NOT NULL ORDER BY timestampMs DESC LIMIT 1")
    fun observeLatestWeight(): Flow<BodyMetricEntity?>

    @Query("SELECT * FROM body_metric WHERE bodyFatPercent IS NOT NULL ORDER BY timestampMs DESC LIMIT 1")
    fun observeLatestBodyFat(): Flow<BodyMetricEntity?>

    @Query("SELECT * FROM body_metric WHERE weightKg IS NOT NULL ORDER BY timestampMs DESC LIMIT 1")
    suspend fun latestWeight(): BodyMetricEntity?

    @Query("SELECT COUNT(*) FROM body_metric")
    suspend fun count(): Int

    @Query("DELETE FROM body_metric WHERE source = 'HEALTH_CONNECT'")
    suspend fun deleteHealthConnect()
}
