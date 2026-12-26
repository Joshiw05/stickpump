package de.gymtracker.core.backup

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupNagTest {
    private val day = 24L * 3_600_000
    private val now = 100 * day

    private fun level(last: Long?, workouts: Int = 5, protected: Boolean? = true, snooze: Long? = null, interval: BackupInterval = BackupInterval.WEEKLY) =
        BackupNag.level(last, now, interval, workouts, protected, snooze)

    @Test fun noWorkoutsNoNag() = assertEquals(BackupNagLevel.NONE, level(null, workouts = 0))

    @Test fun recentBackupNoNag() = assertEquals(BackupNagLevel.NONE, level(now - 2 * day))

    @Test fun dueAfterInterval() = assertEquals(BackupNagLevel.DUE, level(now - 8 * day))

    @Test fun urgentAfterTwoWeeks() = assertEquals(BackupNagLevel.URGENT, level(now - 14 * day))

    @Test fun neverBackedUpIsUrgentFromThreeWorkouts() {
        assertEquals(BackupNagLevel.DUE, level(null, workouts = 2))
        assertEquals(BackupNagLevel.URGENT, level(null, workouts = 3))
    }

    @Test fun unprotectedStorageWinsWhenDue() {
        assertEquals(BackupNagLevel.UNPROTECTED, level(now - 8 * day, protected = false))
        assertEquals(BackupNagLevel.NONE, level(now - 1 * day, protected = false)) // nicht fällig
    }

    @Test fun unknownProtectionIsNotUnprotected() = assertEquals(BackupNagLevel.DUE, level(now - 8 * day, protected = null))

    @Test fun snoozeHidesDueAndUnprotectedButNotUrgent() {
        val until = now + day
        assertEquals(BackupNagLevel.NONE, level(now - 8 * day, snooze = until))
        assertEquals(BackupNagLevel.NONE, level(now - 8 * day, protected = false, snooze = until))
        assertEquals(BackupNagLevel.URGENT, level(now - 20 * day, snooze = until))
        assertEquals(BackupNagLevel.DUE, level(now - 8 * day, snooze = now - 1)) // abgelaufen
    }

    @Test fun dotOnlyForSerious() {
        assertFalse(BackupNag.showsDot(BackupNagLevel.NONE))
        assertFalse(BackupNag.showsDot(BackupNagLevel.DUE))
        assertTrue(BackupNag.showsDot(BackupNagLevel.URGENT))
        assertTrue(BackupNag.showsDot(BackupNagLevel.UNPROTECTED))
    }

    @Test fun daysSince() {
        assertNull(BackupNag.daysSince(null, now))
        assertEquals(19, BackupNag.daysSince(now - 19 * day - 3_600_000, now))
    }
}
