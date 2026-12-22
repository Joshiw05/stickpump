package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT videoUri FROM exercise WHERE videoUri IS NOT NULL")
    suspend fun videoUris(): List<String>


    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMuscles(muscles: List<ExerciseMuscleEntity>)

    @Query("DELETE FROM exercise_muscle WHERE exerciseId = :exerciseId")
    suspend fun clearMuscles(exerciseId: Long)

    /** Legt eine Übung samt Muskelzuordnung an und gibt die neue ID zurück. */
    @Transaction
    suspend fun insertWithMuscles(exercise: ExerciseEntity, muscles: List<ExerciseMuscleEntity>): Long {
        val id = insert(exercise)
        insertMuscles(muscles.map { it.copy(exerciseId = id) })
        return id
    }

    /** Ersetzt die Muskelzuordnung einer bestehenden Übung. */
    @Transaction
    suspend fun updateWithMuscles(exercise: ExerciseEntity, muscles: List<ExerciseMuscleEntity>) {
        update(exercise)
        clearMuscles(exercise.id)
        insertMuscles(muscles.map { it.copy(exerciseId = exercise.id) })
    }

    @Transaction
    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun getWithMuscles(id: Long): ExerciseWithMuscles?

    @Query("SELECT * FROM exercise WHERE externalId = :externalId")
    suspend fun getByExternalId(externalId: String): ExerciseEntity?

    @Query("SELECT * FROM exercise WHERE name = :name COLLATE NOCASE OR nameEn = :name COLLATE NOCASE ORDER BY (name = :name COLLATE NOCASE) DESC LIMIT 1")
    suspend fun findByName(name: String): ExerciseEntity?

    /** Alle nicht archivierten Kraftübungen samt Muskeln (Grundlage für den Plan-Generator). */
    @Transaction
    @Query("SELECT * FROM exercise WHERE isArchived = 0 AND category = 'STRENGTH'")
    suspend fun activeStrength(): List<ExerciseWithMuscles>

    @Query("SELECT COUNT(*) FROM exercise")
    suspend fun count(): Int

    /** Suche nach Name, optional gefiltert nach Equipment, ohne archivierte. */
    @Transaction
    @Query(
        """
        SELECT * FROM exercise
        WHERE isArchived = 0
          AND (REPLACE(REPLACE(name, ' ', ''), '-', '') LIKE '%' || REPLACE(REPLACE(:query, ' ', ''), '-', '') || '%'
               OR REPLACE(REPLACE(nameEn, ' ', ''), '-', '') LIKE '%' || REPLACE(REPLACE(:query, ' ', ''), '-', '') || '%')
          AND (:filterEquipment = 0 OR equipment IN (:equipment))
        ORDER BY name COLLATE NOCASE
        """,
    )
    fun search(
        query: String,
        equipment: Collection<Equipment>,
        filterEquipment: Boolean = equipment.isNotEmpty(),
    ): Flow<List<ExerciseWithMuscles>>

    /** Übungen, die einen Muskel primär trainieren (Grundlage für Übungstausch). */
    @Transaction
    @Query(
        """
        SELECT e.* FROM exercise e
        JOIN exercise_muscle m ON m.exerciseId = e.id
        WHERE m.muscle = :muscle AND m.role = 'PRIMARY' AND e.isArchived = 0
          AND e.equipment IN (:equipment)
        ORDER BY e.name COLLATE NOCASE
        """,
    )
    suspend fun primaryFor(muscle: Muscle, equipment: Collection<Equipment>): List<ExerciseWithMuscles>

    @Query("UPDATE exercise SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)
}
