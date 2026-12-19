package de.gymtracker.ui.training

import de.gymtracker.core.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutMarksTest {
    @Test
    fun neighbouringSupersetGroupsGetDifferentColoursAndLetters() {
        for (g in 1..10) {
            assertNotEquals(WorkoutMarks.supersetColor(g), WorkoutMarks.supersetColor(g + 1))
        }
        assertEquals('A', WorkoutMarks.supersetLetter(1))
        assertEquals('C', WorkoutMarks.supersetLetter(3))
        assertEquals('A', WorkoutMarks.supersetLetter(0))
    }

    @Test
    fun onlySpecialSetTypesAreColoured() {
        assertNull(WorkoutMarks.setTypeColor(SetType.WORKING))
        assertNotNull(WorkoutMarks.setTypeColor(SetType.WARMUP))
        assertNotEquals(WorkoutMarks.setTypeColor(SetType.WARMUP), WorkoutMarks.setTypeColor(SetType.DROP))
    }
}
