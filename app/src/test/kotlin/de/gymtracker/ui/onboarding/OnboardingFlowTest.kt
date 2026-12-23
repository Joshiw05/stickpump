package de.gymtracker.ui.onboarding

import de.gymtracker.ui.nutrition.AppPart
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingFlowTest {
    private val both = AppPart.entries.toSet()
    private val start = listOf(OnboardingPage.LANGUAGE, OnboardingPage.WELCOME, OnboardingPage.RESTORE, OnboardingPage.PARTS)

    @Test
    fun partsDecideWhichPagesFollow() {
        assertEquals(OnboardingPage.entries.toList(), OnboardingFlow.pages(both))
        assertEquals(
            start + listOf(OnboardingPage.ABOUT, OnboardingPage.PLAN, OnboardingPage.HEALTH, OnboardingPage.BACKUP, OnboardingPage.DONE),
            OnboardingFlow.pages(setOf(AppPart.WORKOUT)),
        )
        val nutrition = OnboardingFlow.pages(setOf(AppPart.NUTRITION))
        assertEquals(start, nutrition.take(start.size))
        assertFalse(OnboardingPage.PLAN in nutrition)
        assertEquals(4, nutrition.count { it.nutrition != null })
    }

    @Test
    fun atLeastOnePartStaysSelected() {
        val one = OnboardingFlow.toggle(both, AppPart.WORKOUT)
        assertEquals(setOf(AppPart.NUTRITION), one)
        assertEquals(one, OnboardingFlow.toggle(one, AppPart.NUTRITION))
        assertEquals(both, OnboardingFlow.toggle(one, AppPart.WORKOUT))
    }

    @Test
    fun aboutCannotBeSkippedAndNeedsSex() {
        assertFalse(OnboardingFlow.showSkip(OnboardingPage.ABOUT))
        assertFalse(OnboardingFlow.canAdvance(OnboardingPage.ABOUT, sexChosen = false))
        assertTrue(OnboardingFlow.canAdvance(OnboardingPage.ABOUT, sexChosen = true))
    }

    @Test
    fun otherStepsCanBeSkipped() {
        listOf(OnboardingPage.WELCOME, OnboardingPage.RESTORE, OnboardingPage.PLAN, OnboardingPage.HEALTH, OnboardingPage.BACKUP).forEach {
            assertTrue(OnboardingFlow.showSkip(it), it.name)
            assertTrue(OnboardingFlow.canAdvance(it, sexChosen = false), it.name)
        }
        assertFalse(OnboardingFlow.showSkip(OnboardingPage.DONE))
    }
}
