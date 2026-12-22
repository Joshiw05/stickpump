package de.gymtracker.data.machines

import de.gymtracker.core.catalog.ExerciseGrouping
import de.gymtracker.core.catalog.ExerciseVariant
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.entity.ExerciseWithMuscles
import de.gymtracker.data.repo.ExerciseRepository

/**
 * Eine Bewegung an der Maschine: die herstellerneutrale Übung (falls vorhanden) und die Herstellergeräte
 * derselben Bewegung als optionale Auswahl. Gemeinsam genutzt von Übungsbibliothek und Tausch im Training.
 */
data class MovementOption(
    val title: String,
    val neutral: ExerciseWithMuscles?,
    /** Herstellergeräte mit Anzeigetext, z. B. "Hoist · Beinstrecker (RS-2401)". */
    val brands: List<Pair<String, ExerciseWithMuscles>>,
) {
    val preview: ExerciseWithMuscles get() = neutral ?: brands.first().second
    val ids: Set<Long> get() = (listOfNotNull(neutral) + brands.map { it.second }).map { it.exercise.id }.toSet()
}

object MachineVariants {
    fun patternOf(catalog: MachineCatalog, e: ExerciseWithMuscles): String =
        catalog.motionFor(e.exercise.externalId)?.id ?: catalog.motionFor(e.exercise, e.primary).id

    fun variantOf(catalog: MachineCatalog, e: ExerciseWithMuscles): ExerciseVariant {
        val pattern = if (e.exercise.equipment == Equipment.MACHINE) patternOf(catalog, e) else null
        return ExerciseGrouping.of(e.exercise.name, e.exercise.equipment, pattern)
    }

    /** Schlüssel "gleiche Bewegung": Grundübung plus Bewegung (nur Maschinen), sonst die Übung selbst. */
    fun movementKey(v: ExerciseVariant, id: Long): String = if (v.motion != null) "${v.baseKey}|${v.motion}" else "id:$id"

    /** Baut eine Option aus Übungen derselben Bewegung. */
    fun option(catalog: MachineCatalog, members: List<ExerciseWithMuscles>, motionCountInBase: Int = 1): MovementOption {
        val withV = members.map { it to variantOf(catalog, it) }
        val neutral = withV.filter { it.second.brand == null }.minByOrNull { it.first.exercise.isCustom }?.first
        val brands = withV.filter { it.second.brand != null }.map { it.second.brand!! to it.first }.sortedBy { it.first }
        val v = withV.first().second
        val title = neutral?.exercise?.name ?: run {
            val label = v.motion?.let { ExerciseGrouping.motionLabel(it) }
            if (label != null && motionCountInBase > 1) "${v.baseName} ($label)" else v.baseName
        }
        return MovementOption(title, neutral, brands)
    }

    /**
     * Herstellerneutrale Übung einer Bewegung: vorhandene zurückgeben oder als eigene Übung anlegen
     * (Kopie des ersten Geräts ohne Hersteller, Animation über `pattern:<Muster>`).
     */
    suspend fun ensureNeutral(repo: ExerciseRepository, catalog: MachineCatalog, option: MovementOption): Long {
        option.neutral?.let { return it.exercise.id }
        // Als Vorlage dient ein Gerät mit dem allgemeinen Muster; Geräte mit eigener Animation (Hoist, Hammer MTS Biceps)
        // geben ihre Animation nicht an die herstellerneutrale Übung weiter.
        val src = option.brands.map { it.second }.firstOrNull {
            val p = patternOf(catalog, it)
            !p.startsWith("hoist_") && ExerciseGrouping.motionOf(p) == p
        } ?: option.brands.first().second
        val srcPattern = patternOf(catalog, src)
        val externalId = MachineCatalog.PATTERN_PREFIX + if (srcPattern.startsWith("hoist_")) srcPattern else ExerciseGrouping.motionOf(srcPattern)
        val existing = repo.getByExternalId(externalId)
        if (existing != null) {
            if (existing.isArchived) repo.setArchived(existing.id, false)
            return existing.id
        }
        return repo.save(
            src.exercise.copy(
                id = 0, externalId = externalId, name = option.title, nameEn = "",
                imagePaths = emptyList(), videoUri = null, notes = "", isArchived = false, isCustom = true,
            ),
            src.primary.toSet(),
            src.secondary.toSet(),
        )
    }
}
