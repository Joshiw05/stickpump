package de.gymtracker.core.machines

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpaceEngineTest {
    private val spaces = MotionLibrary.all.values.filter { it.space != null }
    private fun near(expected: Float, actual: Float, what: String) = assertTrue(abs(expected - actual) < 0.2f, "$what: $actual statt $expected")

    @Test fun limbsKeepTheirLength() {
        for (spec in spaces) for (i in 0..24) {
            val b = SpaceEngine.body(spec.space!!, i / 24f)
            for ((root, joint) in listOf(b.shR to b.elbowR, b.shL to b.elbowL)) near(MotionEngine.UPPER_ARM, (joint - root).len(), "${spec.id} Oberarm")
            for ((joint, end) in listOf(b.elbowR to b.handR, b.elbowL to b.handL)) near(MotionEngine.FOREARM, (end - joint).len(), "${spec.id} Unterarm")
            for ((root, joint) in listOf(b.hipR to b.kneeR, b.hipL to b.kneeL)) near(MotionEngine.THIGH, (joint - root).len(), "${spec.id} Oberschenkel")
            for ((joint, end) in listOf(b.kneeR to b.footR, b.kneeL to b.footL)) near(MotionEngine.SHIN, (end - joint).len(), "${spec.id} Unterschenkel")
        }
    }

    @Test fun alternatingMotionsCloseTheirLoop() {
        for (spec in spaces.filter { it.space!!.loop }) {
            val a = SpaceEngine.body(spec.space!!, 0f); val b = SpaceEngine.body(spec.space!!, 0.9999f)
            for ((p, q) in listOf(a.handR to b.handR, a.handL to b.handL, a.footR to b.footR, a.footL to b.footL)) assertTrue((p - q).len() < 0.5f, spec.id)
        }
    }

    /** Bei 60 Bildern je Sekunde klappt kein Ellbogen und kein Knie zwischen zwei Haltungen um. */
    @Test fun jointsNeverJump() {
        for (spec in spaces) {
            val n = (spec.tempo.millis / 16.7f).toInt()
            fun joints(i: Int) = SpaceEngine.body(spec.space!!, MotionEngine.progress(spec, i % n / n.toFloat())).let { listOf(it.head, it.elbowR, it.elbowL, it.handR, it.handL, it.kneeR, it.kneeL, it.footR, it.footL) }
            for (i in 0 until n) for ((a, b) in joints(i).zip(joints(i + 1))) assertTrue((a - b).len() < 5f, "${spec.id}: Sprung um ${(a - b).len()} bei Bild $i")
        }
    }

    @Test fun elbowMeetsTheOppositeKnee() {
        val b = SpaceEngine.body(MotionLibrary.all.getValue("elbow_to_knee").space!!, 0.24f)
        assertTrue((b.elbowR - b.kneeL).len() < 2f, "Abstand ${(b.elbowR - b.kneeL).len()}")
    }

    @Test fun dragonFlagNegativeLowersWithStraightLegs() {
        val space = MotionLibrary.all.getValue("dragon_flag_negative").space!!
        fun knee(t: Float) = SpaceEngine.body(space, t).let { (it.footR - it.hipR).len() }
        val straight = MotionEngine.THIGH + MotionEngine.SHIN
        val bent = (0..24).count { knee(it / 24f) < straight - 3f }
        assertTrue(bent in 4..14, "Beine angewinkelt in $bent von 25 Bildern")
    }

    @Test fun removedMachineMotionsPointToTheirReplacement() {
        for ((old, new) in listOf("hoist_outer_thigh" to "gym_abductor", "hoist_inner_thigh" to "gym_adductor", "crunch_dual" to "crunch", "hoist_abdominals" to "crunch", "gym_twister" to "rotary"))
            assertEquals(new, MotionLibrary.forPattern(old)?.id)
    }
}
