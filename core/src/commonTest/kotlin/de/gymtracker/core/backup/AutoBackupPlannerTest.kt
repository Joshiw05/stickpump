package de.gymtracker.core.backup

import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime

class AutoBackupPlannerTest {
    @Test fun fileNameRoundTrips() {
        val t = LocalDateTime(2026, 12, 19, 7, 5, 9)
        val name = AutoBackupPlanner.fileName(t)
        assertEquals("stickpump-auto-20261219-070509.zip", name)
        assertTrue(AutoBackupPlanner.isAutoBackup(name))
        assertEquals(t, AutoBackupPlanner.parseTimestamp(name))
    }

    @Test fun foreignFilesAreNeverOurs() {
        listOf("GymTracker-Sicherung-2026-12-19.zip", "gymtracker-auto-x.zip", "gymtracker-auto-20261219-070509.zip.bak", "notes.txt")
            .forEach { assertFalse(AutoBackupPlanner.isAutoBackup(it), it); assertNull(AutoBackupPlanner.parseTimestamp(it)) }
    }

    @Test fun deletesOnlyOldestOwnFilesBeyondKeep() {
        val names = listOf(
            "gymtracker-auto-20261215-080000.zip", "gymtracker-auto-20261219-080000.zip", "gymtracker-auto-20261217-080000.zip",
            "gymtracker-auto-20261216-080000.zip", "mein-foto.jpg", "GymTracker-Sicherung-2026-12-01.zip",
        )
        assertEquals(
            listOf("gymtracker-auto-20261216-080000.zip", "gymtracker-auto-20261215-080000.zip"),
            AutoBackupPlanner.filesToDelete(names, keep = 2),
        )
        assertTrue(AutoBackupPlanner.filesToDelete(names, keep = 7).isEmpty())
        // keep wird auf mindestens 1 begrenzt: die neueste Sicherung bleibt immer.
        assertEquals(3, AutoBackupPlanner.filesToDelete(names, keep = 0).size)
    }

    @Test fun newestFirstSorts() {
        assertEquals(
            listOf("gymtracker-auto-20270101-000000.zip", "gymtracker-auto-20261231-235959.zip"),
            AutoBackupPlanner.newestFirst(listOf("gymtracker-auto-20261231-235959.zip", "x.zip", "gymtracker-auto-20270101-000000.zip")),
        )
    }

    @Test fun legacyNamesStillCountAndSortByTimestamp() {
        val old = "gymtracker-auto-20261220-080000.zip"
        val new = "stickpump-auto-20261221-080000.zip"
        assertTrue(AutoBackupPlanner.isAutoBackup(old))
        assertEquals(LocalDateTime(2026, 12, 20, 8, 0, 0), AutoBackupPlanner.parseTimestamp(old))
        assertEquals(listOf(new, old), AutoBackupPlanner.newestFirst(listOf(old, new)))
        assertEquals(listOf(old), AutoBackupPlanner.filesToDelete(listOf(old, new), keep = 1))
    }

    @Test fun manualBackupsAreRestorableButNeverRotated() {
        val manual = "Stickpump-Sicherung-2026-12-26 (1).zip"
        val auto = "stickpump-auto-20261225-080000.zip"
        assertTrue(AutoBackupPlanner.isManualBackup(manual))
        assertTrue(AutoBackupPlanner.isManualBackup("GymTracker-Sicherung-2026-12-01.zip"))
        assertFalse(AutoBackupPlanner.isManualBackup("Sicherung.zip"))
        assertEquals(listOf(manual, auto), AutoBackupPlanner.restorableNewestFirst(listOf(auto, manual, "foto.jpg")))
        assertTrue(AutoBackupPlanner.filesToDelete(listOf(manual, auto), keep = 1).isEmpty())
    }

    @Test fun dueRules() {
        val day = 24L * 3_600_000
        assertTrue(AutoBackupPlanner.isDue(null, 1_000, BackupInterval.DAILY))
        assertFalse(AutoBackupPlanner.isDue(0, day - 3_600_000, BackupInterval.DAILY))
        assertTrue(AutoBackupPlanner.isDue(0, day - 60_000, BackupInterval.DAILY)) // innerhalb der Toleranz
        assertTrue(AutoBackupPlanner.isDue(0, day, BackupInterval.DAILY))
        assertFalse(AutoBackupPlanner.isDue(0, 3 * day, BackupInterval.WEEKLY))
        assertTrue(AutoBackupPlanner.isDue(0, 7 * day, BackupInterval.WEEKLY))
    }
}
