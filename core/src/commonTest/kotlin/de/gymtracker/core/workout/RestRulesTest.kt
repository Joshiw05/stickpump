package de.gymtracker.core.workout

import de.gymtracker.core.model.SetType
import kotlin.test.Test
import kotlin.test.assertEquals

class RestRulesTest {
    private fun set(id: Long, done: Boolean, type: SetType = SetType.WORKING, parent: Long? = null) = RestSet(id, type, parent, done)

    @Test
    fun warmupGetsShortRest() {
        val e = RestExercise(1, null, listOf(set(1, true, SetType.WARMUP), set(2, false)))
        assertEquals(AfterSet(RestStep.WARMUP_REST), RestRules.afterSet(listOf(e), 1))
    }

    @Test
    fun dropChainRunsWithoutRest() {
        fun e(firstDrop: Boolean) = RestExercise(1, null, listOf(set(1, true), set(2, firstDrop, SetType.DROP, 1), set(3, false)))
        assertEquals(AfterSet(RestStep.CONTINUE), RestRules.afterSet(listOf(e(false)), 1))
        assertEquals(AfterSet(RestStep.WORKING_REST), RestRules.afterSet(listOf(e(true)), 2))
    }

    @Test
    fun supersetRestsAfterTheRound() {
        val a = RestExercise(1, 1, listOf(set(1, true), set(2, false)))
        val open = RestExercise(2, 1, listOf(set(3, false), set(4, false)))
        assertEquals(AfterSet(RestStep.SKIP, 2), RestRules.afterSet(listOf(a, open), 1))
        val done = RestExercise(2, 1, listOf(set(3, true), set(4, false)))
        assertEquals(AfterSet(RestStep.WORKING_REST, 1), RestRules.afterSet(listOf(a, done), 3))
    }
}
