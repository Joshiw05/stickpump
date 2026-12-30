package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GymProfileDao {
    @Query("SELECT COUNT(*) > 0 FROM gym_profile WHERE id = :id")
    suspend fun exists(id: Long): Boolean


    @Insert
    suspend fun insert(profile: GymProfileEntity): Long

    @Update
    suspend fun update(profile: GymProfileEntity)

    @Delete
    suspend fun delete(profile: GymProfileEntity)

    @Insert
    suspend fun insertStack(stack: MachineStackEntity): Long

    @Update
    suspend fun updateStack(stack: MachineStackEntity)

    @Delete
    suspend fun deleteStack(stack: MachineStackEntity)

    @Transaction
    @Query("SELECT * FROM gym_profile ORDER BY isDefault DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<GymProfileWithStacks>>

    @Transaction
    @Query("SELECT * FROM gym_profile WHERE id = :id")
    suspend fun get(id: Long): GymProfileWithStacks?

    @Query("SELECT * FROM gym_profile WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): GymProfileEntity?

    @Transaction
    @Query("SELECT * FROM gym_profile WHERE isDefault = 1 LIMIT 1")
    fun observeDefault(): Flow<GymProfileWithStacks?>

    @Query("SELECT COUNT(*) FROM gym_profile")
    suspend fun count(): Int

    @Query("SELECT id FROM gym_profile ORDER BY name COLLATE NOCASE LIMIT 1")
    suspend fun firstId(): Long?

    @Query("UPDATE gym_profile SET isDefault = (id = :id)")
    suspend fun setDefault(id: Long)

    @Query("SELECT * FROM machine_stack WHERE gymProfileId = :profileId AND exerciseId = :exerciseId LIMIT 1")
    suspend fun stackFor(profileId: Long, exerciseId: Long): MachineStackEntity?
}
