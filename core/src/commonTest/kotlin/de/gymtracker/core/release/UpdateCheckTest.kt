package de.gymtracker.core.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class UpdateCheckTest {
    private fun rel(tag: String, draft: Boolean = false, apk: String? = "https://github.com/Joshiw05/stickpump/releases/download/$tag/Stickpump-${tag.removePrefix("v")}.apk") =
        RemoteRelease(tag, draft, true, apk, 1000, "")

    @Test fun newerReleaseIsOffered() {
        val s = UpdateCheck.evaluate("3.1.0-beta", listOf(rel("v3.1.0"), rel("v3.2.0"), rel("v3.0.0")))
        assertIs<UpdateStatus.Available>(s)
        assertEquals("3.2.0", s.release.version)
        assertEquals("3.1.0", s.current)
    }

    @Test fun compareIsNumericNotTextual() {
        val s = UpdateCheck.evaluate("3.9.0", listOf(rel("v3.10.0")))
        assertIs<UpdateStatus.Available>(s)
    }

    @Test fun sameOrOlderIsUpToDate() {
        assertIs<UpdateStatus.UpToDate>(UpdateCheck.evaluate("3.1.0-beta", listOf(rel("v3.1.0"), rel("v3.0.0"))))
    }

    @Test fun draftsAndReleasesWithoutApkAreIgnored() {
        val s = UpdateCheck.evaluate("3.1.0", listOf(rel("v3.3.0", draft = true), rel("v3.2.0", apk = null)))
        assertIs<UpdateStatus.UpToDate>(s)
    }

    @Test fun foreignDownloadHostIsRejected() {
        val s = UpdateCheck.evaluate("3.1.0", listOf(rel("v3.2.0", apk = "https://evil.example/Stickpump-3.2.0.apk")))
        assertIs<UpdateStatus.UpToDate>(s)
    }

    @Test fun releaseWithoutFileForThisPlatformIsIgnored() {
        assertIs<UpdateStatus.UpToDate>(UpdateCheck.evaluate("3.1.0", listOf(rel("v3.2.0")), ".ipa"))
    }

    @Test fun emptyListIsUpToDate() {
        assertIs<UpdateStatus.UpToDate>(UpdateCheck.evaluate("3.1.0", emptyList()))
    }

    @Test
    fun ipaComesOnlyFromTheIosRepo() {
        val ios = "https://github.com/Joshiw05/stickpump-ios/releases/download/v4.4.0/Stickpump-4.4.0.ipa"
        val old = "https://github.com/Joshiw05/stickpump/releases/download/v4.4.0/Stickpump-4.4.0.ipa"
        assertIs<UpdateStatus.Available>(UpdateCheck.evaluate("4.3.0", listOf(rel("v4.4.0", apk = ios)), ".ipa"))
        assertIs<UpdateStatus.UpToDate>(UpdateCheck.evaluate("4.3.0", listOf(rel("v4.4.0", apk = old)), ".ipa"))
        assertIs<UpdateStatus.UpToDate>(UpdateCheck.evaluate("4.3.0", listOf(rel("v4.4.0", apk = ios.replace(".ipa", ".apk"))), ".apk"))
    }
}
