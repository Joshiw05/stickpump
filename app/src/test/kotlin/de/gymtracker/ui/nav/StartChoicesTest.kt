package de.gymtracker.ui.nav

import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.repo.NextDay
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class StartChoicesTest {
    private val next = NextDay(
        program = ProgramEntity(id = 1, name = "PPL", goal = ProgramGoal.values().first(), createdAt = Instant.fromEpochMilliseconds(0)),
        dayId = 12, dayName = "Pull", weekNumber = 2, totalWeeks = 4, exerciseCount = 5,
        weekDays = listOf(11L to "Push", 12L to "Pull", 13L to "Legs"),
    )

    @Test
    fun nextDayFirstThenOtherDaysThenFree() {
        val c = StartChoices.build(null, null, next)
        assertEquals(
            listOf(
                StartChoice.PlanDay(12, "Pull", true),
                StartChoice.PlanDay(11, "Push", false),
                StartChoice.PlanDay(13, "Legs", false),
                StartChoice.Free,
            ),
            c,
        )
    }

    @Test
    fun withoutPlanOnlyFree() {
        assertEquals(listOf(StartChoice.Free), StartChoices.build(null, null, null))
    }

    @Test
    fun runningSessionOnlyOffersContinue() {
        assertEquals(listOf(StartChoice.Continue(7, "Push")), StartChoices.build(7, "Push", next))
    }
}
