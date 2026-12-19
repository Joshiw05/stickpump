package de.gymtracker.core.seed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeedNamesTest {
    @Test
    fun insertUsesGermanAndKeepsEnglish() {
        assertEquals(SeedNames.Names("Bankdrücken", "Bench Press"), SeedNames.forInsert("Bench Press", "Bankdrücken"))
        assertEquals(SeedNames.Names("Bench Press", "Bench Press"), SeedNames.forInsert("Bench Press", null))
        assertEquals(SeedNames.Names("Bench Press", "Bench Press"), SeedNames.forInsert("Bench Press", "  "))
    }

    @Test
    fun existingOriginalNameIsTranslated() {
        assertEquals(SeedNames.Names("Bankdrücken", "Bench Press"), SeedNames.forExisting("Bench Press", "", "Bench Press", "Bankdrücken"))
    }

    @Test
    fun userRenamedExerciseKeepsItsNameButGetsEnglishForSearch() {
        assertEquals(SeedNames.Names("Mein Bankdrücken", "Bench Press"), SeedNames.forExisting("Mein Bankdrücken", "", "Bench Press", "Bankdrücken"))
    }

    @Test
    fun alreadyMigratedIsLeftAlone() {
        assertNull(SeedNames.forExisting("Bankdrücken", "Bench Press", "Bench Press", "Bankdrücken"))
    }

    @Test
    fun machineNameFormat() {
        assertEquals("Hoist · Trizepsstrecken (RS-1103)", SeedNames.machineName("Hoist", "Trizepsstrecken", "RS-1103"))
        assertEquals("Gym80 · Beinpresse", SeedNames.machineName("Gym80", "Beinpresse", null))
    }
}
