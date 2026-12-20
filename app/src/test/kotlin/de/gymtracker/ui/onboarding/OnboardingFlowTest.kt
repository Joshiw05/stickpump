package de.gymtracker.ui.onboarding

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingFlowTest {
    @Test
    fun restoreComesRightAfterWelcome() {
        assertEquals(OnboardingPage.WELCOME, OnboardingFlow.page(0))
        assertEquals(OnboardingPage.RESTORE, OnboardingFlow.page(1))
    }

    @Test
    fun aboutCannotBeSkippedAndNeedsSex() {
        assertFalse(OnboardingFlow.showSkip(OnboardingPage.ABOUT))
        assertFalse(OnboardingFlow.canAdvance(OnboardingPage.ABOUT, sexChosen = false))
        assertTrue(OnboardingFlow.canAdvance(OnboardingPage.ABOUT, sexChosen = true))
    }

    @Test
    fun otherStepsCanBeSkippedOneAtATime() {
        listOf(OnboardingPage.WELCOME, OnboardingPage.RESTORE, OnboardingPage.PLAN, OnboardingPage.HEALTH, OnboardingPage.BACKUP).forEach {
            assertTrue(OnboardingFlow.showSkip(it), it.name)
            assertTrue(OnboardingFlow.canAdvance(it, sexChosen = false), it.name)
            // Überspringen = genau ein Schritt weiter
            assertEquals(it.ordinal + 1, OnboardingFlow.next(it.ordinal))
        }
        assertFalse(OnboardingFlow.showSkip(OnboardingPage.DONE))
        assertEquals(OnboardingFlow.count - 1, OnboardingFlow.next(OnboardingFlow.count - 1))
    }
}
