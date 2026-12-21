package de.gymtracker.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MuscleSubgroupTest {
    @Test
    fun chestIsSplitIntoUpperMidLower() {
        assertEquals(MuscleSubgroup.UPPER_CHEST, MuscleSubgroup.classify(Muscle.CHEST, "Incline Dumbbell Press", "Schrägbankdrücken mit Kurzhanteln"))
        assertEquals(MuscleSubgroup.LOWER_CHEST, MuscleSubgroup.classify(Muscle.CHEST, "Decline Barbell Bench Press"))
        assertEquals(MuscleSubgroup.LOWER_CHEST, MuscleSubgroup.classify(Muscle.CHEST, "Dips - Chest Version"))
        assertEquals(MuscleSubgroup.MID_CHEST, MuscleSubgroup.classify(Muscle.CHEST, "Barbell Bench Press - Medium Grip"))
        assertEquals(MuscleSubgroup.UPPER_CHEST, MuscleSubgroup.classify(Muscle.CHEST, null, "Gym80 · Schrägbank-Brustpresse (3023N)"))
    }

    @Test
    fun armsAndAbs() {
        assertEquals(MuscleSubgroup.BRACHIALIS, MuscleSubgroup.classify(Muscle.BICEPS, "Hammer Curls"))
        assertEquals(MuscleSubgroup.BICEPS_SHORT, MuscleSubgroup.classify(Muscle.BICEPS, "Preacher Curl"))
        assertEquals(MuscleSubgroup.BICEPS_LONG, MuscleSubgroup.classify(Muscle.BICEPS, "Incline Dumbbell Curl"))
        assertNull(MuscleSubgroup.classify(Muscle.BICEPS, "Barbell Curl"))
        assertNull(MuscleSubgroup.classify(Muscle.BICEPS, "Hammer Strength · Biceps Curl"))
        assertEquals(MuscleSubgroup.TRICEPS_LONG, MuscleSubgroup.classify(Muscle.TRICEPS, "EZ-Bar Skullcrusher"))
        assertEquals(MuscleSubgroup.TRICEPS_LATERAL, MuscleSubgroup.classify(Muscle.TRICEPS, "Triceps Pushdown"))
        assertEquals(MuscleSubgroup.LOWER_ABS, MuscleSubgroup.classify(Muscle.ABS, "Hanging Leg Raise"))
        assertEquals(MuscleSubgroup.OBLIQUES, MuscleSubgroup.classify(Muscle.ABS, "Russian Twist"))
        assertEquals(MuscleSubgroup.UPPER_ABS, MuscleSubgroup.classify(Muscle.ABS, "Crunches"))
    }

    @Test
    fun onlySomeMusclesHaveSubgroups() {
        assertEquals(3, MuscleSubgroup.of(Muscle.CHEST).size)
        assertTrue(MuscleSubgroup.of(Muscle.QUADS).isEmpty())
        assertNull(MuscleSubgroup.classify(Muscle.QUADS, "Squat"))
    }
}
