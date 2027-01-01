package de.gymtracker.ui.training

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class WorkoutSelectionTest {
    private val order = listOf(10L, 20L, 30L)

    @Test fun withoutSelectionTakesFirstOpenExercise() {
        assertEquals(20L, WorkoutSelection.resolve(order, doneIds = setOf(10L), selected = null))
    }

    @Test fun allDoneFallsBackToFirst() {
        assertEquals(10L, WorkoutSelection.resolve(order, doneIds = order.toSet(), selected = null))
    }

    @Test fun selectionSticksEvenWhenItBecomesDone() {
        // Eine erledigte Übung lässt sich weiter ansehen. Gewechselt wird nur beim Abhaken, siehe `next`.
        assertEquals(10L, WorkoutSelection.resolve(order, doneIds = setOf(10L), selected = 10L))
    }

    @Test fun nextIsTheFollowingOpenExerciseThenTheSkippedOne() {
        assertEquals(30L, WorkoutSelection.next(order, doneIds = setOf(20L), finished = 20L))
        assertEquals(10L, WorkoutSelection.next(order, doneIds = setOf(20L, 30L), finished = 20L))
        assertNull(WorkoutSelection.next(order, doneIds = order.toSet(), finished = 20L))
    }

    @Test fun removedSelectionFallsBackToFirstOpen() {
        assertEquals(20L, WorkoutSelection.resolve(order, doneIds = setOf(10L), selected = 99L))
    }

    @Test fun emptyDayHasNoSelection() {
        assertNull(WorkoutSelection.resolve(emptyList(), emptySet(), 5L))
    }

    @Test fun rirColorsFollowTheScale() {
        assertEquals(rirColor(4), rirColor(4).copy())
        assertNotEquals(rirColor(0), rirColor(2))
        assertNotEquals(rirColor(3), rirColor(5))
        assertEquals(Color(0xFF3D7BF2), rirColor(6)) // 6 = "6+" blau
        assertNotEquals(rirColor(null), rirColor(0))
    }
}
