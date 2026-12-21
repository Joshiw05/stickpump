package de.gymtracker.core.nutrition

import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.stats.Sex
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EnergyNeedsTest {
    private val man = EnergyProfile(Sex.MALE, 30, 180.0, 80.0)
    private val woman = EnergyProfile(Sex.FEMALE, 30, 165.0, 60.0)

    @Test
    fun mifflinMatchesPublishedFormula() {
        assertEquals(1780.0, EnergyNeeds.restingKcal(man), 0.01) // 800 + 1125 - 150 + 5
        assertEquals(1320.25, EnergyNeeds.restingKcal(woman), 0.01) // 600 + 1031,25 - 150 - 161
    }

    @Test
    fun bodyFatSwitchesToCunningham() {
        assertEquals(500 + 22 * 68.0, EnergyNeeds.restingKcal(man.copy(bodyFatPercent = 15.0)), 0.01)
        assertEquals(1780.0, EnergyNeeds.restingKcal(man.copy(bodyFatPercent = 1.0)), 0.01, "unplausibler Messwert zählt nicht")
    }

    @Test
    fun goalsShiftMaintenanceByRate() {
        val m = 2800.0
        assertEquals(2800, EnergyNeeds.target(man, m, PhaseType.MAINTAIN).kcal)
        assertEquals(2180, EnergyNeeds.target(man, m, PhaseType.CUT).kcal) // 80 kg * 0,7 % * 7700 / 7 = 616
        assertEquals(3110, EnergyNeeds.target(man, m, PhaseType.BULK).kcal) // 308
    }

    @Test
    fun macrosAddUpAndFollowGoal() {
        val cut = EnergyNeeds.target(man, 2800.0, PhaseType.CUT)
        assertEquals(176, cut.proteinG)
        assertEquals(144, EnergyNeeds.target(man, 2800.0, PhaseType.BULK).proteinG)
        for (t in listOf(cut, EnergyNeeds.target(woman, 1500.0, PhaseType.CUT))) {
            assertEquals(t.kcal.toDouble(), t.proteinG * 4.0 + t.carbsG * 4 + t.fatG * 9, 8.0)
        }
    }

    @Test
    fun proteinIsCappedForHighBmi() {
        val heavy = man.copy(weightKg = 140.0)
        assertEquals(214, EnergyNeeds.target(heavy, 3300.0, PhaseType.CUT).proteinG) // 30 * 1,8² = 97,2 kg
    }

    @Test
    fun guardrailsLimitDeficit() {
        val heavy = EnergyNeeds.target(man.copy(weightKg = 140.0), 3000.0, PhaseType.CUT)
        assertEquals(2250, heavy.kcal)
        assertTrue(TargetLimit.MAX_DEFICIT in heavy.limits)

        val small = EnergyNeeds.target(woman, 1450.0, PhaseType.CUT)
        assertEquals(1200, small.kcal)
        assertTrue(TargetLimit.MIN_KCAL in small.limits)

        // Bedarf unter der Untergrenze: kein erzwungener Überschuss.
        assertEquals(1100, EnergyNeeds.target(woman, 1100.0, PhaseType.CUT).kcal)
    }

    @Test
    fun noDeficitForUnderweightOrMinors() {
        val thin = EnergyNeeds.target(man.copy(weightKg = 55.0), 2300.0, PhaseType.CUT)
        assertEquals(2300, thin.kcal)
        assertEquals(setOf(TargetLimit.UNDERWEIGHT), thin.limits)
        val teen = EnergyNeeds.target(man.copy(ageYears = 16), 2900.0, PhaseType.CUT)
        assertEquals(2900, teen.kcal)
        assertEquals(setOf(TargetLimit.MINOR), teen.limits)
        assertTrue(EnergyNeeds.target(man.copy(ageYears = 16), 2900.0, PhaseType.BULK).kcal > 2900)
    }

    @Test
    fun implausibleProfilesAreRejected() {
        assertFailsWith<IllegalArgumentException> { man.copy(heightCm = 18.0) }
        assertFailsWith<IllegalArgumentException> { man.copy(ageYears = 5) }
        assertFailsWith<IllegalArgumentException> { man.copy(weightKg = Double.NaN) }
    }
}
