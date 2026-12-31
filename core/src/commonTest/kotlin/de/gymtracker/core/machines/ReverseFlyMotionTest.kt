package de.gymtracker.core.machines

import kotlin.test.Test
import kotlin.test.assertTrue

/** Reverse Butterfly von oben: Die Figur schaut nach oben (kleineres y). Brustpolster vorn, hinter dem Rücken steht nichts. */
class ReverseFlyMotionTest {
    @Test
    fun noMachinePartBehindTheBack() {
        val spec = MotionLibrary.all.getValue("gym_reverse_fly")
        // Zu Beginn zeigen die Arme nach vorn, also darf in dieser Pose gar nichts von der Maschine hinter der Hüfte liegen.
        val behind = MotionEngine.frame(spec, 0f).filterIsInstance<DrawItem.Seg>()
            .filter { it.role == DrawRole.MACHINE || it.role == DrawRole.MACHINE_MOVING }
            .filter { maxOf(it.y1, it.y2) > spec.hip.y + 1f }
        assertTrue(behind.isEmpty(), "hinter dem Rücken: $behind")
    }
}
