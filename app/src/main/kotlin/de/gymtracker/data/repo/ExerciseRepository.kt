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
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExerciseRepository @Inject constructor(
    private val dao: ExerciseDao,
) {
    /** Suche nach Name, optional nach Equipment und primärem Muskel gefiltert. */
    fun search(query: String, equipment: Set<Equipment>, muscle: Muscle?): Flow<List<ExerciseWithMuscles>> =
        dao.search(query.trim(), equipment).map { list ->
            if (muscle == null) list else list.filter { muscle in it.primary }
        }

    suspend fun get(id: Long): ExerciseWithMuscles? = dao.getWithMuscles(id)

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
