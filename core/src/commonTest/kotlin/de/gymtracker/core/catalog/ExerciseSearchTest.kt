package de.gymtracker.core.catalog

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseSearchTest {
    private fun hit(query: String, vararg names: String) =
        ExerciseSearch.matches(ExerciseSearch.words(query), ExerciseSearch.haystack(names.toList()))

    @Test
    fun wordOrderDoesNotMatter() {
        assertTrue(hit("reverse butt", "Gym80 · Butterfly Reverse (3025)"))
        assertTrue(hit("face pull", "Face-Pull"))
        assertTrue(hit("benchpress", "Bench Press"))
        assertTrue(hit("curls", "Hammer Curl"))
        assertTrue(hit("", "egal"))
        assertFalse(hit("reverse squat", "Butterfly Reverse"))
    }

    @Test
    fun machineNamesComeInBothLanguages() {
        val names = ExerciseGrouping.machineSearchNames("gym_reverse_fly")
        assertTrue("Reverse Butterfly" in names && "Reverse pec fly" in names, names.toString())
        assertTrue(ExerciseGrouping.machineSearchNames("unbekannt").isEmpty())
    }
}
