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
}
