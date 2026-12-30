package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import de.gymtracker.data.db.entity.TrashEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrashDao {
    @Insert suspend fun insert(entry: TrashEntity): Long
    @Query("SELECT * FROM trash ORDER BY deletedAtMillis DESC, id DESC") fun observe(): Flow<List<TrashEntity>>
    @Query("SELECT * FROM trash WHERE id = :id") suspend fun byId(id: Long): TrashEntity?
    @Query("DELETE FROM trash WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM trash WHERE deletedAtMillis < :millis") suspend fun deleteOlderThan(millis: Long)
}
