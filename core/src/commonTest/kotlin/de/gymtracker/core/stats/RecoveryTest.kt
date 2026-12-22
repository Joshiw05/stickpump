package de.gymtracker.core.stats

import de.gymtracker.core.model.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecoveryTest {
    private val now = 1_800_000_000_000L
    private val h = 3_600_000L
    private fun sets(m: Muscle, n: Int, hoursAgo: Long, weight: Double = 1.0) = List(n) { RecoverySet(m, weight, now - hoursAgo * h) }

    @Test
    fun largeMusclesRecoverSlower() {
        assertEquals(72.0, Recovery.recoveryHours(Muscle.QUADS))
        assertEquals(60.0, Recovery.recoveryHours(Muscle.TRAPS))
        assertEquals(48.0, Recovery.recoveryHours(Muscle.BICEPS))
        // Gleiche Sätze vor 36 h: Bizeps (48 h) ist weiter erholt als Quadrizeps (72 h).
        val s = sets(Muscle.QUADS, 6, 36) + sets(Muscle.BICEPS, 6, 36)
        assertEquals(0.5, Recovery.fatigue(Muscle.QUADS, s, now), 1e-9)
        assertEquals(0.25, Recovery.fatigue(Muscle.BICEPS, s, now), 1e-9)
    }

    @Test
    fun statusFollowsDecay() {
        val chest = sets(Muscle.CHEST, 4, 1)
        assertEquals(RecoveryStatus.FATIGUED, Recovery.compute(chest, now).getValue(Muscle.CHEST).status)
        assertEquals(RecoveryStatus.RECOVERING, Recovery.compute(sets(Muscle.CHEST, 4, 30), now).getValue(Muscle.CHEST).status)
        assertEquals(RecoveryStatus.RECOVERED, Recovery.compute(sets(Muscle.CHEST, 4, 70), now).getValue(Muscle.CHEST).status)
        assertEquals(RecoveryStatus.RECOVERED, Recovery.compute(sets(Muscle.CHEST, 4, 100), now).getValue(Muscle.CHEST).status, "nach 72 h erholt, aber in 7 Tagen trainiert")
    }

    @Test
    fun secondaryCountsHalfAndUntrainedIsGrey() {
        val s = sets(Muscle.CHEST, 4, 2) + sets(Muscle.TRICEPS, 4, 2, weight = 0.5)
        val r = Recovery.compute(s, now)
        assertEquals(4 * (1 - 2.0 / 72) / 6, Recovery.fatigue(Muscle.CHEST, s, now), 1e-9)
        assertEquals(4 * 0.5 * (1 - 2.0 / 48) / 6, Recovery.fatigue(Muscle.TRICEPS, s, now), 1e-9)
        assertEquals(RecoveryStatus.UNTRAINED, r.getValue(Muscle.CALVES).status)
        // Älter als 7 Tage zählt nicht mehr.
        assertEquals(RecoveryStatus.UNTRAINED, Recovery.compute(sets(Muscle.CALVES, 10, 8 * 24), now).getValue(Muscle.CALVES).status)
        // Sätze in der Zukunft werden ignoriert.
        assertEquals(RecoveryStatus.UNTRAINED, Recovery.compute(sets(Muscle.CALVES, 3, -5), now).getValue(Muscle.CALVES).status)
    }

    @Test
    fun fatigueIsCappedAndHoursUntilRecovered() {
        val r = Recovery.compute(sets(Muscle.QUADS, 20, 0), now).getValue(Muscle.QUADS)
        assertEquals(1.0, r.fatigue)
        assertTrue(r.hoursUntilRecovered in 1..72)
        // 6 Sätze gerade eben: Ermüdung 1,0 → unter 0,15 nach > 85 % von 72 h.
        val q = Recovery.compute(sets(Muscle.QUADS, 6, 0), now).getValue(Muscle.QUADS)
        assertEquals(62, q.hoursUntilRecovered)
        assertEquals(0, Recovery.compute(sets(Muscle.QUADS, 1, 60), now).getValue(Muscle.QUADS).hoursUntilRecovered)
    }
}
