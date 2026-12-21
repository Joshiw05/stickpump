package de.gymtracker.core.generator

import de.gymtracker.core.model.Equipment

/**
 * Ersatzübungen für den Tausch im Training: gleicher Hauptmuskel, verfügbares Equipment,
 * ähnliche Bewegung zuerst (gleiches Muster, gleiche Mechanik), gängige Übungen vor exotischen.
 */
object Alternatives {

    fun find(
        current: CandidateExercise,
        pool: List<CandidateExercise>,
        available: Set<Equipment>,
        limit: Int = 8,
    ): List<CandidateExercise> {
        val mainMuscles = current.primary.toSet()
        if (mainMuscles.isEmpty()) return emptyList()
        val currentPatterns = patternsOf(current)
        return pool.asSequence()
            .filter { it.id != current.id && it.equipment in available && it.primary.any { m -> m in mainMuscles } }
            .map { c ->
                val shared = patternsOf(c).intersect(currentPatterns).isNotEmpty()
                val curated = c.externalId != null && c.externalId in curatedIds
                val score = (if (shared) 100 else 0) +
                    (if (c.mechanic == current.mechanic) 30 else 0) +
                    (if (curated) 20 else 0) +
                    (if (c.primary.firstOrNull() == current.primary.firstOrNull()) 10 else 0) +
                    (if (c.equipment == current.equipment) 5 else 0) -
                    (if (c.equipment == Equipment.OTHER) 15 else 0)
                c to score
            }
            .sortedWith(compareByDescending<Pair<CandidateExercise, Int>> { it.second }.thenBy { it.first.name.length }.thenBy { it.first.id })
            .map { it.first }
            .take(limit)
            .toList()
    }

    private val curatedIds: Set<String> by lazy { PatternCatalog.curated.values.flatten().toSet() }

    private fun patternsOf(c: CandidateExercise): Set<MovementPattern> {
        val id = c.externalId
        val curated = PatternCatalog.curated.filterValues { id != null && id in it }.keys
        return curated.ifEmpty { PatternCatalog.heuristicPatterns(c) }
    }
}
