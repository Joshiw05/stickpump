package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChangelogTest {
    @Test fun channelSplitsAtFirstBeta() {
        assertEquals(ReleaseChannel.ALPHA, Changelog.channelOf("2.2.1"))
        assertEquals(ReleaseChannel.ALPHA, Changelog.channelOf("1.1.9"))
        assertEquals(ReleaseChannel.BETA, Changelog.channelOf("2.3.0"))
        assertEquals(ReleaseChannel.BETA, Changelog.channelOf("2.10.0"))
        assertEquals(ReleaseChannel.BETA, Changelog.channelOf("2.4.0-beta"))
    }

    @Test fun releasesAreNewestFirstAndUnique() {
        val v = Changelog.releases.map { it.version }
        assertEquals(v.size, v.toSet().size)
        assertTrue(v.zipWithNext().all { (a, b) -> Changelog.compare(a, b) > 0 })
    }
}
