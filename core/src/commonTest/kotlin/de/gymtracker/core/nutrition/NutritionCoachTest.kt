package de.gymtracker.core.nutrition

import de.gymtracker.core.health.BodyDay
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.StrengthSet
import de.gymtracker.core.stats.Sex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NutritionCoachTest {
    private val today = 20_000L
    private val man = EnergyProfile(Sex.MALE, 30, 180.0, 80.0)
    private val formula = EnergyNeeds.formulaMaintenance(man, ActivityLevel.MODERATE, 0) // 2848

    private fun input(
        goal: PhaseType,
        kgPerDay: Double,
        eaten: Double,
        current: Int,
        fat: (Int) -> Double? = { null },
        strength: List<StrengthSet> = emptyList(),
        lastCheckIn: Long? = today - 7,
    ) = CoachInput(
        today = today,
        profile = man,
        activity = ActivityLevel.MODERATE,
        trainingsPerWeek = 0,
        goal = goal,
        goalSinceDay = today - 60,
        current = EnergyNeeds.withMacros(man, current, 2850, goal),
        lastCheckInDay = lastCheckIn,
        body = (0..59).map { BodyDay(today - it, 80 - kgPerDay * it, fat(it)) },
        intake = (1..59).associate { today - it to eaten },
        strength = strength,
    )

    /** Zwei Trainings vor vier bis acht Wochen, zwei in den letzten vier, mit Gewichtsänderung in %. */
    private fun lifts(changePercent: Double) = listOf(50L, 40L, 20L, 5L).map { ago ->
        StrengthSet(1, "Bankdrücken", today - ago, if (ago > 28) 100.0 else 100.0 * (1 + changePercent / 100), 5, 1)
    }

    @Test
    fun waitsAWeekBetweenCheckIns() {
        val r = NutritionCoach.review(input(PhaseType.CUT, -0.08, 2200.0, 2200, lastCheckIn = today - 6))
        assertEquals(CheckInStatus.NOT_DUE, r.status)
        assertEquals(1, r.dueInDays)
        assertEquals("Nächster Check-in morgen.", r.headline)
    }

    @Test
    fun goalChangeRestartsTheWeek() {
        val r = NutritionCoach.review(input(PhaseType.CUT, -0.08, 2200.0, 2200).copy(goalSinceDay = today - 2, lastCheckInDay = today - 9))
        assertEquals(5, r.dueInDays)
    }

    @Test
    fun missingDataNeverChangesTheTarget() {
        val r = NutritionCoach.review(input(PhaseType.CUT, -0.08, 2200.0, 2200).copy(intake = emptyMap()))
        assertEquals(CheckInStatus.NEEDS_DATA, r.status)
        assertNull(r.proposal)
        assertTrue(r.reasons.any { "protokolliert: 0 %" in it })
    }

    @Test
    fun onTrackKeepsTarget() {
        // 0,08 kg/Tag = 0,7 %/Woche: genau im Plan, Bedarf 2230 + 616
        val r = NutritionCoach.review(input(PhaseType.CUT, -0.08, 2230.0, 2230))
        assertEquals(CheckInStatus.KEEP, r.status)
        assertEquals(2230, assertNotNull(r.proposal).kcal)
        assertTrue("0,56 kg (0,7 %)" in r.reasons.first(), r.reasons.first())
    }

    @Test
    fun stalledCutLowersCaloriesInCappedSteps() {
        val r = NutritionCoach.review(input(PhaseType.CUT, 0.0, 2400.0, 2400))
        assertEquals(CheckInStatus.CHANGE, r.status)
        assertEquals(2150, assertNotNull(r.proposal).kcal)
        assertEquals("Iss etwas weniger: 2.150 kcal pro Tag.", r.headline)
        assertTrue(r.reasons.any { "höchstens 250" in it })
    }

    @Test
    fun strengthLossSlowsTheCut() {
        val same = input(PhaseType.CUT, -0.08, 2230.0, 2230)
        val strong = NutritionCoach.review(same.copy(strength = lifts(0.0)))
        val weak = NutritionCoach.review(same.copy(strength = lifts(-6.0)))
        assertEquals(CheckInStatus.KEEP, strong.status)
        assertEquals(CheckInStatus.CHANGE, weak.status)
        assertTrue(weak.proposal!!.kcal > strong.proposal!!.kcal)
        assertTrue(weak.reasons.any { "Kraft ist um 6,0 % gefallen" in it })
    }

    @Test
    fun bulkWithFatGainAndNoStrengthShrinksSurplus() {
        val fat = { ago: Int -> if (ago < 28) 17.0 else 15.0 }
        val base = input(PhaseType.BULK, 0.04, 3150.0, 3150, fat = fat)
        val flat = NutritionCoach.review(base.copy(strength = lifts(0.0)))
        val gaining = NutritionCoach.review(base.copy(strength = lifts(5.0)))
        assertTrue(flat.reasons.any { "Körperfett ist um 2,0 Prozentpunkte" in it }, flat.reasons.toString())
        assertTrue(gaining.reasons.any { "Überschuss kommt an" in it })
        assertTrue(flat.proposal!!.kcal < gaining.proposal!!.kcal)
    }

    @Test
    fun bulkOnTrackWithoutStrengthDoesNotJustAddFood() {
        val r = NutritionCoach.review(input(PhaseType.BULK, 0.0286, 3070.0, 3070, strength = lifts(0.0)))
        assertEquals(CheckInStatus.KEEP, r.status)
        assertTrue(r.reasons.any { "Mehr Kalorien lösen das nicht" in it })
    }

    @Test
    fun cutIsSuspendedForUnderweight() {
        val thin = man.copy(weightKg = 55.0)
        val i = input(PhaseType.CUT, 0.0, 2200.0, 2200).copy(profile = thin, body = (0..59).map { BodyDay(today - it, 55.0, null) })
        val r = NutritionCoach.review(i)
        assertTrue(r.reasons.any { "BMI" in it })
        assertTrue(r.proposal!!.kcal >= 2200)
    }

    @Test
    fun followingTheCoachConvergesToTheTargetRate() {
        // Simulierter Mensch mit 400 kcal weniger Bedarf als die Formel sagt.
        val trueNeed = formula - 400
        var weight = 80.0
        val body = mutableListOf<BodyDay>()
        val intake = mutableMapOf<Long, Double>()
        var target = EnergyNeeds.target(man, formula, PhaseType.CUT)
        var last: Long? = null
        val start = 0L
        for (day in start..120L) {
            body += BodyDay(day, weight, null)
            val r = NutritionCoach.review(
                CoachInput(day, man.copy(weightKg = weight), ActivityLevel.MODERATE, 0, PhaseType.CUT, start, target, last, body, intake),
            )
            if (r.proposal != null) { target = r.proposal!!; last = day }
            intake[day] = target.kcal.toDouble()
            weight += (target.kcal - trueNeed) / EnergyNeeds.KCAL_PER_KG
        }
        val rate = (body[120].weightKg!! - body[92].weightKg!!) / 4 / body[92].weightKg!! * 100
        assertEquals(-0.7, rate, 0.1)
    }
}
