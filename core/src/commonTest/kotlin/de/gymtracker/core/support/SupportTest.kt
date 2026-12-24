package de.gymtracker.core.support

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupportPromptTest {
    @Test fun showsOnlyFromFiveFinishedWorkouts() {
        assertFalse(SupportPrompt.shouldShow(finished = 4, dismissedAt = 0, contributor = false))
        assertTrue(SupportPrompt.shouldShow(finished = 5, dismissedAt = 0, contributor = false))
    }

    @Test fun dismissingHidesUntilTheNextBlockOfFive() {
        assertFalse(SupportPrompt.shouldShow(finished = 5, dismissedAt = 5, contributor = false))
        assertFalse(SupportPrompt.shouldShow(finished = 9, dismissedAt = 5, contributor = false))
        assertTrue(SupportPrompt.shouldShow(finished = 10, dismissedAt = 5, contributor = false))
    }

    @Test fun dismissingBetweenBlocksCountsFromThatBlock() {
        // Weggetippt bei 7 (Block 1): erst bei 10 (Block 2) wieder.
        assertFalse(SupportPrompt.shouldShow(finished = 9, dismissedAt = 7, contributor = false))
        assertTrue(SupportPrompt.shouldShow(finished = 10, dismissedAt = 7, contributor = false))
    }

    @Test fun deletedWorkoutsDoNotBringItBackEarly() {
        assertFalse(SupportPrompt.shouldShow(finished = 6, dismissedAt = 10, contributor = false))
    }

    @Test fun neverForContributorsOrDuringAWorkout() {
        assertFalse(SupportPrompt.shouldShow(finished = 50, dismissedAt = 0, contributor = true))
        assertFalse(SupportPrompt.shouldShow(finished = 50, dismissedAt = 0, contributor = false, workoutRunning = true))
    }
}

class ContributorKeyTest {
    // Mit einem Wegwerf-Schlüsselpaar erzeugt (scripts/support_key.py), der private Teil ist gelöscht.
    private val pub = "BCS3lqnh9-OYGxAY7enAeebHVvANumXpa-hZT9BBmjbgfRzRC66rsuM4BRDuDo5WDOXFvt9jV7eEXH5H-wJYF6I"
    private val token = "SP1.VGVzdHBlcnNvbg.3zycDYTksSC2t-sYpJttGKxU8ukWrrZxl9PRdZHYCjm0X3K7FYhbKK_c2syi6bS4ZXJT6WV3LKXw2yYKmb0HwQ"
    private val other = "SP1.QW5kZXJl._bYtAaBG6IwpP-l-zIWf8KJxf_rRe3nAwvMPDZjHb2mOolxPUqdXyRci5kn5gDry9HcwEBKXqmZccnVEZdr_YA"

    @Test fun acceptsAValidKeyAndReturnsTheName() {
        assertEquals("Testperson", ContributorKey.verify(token, pub))
        assertEquals("Andere", ContributorKey.verify(other, pub))
        assertEquals("Testperson", ContributorKey.verify("  $token\n", pub))
    }

    @Test fun rejectsATamperedName() {
        val parts = token.split('.')
        assertNull(ContributorKey.verify("SP1.${other.split('.')[1]}.${parts[2]}", pub))
    }

    @Test fun rejectsATamperedSignature() {
        val parts = token.split('.')
        val sig = parts[2]
        val flipped = (if (sig[10] == 'A') 'B' else 'A') + ""
        assertNull(ContributorKey.verify("SP1.${parts[1]}.${sig.substring(0, 10)}$flipped${sig.substring(11)}", pub))
    }

    @Test fun rejectsMalformedInput() {
        for (t in listOf("", "SP1", "SP1.a.b", "SP2.${token.substringAfter('.')}", "$token.x", "SP1..", "keine ahnung")) {
            assertNull(ContributorKey.verify(t, pub), t)
        }
    }

    @Test fun rejectsEverythingWithoutAConfiguredPublicKey() {
        assertNull(ContributorKey.verify(token, ""))
        assertNull(ContributorKey.verify(token, "AAAA"))
    }

    @Test fun derEncodingHandlesLeadingZerosAndHighBits() {
        val raw = ByteArray(64).also { it[31] = 1; it[32] = 0x80.toByte(); it[63] = 2 }
        val der = ContributorKey.derSignature(raw)
        assertEquals(0x30.toByte(), der[0])
        assertEquals(der.size - 2, der[1].toInt())
        // r = 1 (ein Byte), s beginnt mit 0x80 und bekommt eine führende Null.
        assertEquals(listOf<Byte>(0x02, 0x01, 0x01, 0x02, 0x21, 0x00, 0x80.toByte()), der.slice(2..8))
    }
}
