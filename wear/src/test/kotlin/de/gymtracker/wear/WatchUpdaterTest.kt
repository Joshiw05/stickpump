package de.gymtracker.wear

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.junit.Test

class WatchUpdaterTest {
    private fun zip(name: String, content: ByteArray) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry(name)); it.write(content); it.closeEntry() }
    }.toByteArray().inputStream()

    @Test
    fun offersOnlyWhatThePhoneRuns() {
        assertEquals("4.10.0", WatchUpdater.offer("4.10.0", "4.9.1"))
        assertNull(WatchUpdater.offer("4.3.0", "4.3.0"))
        assertNull(WatchUpdater.offer("4.2.0", "4.3.0"))
        assertNull(WatchUpdater.offer("", "4.3.0"))
        assertNull(WatchUpdater.offer("9/../evil", "4.3.0"))
    }

    @Test
    fun urlMatchesTheReleaseWorkflow() {
        assertEquals("https://github.com/Joshiw05/stickpump/releases/download/v4.3.0/Stickpump-Uhr-4.3.0.zip", WatchUpdater.updateUrl("4.3.0"))
        assertFailsWith<IllegalArgumentException> { WatchUpdater.updateUrl("4.3.0/../..") }
    }

    @Test
    fun takesTheApkOutOfTheZip() {
        val target = File.createTempFile("update", ".apk")
        val bytes = ByteArray(200_000) { it.toByte() }
        WatchUpdater.extractApk(zip("Stickpump-Uhr.apk", bytes), target)
        assertContentEquals(bytes, target.readBytes())
        assertFailsWith<IOException> { WatchUpdater.extractApk(zip("lies.mich", bytes), target) }
        target.delete()
    }
}
