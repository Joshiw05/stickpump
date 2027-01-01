package de.gymtracker.data.repo

import de.gymtracker.core.i18n.tr
import de.gymtracker.data.db.withTransaction
import de.gymtracker.core.catalog.VariantId
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.StackSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.GymProfileWithStacks
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.machines.MachineCatalog
import kotlinx.coroutines.flow.Flow

fun GymProfileEntity.loadSpec() = GymLoadSpec(
    barKg = barWeightKg,
    ezBarKg = ezBarWeightKg,
    platesKg = platesKg,
    dumbbellMinKg = dumbbellMinKg,
    dumbbellMaxKg = dumbbellMaxKg,
    dumbbellStepKg = dumbbellStepKg,
    cableStepKg = cableStepKg,
)

/** Steht das Gerät dieser Übung im Gym? Freie und selbst angelegte Übungen sowie neutrale Ausführungen ("pattern:") immer. */
fun GymProfileEntity.hasMachine(e: ExerciseEntity): Boolean {
    val chosen = machines ?: return true
    val id = e.externalId?.let(VariantId::source)
    return e.equipment != Equipment.MACHINE || e.isCustom || id == null || id in chosen || id.startsWith(MachineCatalog.PATTERN_PREFIX)
}

fun MachineStackEntity.spec() = StackSpec(minKg, maxKg, stepKg, addOnWeightsKg)

class GymRepository(
    private val db: GymDatabase,
) {
    private val dao get() = db.gymProfileDao()

    fun observeAll(): Flow<List<GymProfileWithStacks>> = dao.observeAll()
    fun observeDefault(): Flow<GymProfileWithStacks?> = dao.observeDefault()
    suspend fun get(id: Long): GymProfileWithStacks? = dao.get(id)

    /** Stellt sicher, dass es mindestens ein Profil gibt und genau eines Standard ist. */
    suspend fun ensureDefault(): GymProfileWithStacks = db.withTransaction {
        if (dao.count() == 0) {
            dao.insert(GymProfileEntity(name = tr("Mein Gym", "My gym"), equipment = Equipment.entries.toSet(), isDefault = true))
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

    /** Setzt oder entfernt den Haken bei [ids]; [all] sind alle wählbaren Geräte. Sind alle gewählt, gilt wieder "alle". */
    suspend fun setMachines(id: Long, ids: Set<String>, available: Boolean, all: Set<String>) = db.withTransaction {
        val profile = dao.get(id)?.profile ?: return@withTransaction
        val now = profile.machines?.toSet() ?: all
        val next = if (available) now + ids else now - ids
        dao.update(profile.copy(machines = if (next.containsAll(all)) null else next.sorted()))
    }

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
        require(stack.stepKg > 0 && stack.maxKg >= stack.minKg) { tr("Ungültiger Gewichtsstapel", "Invalid weight stack") }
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
