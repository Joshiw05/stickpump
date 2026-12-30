package de.gymtracker.core.nutrition

import de.gymtracker.core.health.BodyDay
import kotlin.test.Test
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NeedEstimatorTest {
    private val today = 20_000L

    private fun weights(kgPerDay: Double, days: Int = 28, step: Int = 1, noise: (Int) -> Double = { 0.0 }) =
        (0 until days step step).map { BodyDay(today - days + 1 + it, 80 + kgPerDay * it + noise(it), null) }

    private fun intake(kcal: Double, days: Int = 28) = (1..days).associate { today - it to kcal }

    private fun run(
        weights: List<BodyDay>,
        intake: Map<Long, Double>,
        formula: Double = 2500.0,
        since: Long = today - 100,
    ) = NeedEstimator.estimate(formula, 1780.0, weights, intake, since, today)

    private fun ready(r: NeedResult) = assertIs<NeedResult.Ready>(r).estimate

    @Test
    fun losingWeightMeansNeedIsAboveIntake() {
        // 0,07 kg/Tag * 7700 = 539 kcal Defizit, wahrer Bedarf 2739
        val e = ready(run(weights(-0.07), intake(2200.0)))
        assertEquals(-0.49, e.trendKgPerWeek, 0.001)
        assertTrue(e.dataShare > 0.8, "Anteil ${e.dataShare}")
        assertTrue(e.kcal in 2690.0..2739.0, "Bedarf ${e.kcal}")
    }

    @Test
    fun fewerWeighInsTrustTheFormulaMore() {
        val dense = ready(run(weights(-0.07), intake(2200.0)))
        val sparse = ready(run(weights(-0.07, days = 16, step = 3), intake(2200.0)))
        assertEquals(6, sparse.weighDays)
        assertTrue(sparse.dataShare < dense.dataShare)
        assertTrue(sparse.kcal < dense.kcal, "näher an der Formel (2500)")
    }

    @Test
    fun realisticNoiseStaysClose() {
        // Statistisch über viele Verläufe: mittlerer Fehler klein, auch wenn die Formel 400 kcal daneben liegt.
        val errors = (1..200).map { seed ->
            val r = Random(seed)
            val w = weights(-0.05) { (r.nextDouble() - 0.5) * 2 }
            val food = (1..28).associate { today - it to 2300 + (r.nextDouble() - 0.5) * 800 }
            abs(ready(run(w, food, formula = 2285.0)).kcal - 2685)
        }
        assertTrue(errors.average() < 130, "mittlerer Fehler ${errors.average()}")
    }

    @Test
    fun missingDataIsReported() {
        val none = assertIs<NeedResult.NotEnough>(run(emptyList(), emptyMap())).missing
        assertTrue(none.needsWeights && none.needsLogging)
        val noFood = assertIs<NeedResult.NotEnough>(run(weights(0.0), intake(2500.0, days = 10))).missing
        assertTrue(!noFood.needsWeights && noFood.needsLogging)
        val short = assertIs<NeedResult.NotEnough>(run(weights(0.0, days = 10), intake(2500.0))).missing
        assertTrue(short.needsWeights)
    }

    @Test
    fun loggedShareCountsAllDaysUntilYesterdayNotOnlyBetweenWeighings() {
        // Gewogen nur bis vor 10 Tagen, protokolliert jeden Tag.
        val w = weights(0.0).filter { it.day in today - 14..today - 10 }
        val m = assertIs<NeedResult.NotEnough>(run(w, intake(2500.0))).missing
        assertEquals(1.0, m.loggedShare, 0.001)
    }

    @Test
    fun settleDaysAreReportedAfterGoalChange() {
        fun left(since: Long) = assertIs<NeedResult.NotEnough>(run(weights(0.0), intake(2500.0), since = since)).missing.settleDaysLeft
        assertEquals(8, left(today))
        assertEquals(1, left(today - 7))
        assertEquals(0, left(today - 8))
    }

    @Test
    fun firstWeekAfterGoalChangeIsIgnored() {
        val since = today - 24
        // Wassersturz in den ersten 7 Tagen, danach stabil.
        val w = (0..24).map { BodyDay(since + it, if (it < 7) 83.0 - it * 0.4 else 80.0, null) }
        val e = ready(run(w, intake(2500.0), since = since))
        assertEquals(0.0, e.trendKgPerWeek, 0.001)
        assertIs<NeedResult.NotEnough>(run(w, intake(2500.0), since = today - 15))
    }

    @Test
    fun incompleteDaysTypingErrorsAndTodayDoNotCount() {
        val clean = ready(run(weights(0.0), intake(2500.0)))
        val food = intake(2500.0) + mapOf(today to 300.0, today - 5 to 400.0)
        val w = weights(0.0).map { if (it.day == today - 3) it.copy(weightKg = 8.0) else it }
        val dirty = ready(run(w, food))
        assertEquals(clean.meanIntakeKcal, dirty.meanIntakeKcal, 0.001)
        assertEquals(27, dirty.weighDays)
        assertEquals(clean.kcal, dirty.kcal, 5.0)
    }

    @Test
    fun resultStaysPhysiological() {
        val e = ready(run(weights(-0.4), intake(3500.0)))
        assertEquals(1780.0 * 2.6, e.kcal, 0.01)
    }
}
