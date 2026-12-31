package de.gymtracker.core.program

import kotlin.test.Test
import kotlin.test.assertEquals

class ProgramTemplatesOrderTest {
    @Test
    fun sortedByLevelThenDaysWithoutLosingAny() {
        val sorted = ProgramTemplates.SORTED
        assertEquals(ProgramTemplates.ALL.toSet(), sorted.toSet())
        assertEquals(sorted.map { it.level to it.daysPerWeek }, sorted.map { it.level to it.daysPerWeek }.sortedWith(compareBy({ it.first }, { it.second })))
    }
}
