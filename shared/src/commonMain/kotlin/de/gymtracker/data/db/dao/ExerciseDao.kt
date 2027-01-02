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
    @Query("SELECT COUNT(*) > 0 FROM exercise WHERE id = :id")
    suspend fun exists(id: Long): Boolean

    @Query("SELECT videoUri FROM exercise WHERE videoUri IS NOT NULL")
    suspend fun videoUris(): List<String>

    @Query("UPDATE exercise SET videoUri = :new WHERE videoUri = :old")
    suspend fun replaceVideoUri(old: String, new: String)


    /**
     * Seed-Übungen, die niemand angefasst hat: keine eigene oder archivierte Übung, keine Notiz, kein Video und
     * nirgends benutzt (Verlauf, Pläne, Cardio-Log, Maschinen im Gym-Profil). Nur diese darf das Aufräumen löschen.
     */
    @Query(
        """
        SELECT id, externalId FROM exercise
        WHERE isCustom = 0 AND isArchived = 0 AND externalId IS NOT NULL AND externalId NOT LIKE 'pattern:%'
          AND notes = '' AND videoUri IS NULL
          AND id NOT IN (SELECT exerciseId FROM session_exercise)
          AND id NOT IN (SELECT replacedExerciseId FROM session_exercise WHERE replacedExerciseId IS NOT NULL)
          AND id NOT IN (SELECT exerciseId FROM planned_exercise)
          AND id NOT IN (SELECT exerciseId FROM cardio_log WHERE exerciseId IS NOT NULL)
          AND id NOT IN (SELECT exerciseId FROM machine_stack WHERE exerciseId IS NOT NULL)
        """,
    )
    suspend fun untouchedSeedExercises(): List<SeedRow>

    @Query("DELETE FROM exercise WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>): List<Long>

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

    @Transaction
    @Query("SELECT * FROM exercise WHERE externalId IS NOT NULL")
    suspend fun getAllWithExternalId(): List<ExerciseWithMuscles>

    @Query("SELECT * FROM exercise WHERE externalId IN (:externalIds)")
    suspend fun getByExternalIds(externalIds: List<String>): List<ExerciseEntity>

    /** Übungen, die in einem Plan oder Training stehen. */
    @Query("SELECT exerciseId FROM planned_exercise UNION SELECT exerciseId FROM session_exercise")
    fun observeUsedIds(): Flow<List<Long>>

    /** Übungen beendeter Trainings, zuletzt benutzte zuerst. Was im laufenden Training schon steht, fehlt. */
    @Query(
        "SELECT se.exerciseId FROM session_exercise se JOIN workout_session s ON s.id = se.sessionId WHERE s.endedAt IS NOT NULL " +
            "AND se.exerciseId NOT IN (SELECT r.exerciseId FROM session_exercise r JOIN workout_session w ON w.id = r.sessionId WHERE w.endedAt IS NULL) " +
            "GROUP BY se.exerciseId ORDER BY MAX(s.startedAt) DESC, MIN(se.position) LIMIT :limit",
    )
    fun observeRecentIds(limit: Int): Flow<List<Long>>

    @Query("SELECT * FROM exercise WHERE externalId = :externalId")
    suspend fun getByExternalId(externalId: String): ExerciseEntity?

    @Query("SELECT * FROM exercise WHERE name = :name COLLATE NOCASE OR nameEn = :name COLLATE NOCASE ORDER BY (name = :name COLLATE NOCASE) DESC LIMIT 1")
    suspend fun findByName(name: String): ExerciseEntity?

    /** Alle nicht archivierten Kraftübungen samt Muskeln (Grundlage für den Plan-Generator). */
    @Transaction
    @Query("SELECT * FROM exercise WHERE isArchived = 0 AND category = 'STRENGTH'")
    suspend fun activeStrength(): List<ExerciseWithMuscles>

    @Query("SELECT * FROM exercise WHERE isArchived = 0 AND category = 'CARDIO' ORDER BY name COLLATE NOCASE")
    suspend fun activeCardio(): List<ExerciseEntity>

    @Query("SELECT category = 'CARDIO' FROM exercise WHERE id = :id")
    suspend fun isCardio(id: Long): Boolean?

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
        WHERE m.muscle = :muscle AND m.role = 'PRIMARY' AND e.isArchived = 0 AND e.category != 'CARDIO'
          AND e.equipment IN (:equipment)
        ORDER BY e.name COLLATE NOCASE
        """,
    )
    suspend fun primaryFor(muscle: Muscle, equipment: Collection<Equipment>): List<ExerciseWithMuscles>

    @Query("UPDATE exercise SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)
}

data class SeedRow(val id: Long, val externalId: String)
