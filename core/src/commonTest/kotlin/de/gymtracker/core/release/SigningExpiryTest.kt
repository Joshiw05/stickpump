package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SigningExpiryTest {
    private val start = Instant.parse("2026-12-22T17:00:00Z")
    private val period = SigningPeriod(start, start + 7.days)

    @Test fun readsDatesBetweenBinaryData() {
        val profile = "0\u0082\u0001<?xml version=\"1.0\"?><plist><dict>\n\t<key>CreationDate</key>\n\t<date>2026-12-22T17:00:00Z</date>\n" +
            "\t<key>ExpirationDate</key>\n\t<date>2026-12-29T17:00:00Z</date></dict></plist>\u0000\u00ff"
        assertEquals(period, SigningExpiryRules.parse(profile))
    }

    @Test fun unusableProfileGivesNothing() {
        assertNull(SigningExpiryRules.parse(""))
        assertNull(SigningExpiryRules.parse("<key>CreationDate</key><date>x</date><key>ExpirationDate</key><date>y</date>"))
        assertNull(SigningExpiryRules.parse("<key>CreationDate</key><date>2026-12-22T17:00:00Z</date><key>ExpirationDate</key><date>2026-12-22T17:00:00Z</date>"))
    }

    @Test fun warnsTwoDaysBefore() {
        val e = SigningExpiryRules.expiry(period, null, start + 1.days)
        assertEquals(SigningExpiry(start + 7.days, estimated = false), e)
        assertEquals(start + 6.days, e.notifyAt)
        assertFalse(e.isSoon(start + 5.days - 1.hours))
        assertTrue(e.isSoon(start + 5.days))
    }

    @Test fun renewalByTheUserStartsAgain() {
        assertEquals(SigningExpiry(start + 13.days, false), SigningExpiryRules.expiry(period, start + 6.days, start + 6.days))
        // Eine Neuinstallation mit späterem Datum zählt mehr als eine alte Angabe.
        assertEquals(SigningExpiry(start + 7.days, false), SigningExpiryRules.expiry(period, start - 5.days, start))
    }

    @Test fun stillRunningAfterTheEndMeansRenewed() {
        assertEquals(SigningExpiry(start + 14.days, true), SigningExpiryRules.expiry(period, null, start + 7.days))
        assertEquals(SigningExpiry(start + 21.days, true), SigningExpiryRules.expiry(period, null, start + 15.days))
    }
}
