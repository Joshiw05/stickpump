package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PermissionRequestTest {
    private val steps = setOf("steps")

    @Test fun missingAndInstantMeansBlocked() = assertTrue(PermissionRequest.wasBlocked(steps, emptySet(), 50))

    @Test fun deniedInDialogTakesTimeAndIsNotBlocked() = assertFalse(PermissionRequest.wasBlocked(steps, emptySet(), 4_000))

    @Test fun grantedIsNeverBlocked() = assertFalse(PermissionRequest.wasBlocked(steps, steps + "weight", 10))

    @Test fun partlyGrantedInstantIsBlocked() = assertTrue(PermissionRequest.wasBlocked(steps + "weight", setOf("weight"), 10))

    @Test fun nothingRequestedIsNotBlocked() = assertFalse(PermissionRequest.wasBlocked(emptySet(), emptySet(), 0))
}
