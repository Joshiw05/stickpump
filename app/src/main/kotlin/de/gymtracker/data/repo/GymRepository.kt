package de.gymtracker.data.repo

import androidx.room.withTransaction
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.StackSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

fun GymProfileEntity.loadSpec() = GymLoadSpec(
    barKg = barWeightKg,
    ezBarKg = ezBarWeightKg,
    platesKg = platesKg,
    dumbbellMinKg = dumbbellMinKg,
    dumbbellMaxKg = dumbbellMaxKg,
    dumbbellStepKg = dumbbellStepKg,
    cableStepKg = cableStepKg,
)

fun MachineStackEntity.spec() = StackSpec(minKg, maxKg, stepKg, addOnWeightsKg)

@Singleton
class GymRepository @Inject constructor(
    private val db: GymDatabase,
) {
    private val dao get() = db.gymProfileDao()

    fun observeAll(): Flow<List<GymProfileWithStacks>> = dao.observeAll()
    fun observeDefault(): Flow<GymProfileWithStacks?> = dao.observeDefault()
    suspend fun get(id: Long): GymProfileWithStacks? = dao.get(id)

    /** Stellt sicher, dass es mindestens ein Profil gibt und genau eines Standard ist. */
    suspend fun ensureDefault(): GymProfileWithStacks = db.withTransaction {
        if (dao.count() == 0) {
            dao.insert(GymProfileEntity(name = "Mein Gym", equipment = Equipment.entries.toSet(), isDefault = true))
        } else if (dao.getDefault() == null) {
            dao.firstId()?.let { dao.setDefault(it) }
        }
        dao.get(dao.getDefault()!!.id)!!
    }

    suspend fun create(name: String): Long = db.withTransaction {
        val first = dao.count() == 0
        dao.insert(GymProfileEntity(name = name.trim(), equipment = Equipment.entries.toSet(), isDefault = first))
    }

    suspend fun update(profile: GymProfileEntity) = dao.update(profile)
    suspend fun setDefault(id: Long) = dao.setDefault(id)

    /** Löscht ein Profil. Das letzte Profil bleibt erhalten (Rückgabe false). Wird das Standardprofil gelöscht, übernimmt ein anderes. */
    suspend fun delete(id: Long): Boolean = db.withTransaction {
        if (dao.count() <= 1) return@withTransaction false
        val profile = dao.get(id)?.profile ?: return@withTransaction false
        dao.delete(profile)
        if (dao.getDefault() == null) dao.firstId()?.let { dao.setDefault(it) }
        true
    }

    /** Legt einen Stapel an (id == 0) oder aktualisiert ihn. Pro Profil und Übung gibt es höchstens einen. */
    suspend fun saveStack(stack: MachineStackEntity): Long = db.withTransaction {
        require(stack.stepKg > 0 && stack.maxKg >= stack.minKg) { "Ungültiger Gewichtsstapel" }
        val existing = stack.exerciseId?.let { dao.stackFor(stack.gymProfileId, it) }
        when {
            stack.id != 0L -> { dao.updateStack(stack); stack.id }
            existing != null -> { dao.updateStack(stack.copy(id = existing.id)); existing.id }
            else -> dao.insertStack(stack)
        }
    }

    suspend fun deleteStack(stack: MachineStackEntity) = dao.deleteStack(stack)
    suspend fun stackFor(profileId: Long, exerciseId: Long): MachineStackEntity? = dao.stackFor(profileId, exerciseId)
}
