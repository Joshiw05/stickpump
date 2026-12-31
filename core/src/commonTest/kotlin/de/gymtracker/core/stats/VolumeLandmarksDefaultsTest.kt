package de.gymtracker.core.stats

import de.gymtracker.core.model.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

class VolumeLandmarksDefaultsTest {
    @Test
    fun defaultsFollowTheStudiesForEveryMuscle() {
        Muscle.entries.forEach {
            val lm = VolumeLandmarks.defaults(it)
            assertEquals(VolumeZone.BELOW_MAINTENANCE, lm.zone(2.5), it.name)
            assertEquals(VolumeZone.MAINTENANCE, lm.zone(3.0), it.name)
            assertEquals(VolumeZone.PRODUCTIVE, lm.zone(18.0), it.name)
            assertEquals(VolumeZone.HIGH, lm.zone(29.0), it.name)
            assertEquals(VolumeZone.OVER, lm.zone(29.5), it.name)
        }
    }

    @Test
    fun absNeedFourSetsForGrowthAndKeepStoredOverrides() {
        val abs = VolumeLandmarks.defaults(Muscle.ABS)
        assertEquals(VolumeZone.MAINTENANCE, abs.zone(3.5))
        assertEquals(VolumeZone.PRODUCTIVE, abs.zone(4.0))
        // Ein gespeicherter eigener Wert bleibt vom neuen Standard unberührt.
        val own = VolumeLandmarks(0.0, 2.0, 12.0, 22.0)
        val decoded = VolumeLandmarks.decodeOverrides(VolumeLandmarks.encodeOverrides(mapOf(Muscle.ABS to own)))
        assertEquals(own, decoded[Muscle.ABS])
    }
}
