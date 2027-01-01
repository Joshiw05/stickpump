package de.gymtracker.core.catalog

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OfferedVariantsTest {
    @Test fun barAndHandWeightsAreOnlySwappedWhereBothAreCommon() {
        val db = setOf("Kurzhantel")
        val bar = setOf("Langhantel")
        for (key in listOf("lateral_raise", "flyes", "arnold", "kickback", "hammer_curl")) {
            assertFalse(ExerciseTypes.isOffered(key, "Langhantel", db), key)
            assertTrue(ExerciseTypes.isOffered(key, "Kettlebell", db), key)
        }
        assertTrue(ExerciseTypes.isOffered("split_squat", "Langhantel", db))
        assertTrue(ExerciseTypes.isOffered("bench", "SZ-Stange", bar + db))
        assertFalse(ExerciseTypes.isOffered("rollout", "Kurzhantel", bar))
        assertTrue(ExerciseTypes.isOffered("free:hipthrust", "Kurzhantel", bar))
    }

    @Test fun halosNeedTheirKettlebell() {
        for (o in listOf("Langhantel", "Kurzhantel", "Einarmig", "Abwechselnd")) assertFalse(ExerciseTypes.isOffered("free:kettlebellhalo", o, setOf("Kettlebell")))
        assertFalse(ExerciseTypes.isOffered("concentration_curl", "Einarmig", setOf("Kurzhantel")))
    }
}
