package de.gymtracker.core.generator

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.seed.SeedExercise
import de.gymtracker.core.seed.SeedMapping
import org.json.JSONArray
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlanGeneratorTest {

    companion object {
        /** Echte Seed-Datenbank, wie die App sie importiert (nur Kraftübungen). */
        val seed: List<CandidateExercise> by lazy {
            val arr = JSONArray(File("../app/src/main/assets/exercises.json").readText())
            fun strs(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                SeedMapping.map(
                    SeedExercise(
                        id = o.getString("id"), name = o.getString("name"),
                        force = o.optString("force").ifEmpty { null }.takeUnless { o.isNull("force") },
                        mechanic = o.optString("mechanic").ifEmpty { null }.takeUnless { o.isNull("mechanic") },
                        equipment = o.optString("equipment").ifEmpty { null }.takeUnless { o.isNull("equipment") },
                        category = o.optString("category"),
                        primaryMuscles = strs(o.optJSONArray("primaryMuscles")),
                        secondaryMuscles = strs(o.optJSONArray("secondaryMuscles")),
                        instructions = emptyList(), images = emptyList(),
                    ),
                ) to i.toLong() + 1
            }.filter { it.first.category == ExerciseCategory.STRENGTH }.map { (m, id) ->
                CandidateExercise(id, m.externalId, m.name, m.equipment, m.mechanic, m.force, m.primary, m.secondary)
            }
        }

        fun gym(vararg e: Equipment) = seed.filter { it.equipment in e.toSet() }
        val fullGym get() = seed
    }

    private fun all(p: GeneratedPlan) = p.weeks.first().days.flatMap { it.exercises }
    private fun ids(p: GeneratedPlan) = all(p).map { seed.first { s -> s.id == it.exerciseId }.externalId }

    @Test fun neverPicksAManufacturerDevice() {
        // Nur Herstellergeräte zur Wahl: lieber nichts als ein bestimmtes Gerät.
        val devices = gym(Equipment.MACHINE).flatMap { c -> listOf("gym80-", "hoist-", "hammer-").map { c.copy(externalId = it + c.externalId) } }
        assertTrue(devices.isNotEmpty())
        for (days in 2..6) assertTrue(all(PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, days, 90, 5), devices)).isEmpty())
    }

    @Test fun splitsByDays() {
        val names = (2..6).map { d -> PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, d, 75, 5), fullGym).weeks.first().days.map { it.name } }
        assertEquals(listOf("Ganzkörper A", "Ganzkörper B"), names[0])
        assertEquals(3, names[1].size)
        assertEquals(listOf("Oberkörper A", "Unterkörper A", "Oberkörper B", "Unterkörper B"), names[2])
        assertEquals(5, names[3].size)
        assertEquals(listOf("Push A", "Pull A", "Beine A", "Push B", "Pull B", "Beine B"), names[4])
    }

    @Test fun fullGymPicksClassicLifts() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.STRENGTH, 4, 90, 5), fullGym)
        val mains = all(p).filter { it.role == SlotRole.MAIN }.map { seed.first { s -> s.id == it.exerciseId }.externalId }.toSet()
        assertTrue(mains.containsAll(listOf("Barbell_Squat", "Barbell_Bench_Press_-_Medium_Grip", "Barbell_Deadlift", "Standing_Military_Press")), mains.toString())
        assertTrue(all(p).filter { it.role == SlotRole.MAIN }.all { it.rule == ProgressionRule.LINEAR })
    }

    @Test fun hypertrophyUsesRdlAndDoubleProgression() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, 5), fullGym)
        assertTrue("Romanian_Deadlift" in ids(p))
        assertFalse("Barbell_Deadlift" in ids(p))
        assertTrue(all(p).all { it.rule == ProgressionRule.DOUBLE_PROGRESSION })
    }

    @Test fun noExerciseTwiceOnSameDayAndAccessoriesVary() {
        for (d in 2..6) {
            val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, d, 90, 5), fullGym)
            p.weeks.first().days.forEach { day ->
                val list = day.exercises.map { it.exerciseId }
                assertEquals(list.size, list.toSet().size, "${day.name}: doppelte Übung")
            }
        }
        val ppl = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 6, 90, 5), fullGym).weeks.first().days
        val pushA = ppl[0].exercises.filter { it.role == SlotRole.ACCESSORY }.map { it.exerciseId }.toSet()
        val pushB = ppl[3].exercises.filter { it.role == SlotRole.ACCESSORY }.map { it.exerciseId }.toSet()
        assertTrue(pushA != pushB, "Push B sollte andere Zusatzübungen haben")
    }

    @Test fun onlyAvailableEquipmentIsUsed() {
        val home = gym(Equipment.DUMBBELL, Equipment.BODYWEIGHT)
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 3, 60, 5), home)
        val eq = all(p).map { e -> seed.first { it.id == e.exerciseId }.equipment }.toSet()
        assertTrue(eq.all { it == Equipment.DUMBBELL || it == Equipment.BODYWEIGHT }, eq.toString())
        assertTrue(all(p).size >= 12, "Auch im Heimgym ein vollständiger Plan: ${all(p).map { it.name }}")
        println("Heimgym: " + p.weeks.first().days.joinToString(" | ") { d -> d.name + ": " + d.exercises.joinToString { it.name } })
        println(p.notes.joinToString("\n"))
    }

    @Test fun sessionsFitTimeBudget() {
        for (minutes in listOf(30, 45, 60, 90)) {
            for (goal in ProgramGoal.entries) {
                val p = PlanGenerator.generate(GeneratorInput(goal, 4, minutes, 5, focus = setOf(Muscle.CHEST, Muscle.SIDE_DELTS)), fullGym)
                for (w in p.weeks) for (d in w.days) {
                    val secs = d.exercises.sumOf { it.sets * (it.restSeconds + 40) }
                    assertTrue(secs <= minutes * 60 - 300, "$goal $minutes min ${d.name}: ${secs / 60} min")
                    assertTrue(d.exercises.isNotEmpty())
                }
            }
        }
        val short = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 30, 5), fullGym)
        assertTrue(short.notes.any { "gekürzt" in it })
    }

    @Test fun hypertrophyReachesBaselineVolumeWithEnoughTime() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, 5), fullGym)
        for (m in listOf(Muscle.CHEST, Muscle.QUADS, Muscle.SIDE_DELTS, Muscle.BICEPS, Muscle.TRICEPS, Muscle.HAMSTRINGS)) {
            val v = p.weeklySets[m] ?: 0.0
            val t = PlanGenerator.target(m, GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, 5))
            assertTrue(v >= t - 0.5, "$m: $v < $t")
            assertTrue(v <= t + 10, "$m: $v deutlich über $t")
        }
    }

    @Test fun focusIncreasesVolumeAndIsReported() {
        val base = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 75, 5), fullGym)
        val focus = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 75, 5, focus = setOf(Muscle.SIDE_DELTS, Muscle.BICEPS)), fullGym)
        assertTrue(focus.weeklySets[Muscle.SIDE_DELTS]!! > base.weeklySets[Muscle.SIDE_DELTS]!!)
        assertTrue(focus.weeklySets[Muscle.SIDE_DELTS]!! >= 11.5, focus.weeklySets.toString())
        assertTrue(focus.weeklySets[Muscle.BICEPS]!! >= 8.5)
        assertTrue(focus.notes.any { it.startsWith("Fokus Seitliche Schulter") })
        // Strength: Fokus wird aufgestockt, übrige Muskeln nicht
        val s = PlanGenerator.generate(GeneratorInput(ProgramGoal.STRENGTH, 3, 90, 5, focus = setOf(Muscle.BICEPS)), fullGym)
        assertTrue(s.weeklySets[Muscle.BICEPS]!! >= 6.0)
    }

    @Test fun strengthWavePeriodizationAndDeload() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.STRENGTH, 3, 75, weeks = 4, deload = true), fullGym)
        assertEquals(4, p.weeks.size)
        assertEquals(listOf(false, false, false, true), p.weeks.map { it.isDeload })
        val mainByWeek = p.weeks.map { w -> w.days.first().exercises.first { it.role == SlotRole.MAIN } }
        assertEquals(listOf(5 to 6, 4 to 5, 3 to 4), mainByWeek.take(3).map { it.repsMin to it.repsMax })
        assertEquals(listOf(3, 2, 1), mainByWeek.take(3).map { it.targetRir })
        assertEquals(mainByWeek[0], mainByWeek[3], "Deload-Woche nutzt das Schema der ersten Woche")
        // Übungen sind in allen Wochen gleich
        val structure = p.weeks.map { w -> w.days.map { d -> d.exercises.map { it.exerciseId } } }.distinct()
        assertEquals(1, structure.size)
    }

    @Test fun oneWeekMeansNoPeriodization() {
        fun plan(weeks: Int) = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, weeks = weeks), fullGym)
        val one = plan(1)
        assertEquals(1, one.weeks.size)
        // Grundschema: die erste Periodisierungswoche liegt 1 RIR darüber.
        assertEquals(all(plan(5)).map { it.targetRir - 1 }, all(one).map { it.targetRir })
        assertTrue(one.notes.none { it.startsWith("Periodisierung") }, one.notes.toString())
    }

    @Test fun hypertrophyRirRampsDown() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, weeks = 5, deload = true, focus = setOf(Muscle.CHEST)), fullGym)
        val firstMain = p.weeks.take(4).map { w -> w.days.first().exercises.first().targetRir }
        assertEquals(listOf(3, 2, 2, 1), firstMain)
        val chestAccSets = p.weeks.take(4).map { w -> w.days.flatMap { it.exercises }.filter { it.role == SlotRole.ACCESSORY && Muscle.CHEST in it.primary }.sumOf { it.sets } }
        assertTrue(chestAccSets.last() > chestAccSets.first(), chestAccSets.toString())
    }

    @Test fun missingEquipmentIsReportedNotCrashing() {
        val bands = gym(Equipment.BANDS)
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 2, 60, 3, deload = false), bands)
        assertTrue(p.notes.any { "ausgelassen" in it })
        assertEquals(3, p.weeks.size)
        val empty = PlanGenerator.generate(GeneratorInput(ProgramGoal.STRENGTH, 3, 60, 4), emptyList())
        assertTrue(empty.weeks.all { w -> w.days.all { it.exercises.isEmpty() } })
    }

    @Test fun customExerciseFillsGapByHeuristic() {
        val custom = CandidateExercise(99_999, null, "Meine Wadenmaschine", Equipment.MACHINE, de.gymtracker.core.model.Mechanic.ISOLATION, null, listOf(Muscle.CALVES), emptyList(), isCustom = true)
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 4, 90, 4), gym(Equipment.BARBELL) + custom)
        assertTrue(all(p).any { it.exerciseId == 99_999L })
    }

    @Test fun deloadIsOptionalAndOffByDefault() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, 3, 60, 4), fullGym)
        assertTrue(p.weeks.none { it.isDeload })
        assertEquals(4, p.weeks.size)
        assertFalse(p.notes.any { "Deload" in it })
    }

    @Test fun beginnerGetsSimpleExercisesAndLessVolume() {
        for (days in 2..6) {
            val b = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, days, 75, 4, experience = Experience.BEGINNER), fullGym)
            val a = PlanGenerator.generate(GeneratorInput(ProgramGoal.HYPERTROPHY, days, 75, 4), fullGym)
            val bIds = ids(b)
            assertTrue(bIds.none { it in PatternCatalog.advancedOnly }, "$days: $bIds")
            assertTrue(b.weeks.first().days.all { it.exercises.size <= 6 }, "$days Tage")
            assertTrue(all(b).sumOf { it.sets } < all(a).sumOf { it.sets }, "$days Tage: weniger Sätze")
            assertTrue(all(b).all { it.rule == ProgressionRule.DOUBLE_PROGRESSION })
            assertTrue(b.weeks.first().days.none { d -> d.name.startsWith("Push") || d.name.startsWith("Pull") })
            assertTrue(b.notes.any { "Anfänger" in it })
        }
    }

    @Test fun beginnerFallsBackWhenGymOnlyHasBarbell() {
        val p = PlanGenerator.generate(GeneratorInput(ProgramGoal.STRENGTH, 3, 60, 4, experience = Experience.BEGINNER), gym(Equipment.BARBELL))
        assertTrue(all(p).isNotEmpty())
    }

    @Test fun printSamplePlans() {
        for ((goal, days, exp) in listOf(
            Triple(ProgramGoal.HYPERTROPHY, 4, Experience.ADVANCED), Triple(ProgramGoal.STRENGTH, 3, Experience.ADVANCED),
            Triple(ProgramGoal.POWERBUILDING, 5, Experience.ADVANCED), Triple(ProgramGoal.HYPERTROPHY, 3, Experience.BEGINNER),
            Triple(ProgramGoal.STRENGTH, 4, Experience.BEGINNER),
        )) {
            val p = PlanGenerator.generate(GeneratorInput(goal, days, 60, 5, focus = setOf(Muscle.CHEST), experience = exp), fullGym)
            println("== ${p.name}")
            p.weeks.first().days.forEach { d -> println("  ${d.name}: " + d.exercises.joinToString { "${it.name} ${it.sets}×${it.repsMin}-${it.repsMax}@${it.targetRir}" }) }
            println("  Volumen: " + p.weeklySets.entries.sortedBy { it.key.ordinal }.joinToString { "${it.key.label} ${it.value}" })
            p.notes.forEach { println("  - $it") }
        }
    }
}
