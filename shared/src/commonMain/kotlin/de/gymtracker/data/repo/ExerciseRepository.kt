package de.gymtracker.data.repo

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.data.db.dao.ExerciseDao
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ExerciseRepository(
    private val dao: ExerciseDao,
) {
    /** Suche nach Name, optional nach Equipment und primärem Muskel gefiltert. */
    fun search(query: String, equipment: Set<Equipment>, muscle: Muscle?): Flow<List<ExerciseWithMuscles>> =
        dao.search(searchStem(query), equipment).map { list ->
            if (muscle == null) list else list.filter { muscle in it.primary }
        }

    suspend fun get(id: Long): ExerciseWithMuscles? = dao.getWithMuscles(id)

    suspend fun getByExternalId(externalId: String): ExerciseEntity? = dao.getByExternalId(externalId)

    /** Übungen, die in einem Plan oder Training stehen. */
    fun observeUsedIds(): Flow<Set<Long>> = dao.observeUsedIds().map { it.toSet() }
    fun observeRecentIds(limit: Int): Flow<List<Long>> = dao.observeRecentIds(limit)

    suspend fun activeStrength(): List<ExerciseWithMuscles> = dao.activeStrength()

    companion object {
        /** Englische Mehrzahl tolerieren: "curls" findet auch "Curl", "dips" auch "Dip". */
        fun searchStem(query: String): String {
            val q = query.trim()
            return if (q.length > 4 && q.endsWith("s", ignoreCase = true) && !q.endsWith("ss", ignoreCase = true)) q.dropLast(1) else q
        }
    }

    /**
     * Speichert eine Übung. `exercise.id == 0` legt eine neue an (immer als eigene Übung),
     * sonst wird aktualisiert. Gibt die ID zurück.
     */
    suspend fun save(
        exercise: ExerciseEntity,
        primary: Set<Muscle>,
        secondary: Set<Muscle>,
    ): Long {
        val muscles = primary.map { ExerciseMuscleEntity(exercise.id, it, MuscleRole.PRIMARY) } +
            (secondary - primary).map { ExerciseMuscleEntity(exercise.id, it, MuscleRole.SECONDARY) }
        return if (exercise.id == 0L) {
            dao.insertWithMuscles(exercise.copy(isCustom = true), muscles)
        } else {
            dao.updateWithMuscles(exercise, muscles)
            exercise.id
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)
}
