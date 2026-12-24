package de.gymtracker.core.support

import de.gymtracker.core.support.DeveloperUnlock.Step
import kotlin.test.Test
import kotlin.test.assertEquals

class DeveloperUnlockTest {
    @Test fun staysSilentForTheFirstTaps() {
        for (n in 1..3) assertEquals(Step.Silent, DeveloperUnlock.step(n), "Tipper $n")
    }

    @Test fun countsDownFromTheFourthTap() {
        assertEquals(Step.Countdown(3), DeveloperUnlock.step(4))
        assertEquals(Step.Countdown(2), DeveloperUnlock.step(5))
        assertEquals(Step.Countdown(1), DeveloperUnlock.step(6))
    }

    @Test fun unlocksOnTheSeventhTapAndStaysUnlocked() {
        assertEquals(Step.Unlocked, DeveloperUnlock.step(7))
        assertEquals(Step.Unlocked, DeveloperUnlock.step(12))
    }
}
