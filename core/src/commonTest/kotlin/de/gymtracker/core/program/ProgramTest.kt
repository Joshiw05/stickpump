package de.gymtracker.core.program

import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgramFileValidatorTest {
    private fun ex(sets: List<PlannedSetFile>, name: String = "Bankdrücken") =
        PlannedExerciseFile(ExerciseRef("id", name, "BARBELL", listOf("CHEST"), emptyList()), sets = sets)

    private fun file(vararg sets: PlannedSetFile, dayName: String = "Push") = ProgramFile(
        name = "PPL", goal = "HYPERTROPHY",
        weeks = listOf(WeekFile(days = listOf(DayFile(dayName, listOf(ex(sets.toList())))))),
    )

    @Test
    fun `valid file has no errors`() {
        assertEquals(emptyList(), ProgramFileValidator.validate(file(PlannedSetFile(repsMin = 6, repsMax = 10, targetRir = 2))))
    }

    @Test
    fun `reports bad reps rir and structure`() {
        val errors = ProgramFileValidator.validate(
            file(PlannedSetFile(repsMin = 10, repsMax = 5), PlannedSetFile(repsMin = 5, repsMax = 8, targetRir = 7)),
        )
        assertEquals(2, errors.size)
        assertTrue(errors[0].contains("Wiederholungen"))
        assertTrue(errors[1].contains("RIR"))

        assertTrue(ProgramFileValidator.validate(ProgramFile(name = " ", goal = "STRENGTH", weeks = emptyList())).size >= 2)
        assertTrue(ProgramFileValidator.validate(file(PlannedSetFile(repsMin = 5, repsMax = 5), dayName = "")).any { it.contains("Name fehlt") })
    }

    @Test
    fun `rejects future format version`() {
        val f = file(PlannedSetFile(repsMin = 5, repsMax = 5)).copy(formatVersion = 99)
        assertTrue(ProgramFileValidator.validate(f).any { it.contains("Format-Version") })
    }

    @Test
    fun `exercise without sets is invalid`() {
        val f = ProgramFile(name = "X", goal = "STRENGTH", weeks = listOf(WeekFile(days = listOf(DayFile("A", listOf(ex(emptyList())))))))
        assertTrue(ProgramFileValidator.validate(f).any { it.contains("keine Sätze") })
    }
}

class PlanDefaultsTest {
    @Test
    fun `strength compound uses low reps and linear progression`() {
        val s = PlanDefaults.scheme(ProgramGoal.STRENGTH, Mechanic.COMPOUND)
        assertEquals(4, s.sets); assertEquals(3..6, s.repsMin..s.repsMax)
        assertEquals(ProgressionRule.LINEAR, s.progression)
    }

    @Test
    fun `isolation always gets higher reps`() {
        ProgramGoal.entries.forEach { g ->
            val iso = PlanDefaults.scheme(g, Mechanic.ISOLATION)
            val comp = PlanDefaults.scheme(g, Mechanic.COMPOUND)
            assertTrue(iso.repsMax >= comp.repsMax, "$g")
            assertTrue(iso.restSeconds <= comp.restSeconds, "$g")
        }
    }

    @Test
    fun `scheme validates`() {
        assertFailsWith<IllegalArgumentException> { SetScheme(0, 5, 8, 2, 90, ProgressionRule.NONE) }
        assertFailsWith<IllegalArgumentException> { SetScheme(3, 8, 5, 2, 90, ProgressionRule.NONE) }
        assertFailsWith<IllegalArgumentException> { SetScheme(3, 5, 8, 9, 90, ProgressionRule.NONE) }
    }
}

class ProgramCursorTest {
    @Test
    fun `cycles through days`() {
        val days = listOf(10L, 11L, 12L)
        assertEquals(10L, ProgramCursor.next(days, null))
        assertEquals(11L, ProgramCursor.next(days, 10L))
        assertEquals(10L, ProgramCursor.next(days, 12L))
        assertEquals(10L, ProgramCursor.next(days, 999L))
        assertNull(ProgramCursor.next(emptyList(), 10L))
    }

    @Test fun cardioNeedsMinutesInsteadOfSets() {
        fun file(minutes: Int?) = ProgramFile(
            name = "P", goal = "STRENGTH",
            weeks = listOf(WeekFile(days = listOf(DayFile("A", listOf(
                PlannedExerciseFile(ExerciseRef("Running_Treadmill", "Laufen", "MACHINE", emptyList(), emptyList()), sets = emptyList(), cardioMinutes = minutes),
            ))))),
        )
        assertEquals(emptyList(), ProgramFileValidator.validate(file(20)))
        assertEquals(1, ProgramFileValidator.validate(file(0)).size)
        assertEquals(1, ProgramFileValidator.validate(file(null)).size)
    }
}
