package de.gymtracker.data.machines

import de.gymtracker.core.catalog.ExerciseGrouping
import de.gymtracker.core.catalog.ExerciseVariant
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.VariantId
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
        if (VariantId.grip(e.exercise.externalId) == null) return ExerciseGrouping.of(e.exercise.name, e.exercise.equipment, pattern)
        // Griffvariante: gleiche Bewegung wie ihr Gerät, in der Auswahl steht der volle Name mit Griff.
        return ExerciseGrouping.of(catalog.libraryName(e.exercise), e.exercise.equipment, pattern).let { v -> v.copy(brand = v.brand?.let { e.exercise.name }) }
    }

    /** Schlüssel "gleiche Bewegung": Grundübung plus Bewegung (nur Maschinen), sonst die Übung selbst. */
    fun movementKey(v: ExerciseVariant, id: Long): String = if (v.motion != null) "${v.baseKey}|${v.motion}" else "id:$id"

    /** Baut eine Option aus Übungen derselben Bewegung. */
    fun option(catalog: MachineCatalog, members: List<ExerciseWithMuscles>, motionCountInBase: Int = 1): MovementOption {
        val withV = members.map { it to variantOf(catalog, it) }
        val neutral = withV.filter { it.second.brand == null }.minWithOrNull(compareBy({ VariantId.grip(it.first.exercise.externalId) != null }, { it.first.exercise.isCustom }))?.first
        val brands = withV.filter { it.second.brand != null }.map { it.second.brand!! to it.first }.sortedBy { it.first }
        val v = withV.first().second
        val title = neutral?.exercise?.name ?: run {
            val label = v.motion?.let { ExerciseGrouping.motionLabel(it) }
            if (label != null && motionCountInBase > 1) "${v.baseName} ($label)" else v.baseName
        }
        return MovementOption(title, neutral, brands)
    }

    /** Vorlage für die herstellerneutrale Übung und deren `pattern:<Muster>`. */
    private fun neutralSource(catalog: MachineCatalog, option: MovementOption): Pair<ExerciseWithMuscles, String> {
        // Als Vorlage dient ein Gerät mit dem allgemeinen Muster; Geräte mit eigener Animation (Hoist, Hammer MTS Biceps)
        // geben ihre Animation nicht an die herstellerneutrale Übung weiter.
        val src = option.brands.map { it.second }.firstOrNull {
            val p = patternOf(catalog, it)
            !p.startsWith("hoist_") && ExerciseGrouping.motionOf(p) == p
        } ?: option.brands.first().second
        val srcPattern = patternOf(catalog, src)
        return src to MachineCatalog.PATTERN_PREFIX + if (srcPattern.startsWith("hoist_")) srcPattern else ExerciseGrouping.motionOf(srcPattern)
    }

    /** Übung, deren Animation die Auswahl zeigt: die neutrale, auch bevor sie angelegt ist, statt eines Herstellergeräts. */
    fun shown(catalog: MachineCatalog, option: MovementOption): ExerciseWithMuscles = option.neutral ?: run {
        val (src, externalId) = neutralSource(catalog, option)
        src.copy(exercise = src.exercise.copy(externalId = externalId, name = option.title, nameEn = ""))
    }

    /**
     * Herstellerneutrale Übung einer Bewegung: vorhandene zurückgeben oder als eigene Übung anlegen
     * (Kopie des ersten Geräts ohne Hersteller, Animation über `pattern:<Muster>`).
     */
    suspend fun ensureNeutral(repo: ExerciseRepository, catalog: MachineCatalog, option: MovementOption): Long {
        option.neutral?.let { return it.exercise.id }
        val (src, externalId) = neutralSource(catalog, option)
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

    /**
     * Übung [template] mit dem Griff [grip]: die schon angelegte Variante oder eine neue eigene Übung
     * mit eigenem Verlauf. [name] ist der Name ohne Griff.
     */
    suspend fun ensureGrip(repo: ExerciseRepository, template: ExerciseWithMuscles, name: String, grip: Grip): Long {
        val externalId = template.exercise.externalId?.let { VariantId.of(it, grip) }
        externalId?.let { repo.getByExternalId(it) }?.let {
            if (it.isArchived) repo.setArchived(it.id, false)
            return it.id
        }
        return repo.save(
            template.exercise.copy(
                id = 0, externalId = externalId, name = if (grip.isEmpty) name else "$name – ${grip.text}",
                imagePaths = emptyList(), videoUri = null, notes = "", isArchived = false, isCustom = true,
            ),
            template.primary.toSet(),
            template.secondary.toSet(),
        )
    }
}
