package de.gymtracker.core.seed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeedInstructionsTest {
    private val en = "Lie down.\nStand up."
    private val de = listOf("Leg dich hin.", " Steh auf. ")

    @Test fun insertUsesGermanWhenAvailable() = assertEquals("Leg dich hin.\nSteh auf.", SeedInstructions.forInsert(en, de))

    @Test fun insertFallsBackToEnglish() {
        assertEquals(en, SeedInstructions.forInsert(en, null))
        assertEquals(en, SeedInstructions.forInsert(en, emptyList()))
    }

    @Test fun existingEnglishOriginalIsReplaced() = assertEquals("Leg dich hin.\nSteh auf.", SeedInstructions.forExisting(en, en, de))

    @Test fun existingBlankIsFilled() = assertEquals("Leg dich hin.\nSteh auf.", SeedInstructions.forExisting("", en, de))

    @Test fun userEditedTextIsKept() = assertNull(SeedInstructions.forExisting("Mein eigener Text", en, de))

    @Test fun alreadyGermanIsNotRewritten() = assertNull(SeedInstructions.forExisting("Leg dich hin.\nSteh auf.", en, de))

    @Test fun withoutTranslationNothingChanges() = assertNull(SeedInstructions.forExisting(en, en, null))
}
