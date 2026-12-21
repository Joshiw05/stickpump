package de.gymtracker.ui.body

import de.gymtracker.core.health.ChangeStatus
import de.gymtracker.core.health.PhaseSpan
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.health.StrengthSet
import de.gymtracker.data.body.BodyAnalysisPrefs
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.MetricSource
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyAnalysisStateTest {
    private val dayMs = 86_400_000L
    private val utc = TimeZone.UTC

    /** Diät 86 -> 78 kg über 16 Wochen, dann Aufbau 78 -> 84 kg über 16 Wochen; Körperfett beim Aufbau niedriger. */
    private fun entities(): List<BodyMetricEntity> {
        val out = mutableListOf<BodyMetricEntity>()
        var id = 1L
        for (d in 0 until 224) {
            val w = if (d < 112) 86.0 - 8.0 * d / 112 else 78.0 + 6.0 * (d - 112) / 112
            val bf = if (d < 112) 20.0 - 4.0 * d / 112 else 16.0 + 1.0 * (d - 112) / 112
            out += BodyMetricEntity(id++, d * dayMs + 7 * 3600_000L, w, bf, MetricSource.HEALTH_CONNECT, "hc:$d")
        }
        // isolierter Ausreißer
        out += BodyMetricEntity(id, 50 * dayMs + 9 * 3600_000L, null, 30.0, MetricSource.MANUAL)
        return out
    }

    @Test fun detectsPhasesAndComparesAtSameWeight() {
        val s0 = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(bandCenterKg = 82.0), emptyList(), emptyList(), utc)
        assertEquals(listOf(PhaseType.CUT, PhaseType.BULK), s0.phases.map { it.stats.span.type })
        assertEquals(1, s0.outliers.size)
        assertNull(s0.comparison)

        val s = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(bandCenterKg = 82.0), listOf(1, 0), emptyList(), utc)
        val c = s.comparison!!
        // Diät bei 82 kg: ~18 %, Aufbau bei 82 kg: ~16,7 %
        assertTrue(c.before.bodyFatMean!! > c.after.bodyFatMean!!)
        assertEquals(ChangeStatus.BETTER, c.bodyFat.status)
        assertEquals(ChangeStatus.INSUFFICIENT, c.strength.status)
        assertTrue(c.verdict, c.verdict.endsWith("belegbar besser als damals."))
    }

    @Test fun strengthComesFromBandPeriod() {
        val base = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(bandCenterKg = 82.0), listOf(0, 1), emptyList(), utc)
        val a = base.phases[0].band!!
        val b = base.phases[1].band!!
        val sets = listOf(
            StrengthSet(1, "Kniebeuge", a.firstDay, 100.0, 5, 0), StrengthSet(1, "Kniebeuge", a.firstDay + 2, 100.0, 5, 0),
            StrengthSet(1, "Kniebeuge", b.firstDay, 110.0, 5, 0), StrengthSet(1, "Kniebeuge", b.firstDay + 2, 108.0, 5, 0),
        )
        val s = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(bandCenterKg = 82.0), listOf(0, 1), sets, utc)
        val st = s.comparison!!.strength
        assertEquals(ChangeStatus.BETTER, st.status)
        assertEquals(10.0, st.medianPercent!!, 0.01)
    }

    @Test fun manualPhasesWinAndBandMissIsExplained() {
        val manual = listOf(PhaseSpan(0, 100, PhaseType.CUT), PhaseSpan(100, 224, PhaseType.MAINTAIN))
        val s = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(manualPhases = manual, bandCenterKg = 86.0), listOf(0, 1), emptyList(), utc)
        assertTrue(s.manual)
        assertEquals(PhaseType.MAINTAIN, s.phases[1].stats.span.type)
        assertEquals(224L, s.phases[1].stats.span.endDay)
        assertNull(s.comparison)
        assertNotNull(s.comparisonHint)
    }

    @Test fun defaultBandIsCurrentWeightRounded() {
        val s = BodyAnalysisViewModel.build(entities(), BodyAnalysisPrefs(), emptyList(), emptyList(), utc)
        assertEquals(84.0, s.bandCenterKg!!, 1e-9)
    }

    @Test fun emptyData() {
        val s = BodyAnalysisViewModel.build(emptyList(), BodyAnalysisPrefs(), emptyList(), emptyList(), utc)
        assertTrue(s.loaded)
        assertTrue(s.phases.isEmpty())
    }
}
