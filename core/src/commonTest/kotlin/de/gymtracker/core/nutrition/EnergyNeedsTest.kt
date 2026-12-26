package de.gymtracker.core.nutrition

import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.stats.Sex
import kotlin.test.Test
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
    fun trainingCountsOnceOnTopOfDailyLife() {
        assertEquals(1780 * 1.4, EnergyNeeds.formulaMaintenance(man, ActivityLevel.LOW, 0), 0.01)
        assertEquals(1780 * 1.4 + 80 * 3.0 * 5 / 7, EnergyNeeds.formulaMaintenance(man, ActivityLevel.LOW, 5), 0.01)
        assertFailsWith<IllegalArgumentException> { EnergyNeeds.formulaMaintenance(man, ActivityLevel.LOW, 8) }
    }

    /** Rückmeldung aus 4.0.0: Bürojob mit 5 Trainings ergab über "Aktiv" 3.870 kcal. */
    @Test
    fun officeJobWithFiveTrainingsMatchesMeasuredReference() {
        val p = man.copy(weightKg = 82.0)
        val target = EnergyNeeds.target(p, EnergyNeeds.formulaMaintenance(p, ActivityLevel.LOW, 5), PhaseType.BULK)
        assertEquals(2700, target.maintenanceKcal)
        assertEquals(2920, target.kcal)
        // National Academies 2023, Männer ab 19, "inactive" (PAL unter 1,53), aus Messungen mit doppelt markiertem Wasser
        val reference = 753.07 - 10.83 * 30 + 6.50 * 180 + 14.10 * 82
        assertEquals(reference, target.maintenanceKcal.toDouble(), 100.0)
    }

    @Test
    fun goalsShiftMaintenanceByRate() {
        val m = 2800.0
        assertEquals(2800, EnergyNeeds.target(man, m, PhaseType.MAINTAIN).kcal)
        assertEquals(2180, EnergyNeeds.target(man, m, PhaseType.CUT).kcal) // 80 kg * 0,7 % * 7700 / 7 = 616
        assertEquals(3020, EnergyNeeds.target(man, m, PhaseType.BULK).kcal) // 220
    }

    @Test
    fun macrosAddUpAndFollowGoal() {
        val cut = EnergyNeeds.target(man, 2800.0, PhaseType.CUT)
        assertEquals(176, cut.proteinG)
        assertEquals(160, EnergyNeeds.target(man, 2800.0, PhaseType.BULK).proteinG) // 2,0 g/kg
        for (t in listOf(cut, EnergyNeeds.target(woman, 1500.0, PhaseType.CUT))) {
            assertEquals(t.kcal.toDouble(), t.proteinG * 4.0 + t.carbsG * 4 + t.fatG * 9, 8.0)
        }
    }

    @Test
    fun macrosForBulkAndMaintainUseTwoGramsProteinAndThirtyPercentFat() {
        val p = man.copy(weightKg = 82.4)
        val bulk = EnergyNeeds.withMacros(p, 3420, 3190, PhaseType.BULK)
        assertEquals(165, bulk.proteinG) // 2,0 g/kg
        assertEquals(114, bulk.fatG) // 30 % von 3.420 kcal
        assertEquals(434, bulk.carbsG)
        assertEquals(bulk, EnergyNeeds.withMacros(p, 3420, 3190, PhaseType.MAINTAIN))
        val cut = EnergyNeeds.withMacros(p, 2400, 3000, PhaseType.CUT)
        assertEquals(181, cut.proteinG) // 2,2 g/kg bleibt
        assertEquals(67, cut.fatG) // 25 % bleibt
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
