package de.gymtracker.core.stats

import de.gymtracker.core.model.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

class VolumeLandmarksDefaultsTest {
    @Test
    fun singleIndirectSetIsNotGrowthForIndirectlyTrainedMuscles() {
        listOf(Muscle.FRONT_DELTS, Muscle.NECK, Muscle.GLUTES, Muscle.ADDUCTORS, Muscle.ABDUCTORS).forEach {
            assertEquals(VolumeZone.MAINTENANCE, VolumeLandmarks.defaults(it).zone(1.0), it.name)
        }
    }

    @Test
    fun absNeedFourSetsForGrowthAndKeepStoredOverrides() {
        val abs = VolumeLandmarks.defaults(Muscle.ABS)
        assertEquals(VolumeZone.MAINTENANCE, abs.zone(2.0))
        assertEquals(VolumeZone.MAINTENANCE, abs.zone(3.5))
        assertEquals(VolumeZone.PRODUCTIVE, abs.zone(4.0))
        // Ein gespeicherter eigener Wert bleibt vom neuen Standard unberührt.
        val own = VolumeLandmarks(0.0, 2.0, 12.0, 22.0)
        val decoded = VolumeLandmarks.decodeOverrides(VolumeLandmarks.encodeOverrides(mapOf(Muscle.ABS to own)))
        assertEquals(own, decoded[Muscle.ABS])
    }
}
