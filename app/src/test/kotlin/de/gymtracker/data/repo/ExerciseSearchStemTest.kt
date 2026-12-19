package de.gymtracker.data.repo

import kotlin.test.Test
import kotlin.test.assertEquals

class ExerciseSearchStemTest {
    @Test
    fun pluralIsToleratedButShortWordsStay() {
        assertEquals("curl", ExerciseRepository.searchStem(" curls "))
        assertEquals("Crunche", ExerciseRepository.searchStem("Crunches"))
        assertEquals("dips", ExerciseRepository.searchStem("dips"))
        assertEquals("press", ExerciseRepository.searchStem("press"))
        assertEquals("", ExerciseRepository.searchStem(""))
    }
}
