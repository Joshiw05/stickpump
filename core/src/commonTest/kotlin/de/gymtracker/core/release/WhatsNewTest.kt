package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WhatsNewTest {
    private fun note(v: String) = ReleaseNote(v, listOf("x"))
    private val all = listOf("5.3.0", "5.2.1", "5.2.0", "5.1.0", "5.0.0").map(::note)

    private fun versions(lastSeen: String?, current: String, known: Boolean) =
        WhatsNew.pending(lastSeen, current, known, all).map { it.version }

    @Test fun nothingWhenAlreadySeen() = assertTrue(versions("5.3.0", "5.3.0", true).isEmpty())

    @Test fun showsAllNewerVersionsUpToCurrent() = assertEquals(listOf("5.2.1", "5.2.0"), versions("5.1.0", "5.2.1", true))

    @Test fun ignoresVersionsNewerThanInstalled() = assertEquals(listOf("5.2.0"), versions("5.1.0", "5.2.0", true))

    @Test fun capsAtMaxVersionsNewestFirst() = assertEquals(listOf("5.3.0", "5.2.1", "5.2.0"), versions("5.0.0", "5.3.0", true))

    @Test fun downgradeShowsNothing() = assertTrue(versions("5.3.0", "5.2.0", true).isEmpty())

    @Test fun freshInstallShowsNothing() = assertTrue(versions(null, "5.3.0", false).isEmpty())

    @Test fun knownInstallWithoutStoredVersionShowsCurrentOnly() = assertEquals(listOf("5.3.0"), versions(null, "5.3.0", true))

    @Test fun suffixOfInstalledVersionIsIgnored() = assertEquals(listOf("5.3.0"), versions("5.2.1", "5.3.0-beta", true))

    @Test fun versionWithoutChangelogEntryShowsNothing() = assertTrue(versions(null, "9.9.9", true).isEmpty())
}
