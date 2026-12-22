package de.gymtracker.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseParserTest {
    private val body = """[{"tag_name":"v4.1.0","draft":false,"prerelease":true,"body":null,"assets":[
        {"name":"Stickpump.apk","size":1,"browser_download_url":"https://x/Stickpump.apk"},
        {"name":"Stickpump-4.1.0.apk","size":17000000,"browser_download_url":"https://x/Stickpump-4.1.0.apk"},
        {"name":"Stickpump-4.1.0.ipa","size":30000000,"browser_download_url":"https://x/Stickpump-4.1.0.ipa"}]},
        {"tag_name":"v4.0.1","assets":[]}]"""

    @Test fun picksTheVersionedFileOfThePlatform() {
        val apk = parseReleases(body, ".apk").first()
        assertEquals("https://x/Stickpump-4.1.0.apk", apk.fileUrl)
        assertEquals(17_000_000, apk.fileSize)
        assertTrue(apk.prerelease)
        assertEquals("", apk.notes)
        assertEquals("https://x/Stickpump-4.1.0.ipa", parseReleases(body, ".ipa").first().fileUrl)
    }

    @Test fun releaseWithoutFilesHasNoUrl() = assertNull(parseReleases(body, ".apk").last().fileUrl)

    @Test fun unreadableAnswerIsReported() {
        assertFailsWith<UpdateException> { parseReleases("<html>", ".apk") }
        assertFailsWith<UpdateException> { parseReleases("{}", ".apk") }
    }
}
