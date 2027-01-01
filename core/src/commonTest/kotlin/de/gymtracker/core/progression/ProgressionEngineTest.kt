package de.gymtracker.core.progression

import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.gym.StackSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ProgressionRule.DOUBLE_PROGRESSION
import de.gymtracker.core.model.ProgressionRule.LINEAR
import de.gymtracker.core.model.ProgressionRule.NONE
import de.gymtracker.core.model.ProgressionRule.RIR_AUTOREGULATED
import de.gymtracker.core.progression.ProgressionAction.DECREASE_WEIGHT
import de.gymtracker.core.progression.ProgressionAction.DELOAD
import de.gymtracker.core.progression.ProgressionAction.HOLD
import de.gymtracker.core.progression.ProgressionAction.INCREASE_REPS
import de.gymtracker.core.progression.ProgressionAction.INCREASE_WEIGHT
import de.gymtracker.core.progression.ProgressionAction.REPEAT
import de.gymtracker.core.progression.ProgressionAction.START
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressionEngineTest {
    private val barbell = GymLoadGrid(Equipment.BARBELL, GymLoadSpec())
    private fun s(vararg sets: Triple<Double, Int, Int?>) = SessionPerformance(sets.map { PerformedSet(it.first, it.second, it.third) })
    private fun same(n: Int, w: Double, reps: Int, rir: Int? = 2) = SessionPerformance(List(n) { PerformedSet(w, reps, rir) })

    private val strength = ProgressionTarget(sets = 3, repsMin = 5, repsMax = 5, targetRir = 2)
    private val hyper = ProgressionTarget(sets = 3, repsMin = 8, repsMax = 12, targetRir = 2)

    @Test fun firstTimeHasNoWeight() {
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, emptyList(), barbell)
        assertEquals(START, r.action)
        assertEquals(0.0, r.weightKg)
        assertEquals(listOf(8, 8, 8), r.reps)
        assertTrue("8–12" in r.reason)
    }

    @Test fun linearIncreasesWhenAllSetsDone() {
        val r = ProgressionEngine.suggest(LINEAR, strength, listOf(same(3, 100.0, 5)), barbell)
        assertEquals(INCREASE_WEIGHT, r.action)
        assertEquals(102.5, r.weightKg)
        assertEquals(listOf(5, 5, 5), r.reps)
        assertTrue("100 kg → 102,5 kg" in r.reason, r.reason)
    }

    @Test fun linearHoldsWhenSetsMissingOrTooHard() {
        assertEquals(HOLD, ProgressionEngine.suggest(LINEAR, strength, listOf(same(2, 100.0, 5)), barbell).action)
        val hard = ProgressionEngine.suggest(LINEAR, strength, listOf(same(3, 100.0, 5, rir = 0)), barbell)
        assertEquals(HOLD, hard.action)
        assertEquals(100.0, hard.weightKg)
    }

    @Test fun easySetTodayRaisesTheRemainingSets() {
        val target = ProgressionTarget(sets = 2, repsMin = 8, repsMax = 12)
        val base = ProgressionEngine.suggest(DOUBLE_PROGRESSION, target, listOf(s(Triple(100.0, 7, null), Triple(100.0, 8, null))), barbell)
        fun after(vararg sets: Pair<Double, Int>) =
            ProgressionEngine.withinWorkout(DOUBLE_PROGRESSION, target, base, sets.map { PerformedSet(it.first, it.second) }, barbell)
        assertEquals(100.0, base.weightKg)
        assertEquals(base, after())
        val up = after(100.0 to 12)
        assertEquals(INCREASE_WEIGHT, up.action)
        assertEquals(110.0, up.weightKg)
        assertEquals(listOf(8, 8), up.reps)
        // Im Rahmen des Plans, leichter als geplant oder nach der Erhöhung zu schwer: Es bleibt beim Vorschlag.
        for (same in listOf(after(100.0 to 9), after(60.0 to 12), after(100.0 to 12, 110.0 to 6))) assertEquals(base, same)
        // Ein geschafftes höheres Gewicht bleibt stehen.
        assertEquals(110.0, after(100.0 to 12, 110.0 to 9).weightKg)
        val deload = ProgressionEngine.suggest(DOUBLE_PROGRESSION, target, listOf(same(2, 100.0, 8)), barbell, deloadWeek = true)
        assertEquals(deload, ProgressionEngine.withinWorkout(DOUBLE_PROGRESSION, target, deload, listOf(PerformedSet(90.0, 15)), barbell))
    }

    @Test fun tooEasyGivesDoubleStep() {
        val r = ProgressionEngine.suggest(LINEAR, strength, listOf(same(3, 100.0, 5, rir = 4)), barbell)
        assertEquals(105.0, r.weightKg)
        assertTrue("doppelter Schritt" in r.reason)
    }

    @Test fun missedMinimumHoldsThenDecreasesSecondTime() {
        val miss = s(Triple(100.0, 5, 2), Triple(100.0, 4, 1), Triple(100.0, 3, 0))
        val once = ProgressionEngine.suggest(LINEAR, strength, listOf(miss, same(3, 97.5, 5)), barbell)
        assertEquals(HOLD, once.action)
        assertEquals(100.0, once.weightKg)
        val twice = ProgressionEngine.suggest(LINEAR, strength, listOf(miss, miss, same(3, 97.5, 5)), barbell)
        assertEquals(DECREASE_WEIGHT, twice.action)
        assertEquals(97.5, twice.weightKg)
    }

    @Test fun doubleProgressionAddsRepsThenWeight() {
        val mid = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(s(Triple(60.0, 10, 2), Triple(60.0, 9, 2), Triple(60.0, 8, 2))), barbell)
        assertEquals(INCREASE_REPS, mid.action)
        assertEquals(60.0, mid.weightKg)
        assertEquals(listOf(11, 10, 9), mid.reps)

        val top = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 60.0, 12)), barbell)
        assertEquals(INCREASE_WEIGHT, top.action)
        assertEquals(62.5, top.weightKg)
        assertEquals(listOf(8, 8, 8), top.reps)

        val capped = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(s(Triple(60.0, 12, 2), Triple(60.0, 12, 2), Triple(60.0, 11, 2))), barbell)
        assertEquals(listOf(12, 12, 12), capped.reps)
    }

    @Test fun doubleProgressionDoesNotIncreaseWhenTooHard() {
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 60.0, 12, rir = 0)), barbell)
        assertEquals(HOLD, r.action)
        assertEquals(listOf(12, 12, 12), r.reps)
    }

    @Test fun incompleteSetCountBlocksWeightJump() {
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(2, 60.0, 12)), barbell)
        assertEquals(INCREASE_REPS, r.action)
        assertEquals(60.0, r.weightKg)
        assertTrue("Nur 2 von 3" in r.reason)
    }

    @Test fun suggestionsRespectStack() {
        val stack = GymLoadGrid(Equipment.MACHINE, GymLoadSpec(), StackSpec(10.0, 100.0, 10.0))
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 50.0, 12)), stack)
        assertEquals(60.0, r.weightKg)
        val atMax = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 100.0, 12)), stack)
        assertEquals(HOLD, atMax.action)
        assertTrue("kein höheres Gewicht" in atMax.reason)
    }

    @Test fun dumbbellsUseTheirGrid() {
        val db = GymLoadGrid(Equipment.DUMBBELL, GymLoadSpec(dumbbellStepKg = 2.0))
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 24.0, 12)), db)
        assertEquals(26.0, r.weightKg)
    }

    @Test fun noneRepeats() {
        val r = ProgressionEngine.suggest(NONE, hyper, listOf(s(Triple(40.0, 10, null), Triple(40.0, 15, null))), barbell)
        assertEquals(REPEAT, r.action)
        assertEquals(40.0, r.weightKg)
        assertEquals(listOf(10, 12, 12), r.reps, "auf den Bereich begrenzt, fehlende Sätze wie der letzte")
    }

    @Test fun autoregulatedUsesEstimated1Rm() {
        // 100 × 8 @ RIR 2 → 1RM = 100 × (1 + 10/30) = 133,3; Ziel 10 Wdh. @ RIR 2 → 133,3 / 1,4 = 95,2 → 95
        val r = ProgressionEngine.suggest(RIR_AUTOREGULATED, hyper, listOf(same(3, 100.0, 8)), barbell)
        assertEquals(DECREASE_WEIGHT, r.action)
        assertEquals(95.0, r.weightKg)
        assertEquals(listOf(10, 10, 10), r.reps)
        assertTrue("geschätztes 1RM 133,33 kg" in r.reason, r.reason)

        // Viel leichter als gedacht → Steigerung, aber auf +10 % begrenzt
        val big = ProgressionEngine.suggest(RIR_AUTOREGULATED, hyper, listOf(same(3, 100.0, 15, rir = 4)), barbell)
        assertEquals(INCREASE_WEIGHT, big.action)
        assertEquals(110.0, big.weightKg)
        assertTrue("begrenzt" in big.reason)
    }

    @Test fun autoregulatedAssumesRirWhenMissing() {
        val r = ProgressionEngine.suggest(RIR_AUTOREGULATED, hyper, listOf(same(3, 100.0, 10, rir = null)), barbell)
        assertEquals(HOLD, r.action)
        assertTrue("angenommen" in r.reason)
    }

    @Test fun bodyweightProgressesRepsOnly() {
        val r = ProgressionEngine.suggest(LINEAR, hyper, listOf(same(3, 0.0, 9)), barbell)
        assertEquals(INCREASE_REPS, r.action)
        assertEquals(0.0, r.weightKg)
        assertEquals(listOf(10, 10, 10), r.reps)
        val top = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 0.0, 12)), barbell)
        assertEquals(HOLD, top.action)
        assertTrue("Zusatzgewicht" in top.reason)
    }

    @Test fun deloadWeekLightensAndHalvesSets() {
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, ProgressionTarget(4, 6, 10, 2), listOf(same(4, 100.0, 8)), barbell, deloadWeek = true)
        assertEquals(DELOAD, r.action)
        assertEquals(90.0, r.weightKg)
        assertEquals(2, r.sets)
        assertEquals(4, r.targetRir)
        assertTrue("Deload-Woche" in r.reason)
    }

    @Test fun afterDeloadWeekContinuesFromLastNormalWorkout() {
        val light = same(2, 90.0, 6, rir = 4).copy(deload = true)
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, ProgressionTarget(4, 6, 10, 2), listOf(light, same(4, 100.0, 8)), barbell)
        assertEquals(INCREASE_REPS, r.action)
        assertEquals(100.0, r.weightKg)
        assertEquals(List(4) { 9 }, r.reps)
        // Zweites Training derselben Deload-Woche: 90 % vom Arbeitsgewicht, nicht 90 % von 90 %.
        val again = ProgressionEngine.suggest(DOUBLE_PROGRESSION, ProgressionTarget(4, 6, 10, 2), listOf(light, same(4, 100.0, 8)), barbell, deloadWeek = true)
        assertEquals(90.0, again.weightKg)
        // Nach der Deload-Woche löst der Stillstand davor keinen zweiten Deload aus.
        val flat = List(4) { same(3, 100.0, 5) }
        assertTrue(ProgressionEngine.suggest(LINEAR, strength, listOf(light) + flat, barbell).action != DELOAD)
    }

    @Test fun deloadNeverSuggestsMoreThanBefore() {
        // Leichter als die leere 20-kg-Stange trainiert (z. B. mit einer Technikstange).
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 10.0, 10)), barbell, deloadWeek = true)
        assertEquals(10.0, r.weightKg)
    }

    @Test fun deloadNeverKeepsSameWeightOnCoarseGrid() {
        val stack = GymLoadGrid(Equipment.MACHINE, GymLoadSpec(), StackSpec(10.0, 100.0, 10.0))
        val r = ProgressionEngine.suggest(DOUBLE_PROGRESSION, hyper, listOf(same(3, 20.0, 10)), stack, deloadWeek = true)
        assertEquals(10.0, r.weightKg)
    }

    @Test fun stagnationTriggersDeloadButNotAfterOne() {
        val flat = List(4) { same(3, 100.0, 5) }
        assertTrue(ProgressionEngine.isStalled(flat, 2))
        val r = ProgressionEngine.suggest(LINEAR, strength, flat, barbell)
        assertEquals(DELOAD, r.action)
        assertEquals(90.0, r.weightKg)
        assertTrue("Seit 3 Trainings" in r.reason)

        // Direkt nach einem Deload (Gewicht gesunken) ist es keine Stagnation
        val afterDeload = listOf(same(3, 100.0, 5), same(3, 100.0, 5), same(2, 90.0, 5), same(3, 100.0, 5))
        assertFalse(ProgressionEngine.isStalled(afterDeload, 2))
        // Steigende Wiederholungen sind Fortschritt
        val reps = listOf(same(3, 60.0, 11), same(3, 60.0, 10), same(3, 60.0, 9), same(3, 60.0, 8))
        assertFalse(ProgressionEngine.isStalled(reps, 2))
        // Zu wenig Verlauf
        assertFalse(ProgressionEngine.isStalled(flat.take(3), 2))
        // NONE ignoriert Stagnation
        assertEquals(REPEAT, ProgressionEngine.suggest(NONE, strength, flat, barbell).action)
    }

    @Test fun workWeightIsMostFrequentThenHeavier() {
        assertEquals(100.0, ProgressionEngine.workWeight(s(Triple(100.0, 5, null), Triple(100.0, 5, null), Triple(110.0, 3, null))))
        assertEquals(110.0, ProgressionEngine.workWeight(s(Triple(100.0, 5, null), Triple(110.0, 3, null))))
    }

    @Test fun nonLoadableWorkWeightStepsToGrid() {
        // 101 kg ist mit Standardscheiben nicht ladbar → nächster ladbarer darüber
        val r = ProgressionEngine.suggest(LINEAR, strength, listOf(same(3, 101.0, 5)), barbell)
        assertEquals(102.5, r.weightKg)
    }
}
