package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PhaseLoadTest {
    private val cut = PhaseSpan(0, 14, PhaseType.CUT)
    private val bulk = PhaseSpan(14, 42, PhaseType.BULK)
    private val sessions = listOf(
        SessionLoad(1, 8_000.0, 12), SessionLoad(8, 10_000.0, 14), // Diät: 2 Wochen
        SessionLoad(14, 10_000.0, 12), SessionLoad(20, 12_000.0, 15), SessionLoad(30, 14_000.0, 16), SessionLoad(41, 16_000.0, 18), // Aufbau: 4 Wochen
        SessionLoad(99, 5_000.0, 5), // außerhalb
    )

    @Test fun sumsPerPhaseAndNormalizesPerWeek() {
        val a = PhaseLoads.of(cut, sessions)
        assertEquals(2, a.sessions)
        assertEquals(18_000.0, a.totalKg)
        assertEquals(9_000.0, a.kgPerWeek, 1e-9)
        assertEquals(9_000.0, a.kgPerSession!!, 1e-9)
        val b = PhaseLoads.of(bulk, sessions)
        assertEquals(4, b.sessions)
        assertEquals(52_000.0, b.totalKg)
        assertEquals(13_000.0, b.kgPerWeek, 1e-9)
        assertEquals(1.0, b.sessionsPerWeek, 1e-9)
        assertEquals(61, b.workingSets)
    }

    @Test fun phaseBoundaryIsHalfOpen() {
        assertEquals(1, PhaseLoads.of(cut, sessions).sessions - 1) // Tag 14 gehört zur zweiten Phase
        assertEquals(4, PhaseLoads.of(bulk, sessions).sessions)
    }

    @Test fun changePercentComparesWeeklyVolume() {
        val (a, b) = PhaseLoads.all(listOf(cut, bulk), sessions)
        assertEquals(44.44, PhaseLoads.changePercent(a, b)!!, 0.01)
    }

    @Test fun noChangeWithoutBaselineOrTooShort() {
        val empty = PhaseLoads.of(cut, emptyList())
        assertNull(PhaseLoads.changePercent(empty, PhaseLoads.of(bulk, sessions)))
        assertNull(empty.kgPerSession)
        val short = PhaseLoads.of(PhaseSpan(0, 3, PhaseType.CUT), sessions)
        assertNull(PhaseLoads.changePercent(PhaseLoads.of(bulk, sessions), short))
        assertNotNull(PhaseLoads.changePercent(PhaseLoads.of(cut, sessions), PhaseLoads.of(bulk, sessions)))
    }
}
