package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdateVerificationTest {
    private val h = "a".repeat(64)

    @Test fun parsesOnlyValidSha256() {
        assertEquals(h, UpdateVerification.parseSha256("sha256:$h"))
        assertEquals(h, UpdateVerification.parseSha256(" SHA256:${h.uppercase()} "))
        assertNull(UpdateVerification.parseSha256(null))
        assertNull(UpdateVerification.parseSha256("sha1:$h"))
        assertNull(UpdateVerification.parseSha256("sha256:abc"))
        assertNull(UpdateVerification.parseSha256(h))
    }

    @Test fun hexEncodesBytes() {
        assertEquals("00ff10", UpdateVerification.hex(byteArrayOf(0, -1, 16)))
    }

    @Test fun hashMatchPassesMismatchFails() {
        assertEquals(StepStatus.PASSED, UpdateVerification.checkHash("sha256:$h", h).status)
        val bad = UpdateVerification.checkHash("sha256:$h", "b".repeat(64))
        assertEquals(StepStatus.FAILED, bad.status)
        assertEquals(h, bad.expected)
    }

    @Test fun missingDigestIsSkippedNotPassed() {
        val r = UpdateVerification.checkHash(null, h)
        assertEquals(StepStatus.SKIPPED, r.status)
        assertEquals(h, r.actual)
    }

    @Test fun packageMustMatch() {
        assertEquals(StepStatus.PASSED, UpdateVerification.checkPackage("de.gymtracker", "de.gymtracker").status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkPackage("de.gymtracker", "evil.app").status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkPackage("de.gymtracker", null).status)
    }

    @Test fun signatureNeedsIdenticalNonEmptySets() {
        assertEquals(StepStatus.PASSED, UpdateVerification.checkSignature(setOf("AA", "bb"), setOf("bb", "aa")).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkSignature(setOf("aa"), setOf("bb")).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkSignature(setOf("aa"), setOf("aa", "bb")).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkSignature(setOf("aa"), emptySet()).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkSignature(emptySet(), emptySet()).status)
    }

    @Test fun versionMustBeNewer() {
        assertEquals(StepStatus.PASSED, UpdateVerification.checkVersion(41, 42).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkVersion(41, 41).status)
        assertEquals(StepStatus.FAILED, UpdateVerification.checkVersion(41, 40).status)
    }

    @Test fun stateFinishesOnlyWhenAllDoneOrOneFailed() {
        var s = VerifyState()
        assertFalse(s.finished)
        VerifyStep.entries.forEach { s = s.with(StepState(it, StepStatus.PASSED)) }
        assertTrue(s.passed)
        s = VerifyState().with(StepState(VerifyStep.HASH, StepStatus.FAILED))
        assertTrue(s.finished)
        assertFalse(s.passed)
        s = VerifyState().with(StepState(VerifyStep.HASH, StepStatus.SKIPPED))
        assertFalse(s.finished)
    }

    @Test fun shortFingerprint() {
        assertEquals("aaaa aaaa … aaaa", UpdateVerification.short(h))
    }
}
