package de.gymtracker.data.backup

import de.gymtracker.core.backup.AutoBackupPlanner
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.backup.BackupInterval
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Speicher-Ordner im Arbeitsspeicher als Ersatz für SAF. */
private class FakeFolder : StreamFolder {
    val files = linkedMapOf<String, ByteArray>()
    var failCreate = false
    var failWriteAfterCreate = false

    private fun entry(name: String) = FolderEntry(name, "mem:$name", files[name]?.size?.toLong() ?: 0L, 0L)

    override suspend fun list() = files.keys.map(::entry)
    override suspend fun create(name: String): FolderEntry {
        if (failCreate) throw BackupException("Ordner nicht erreichbar")
        files[name] = ByteArray(0)
        return entry(name)
    }
    override suspend fun openForWrite(entry: FolderEntry): OutputStream = object : ByteArrayOutputStream() {
        override fun close() {
            super.close()
            files[entry.name] = toByteArray()
        }
    }
    override suspend fun openForRead(entry: FolderEntry): InputStream = ByteArrayInputStream(files.getValue(entry.name))
    override suspend fun delete(entry: FolderEntry) { files.remove(entry.name) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AutoBackupRunnerTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var store: AutoBackupStore
    private lateinit var folder: FakeFolder
    private var now = 1_800_000_000_000L
    private var exportFails = false
    private var restored: ByteArray? = null
    private lateinit var runner: AutoBackupRunner

    @Before
    fun setUp() {
        ctx.getSharedPreferences(AutoBackupStore.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        store = AutoBackupStore(ctx)
        folder = FakeFolder()
        runner = AutoBackupRunner(
            store = store,
            nowMs = { now },
            zone = { TimeZone.of("UTC") },
            folderOf = {
                StreamBackupFolder(
                    folder,
                    exporter = { out ->
                        if (exportFails) { out.write(1); throw BackupException("Export kaputt") }
                        out.write("zip-${now}".toByteArray())
                        BackupInfo("2026-12-19T10:00:00Z", "1", 12)
                    },
                    restorer = { input -> restored = input.readBytes(); BackupInfo("2026-12-19T10:00:00Z", "1", 1) },
                )
            },
        )
    }

    private fun run(force: Boolean) = runBlocking { runner.run(force) }

    @Test fun withoutFolderNothingHappens() {
        assertEquals(AutoBackupResult.NoFolder, run(force = true))
        assertTrue(folder.files.isEmpty())
    }

    @Test fun successWritesNamedFileAndRecordsTime() {
        store.setFolder("content://tree/x", "Backups")
        val r = run(force = true)
        assertIs<AutoBackupResult.Success>(r)
        assertEquals(1, folder.files.size)
        val name = folder.files.keys.single()
        assertTrue(name.startsWith("stickpump-auto-") && name.endsWith(".zip"), name)
        assertTrue(folder.files.getValue(name).isNotEmpty())
        assertEquals(now, store.current.lastSuccessMs)
        assertNull(store.current.lastError)
    }

    @Test fun skipsWhenNotDueUnlessForced() {
        store.setFolder("content://tree/x", "Backups")
        run(force = true)
        now += 3_600_000
        assertEquals(AutoBackupResult.NotDue, run(force = false))
        assertEquals(1, folder.files.size)
        now += 24L * 3_600_000
        assertIs<AutoBackupResult.Success>(run(force = false))
        assertEquals(2, folder.files.size)
    }

    @Test fun weeklyIntervalWaitsLonger() {
        store.setFolder("content://tree/x", "Backups")
        store.setInterval(BackupInterval.WEEKLY)
        run(force = true)
        now += 3L * 24 * 3_600_000
        assertEquals(AutoBackupResult.NotDue, run(force = false))
    }

    @Test fun rotationKeepsNewestAndNeverTouchesForeignFiles() {
        store.setFolder("content://tree/x", "Backups")
        store.setKeep(3)
        folder.files["urlaubsfoto.jpg"] = byteArrayOf(1)
        folder.files["GymTracker-Sicherung-2026-12-01.zip"] = byteArrayOf(2)
        repeat(6) { i ->
            now += 25L * 3_600_000 + i * 1000
            assertIs<AutoBackupResult.Success>(run(force = false))
        }
        val own = folder.files.keys.filter { AutoBackupPlanner.isAutoBackup(it) }.sorted()
        assertEquals(3, own.size)
        assertTrue("urlaubsfoto.jpg" in folder.files && "GymTracker-Sicherung-2026-12-01.zip" in folder.files)
        // die frisch geschriebene (neueste) Sicherung ist erhalten
        assertTrue(folder.files.getValue(own.last()).decodeToString().contains("$now"))
    }

    @Test fun failedExportRemovesPartialFileAndRecordsError() {
        store.setFolder("content://tree/x", "Backups")
        exportFails = true
        val r = run(force = true)
        assertIs<AutoBackupResult.Failed>(r)
        assertTrue(folder.files.isEmpty())
        assertEquals("Export kaputt", store.current.lastError)
        assertNull(store.current.lastSuccessMs)
        exportFails = false
        assertIs<AutoBackupResult.Success>(run(force = true))
        assertNull(store.current.lastError)
    }

    @Test fun unreachableFolderIsReportedNotThrown() {
        store.setFolder("content://tree/x", "Backups")
        folder.failCreate = true
        val r = run(force = true)
        assertIs<AutoBackupResult.Failed>(r)
        assertNotNull(store.current.lastError)
    }

    @Test fun listsOnlyOwnBackupsNewestFirstAndRestoresBytes() = runBlocking {
        store.setFolder("content://tree/x", "Backups")
        folder.files["gymtracker-auto-20261201-080000.zip"] = byteArrayOf(1)
        folder.files["gymtracker-auto-20261215-080000.zip"] = byteArrayOf(2, 3)
        folder.files["fremd.zip"] = byteArrayOf(9)
        val list = runner.listBackups()
        assertEquals(listOf("gymtracker-auto-20261215-080000.zip", "gymtracker-auto-20261201-080000.zip"), list.map { it.name })
        runner.restoreFrom(list.first())
        assertEquals(listOf<Byte>(2, 3), restored?.toList())
        assertFalse(folder.files.isEmpty())
    }

    @Test fun folderSettingIsNotPartOfBackedUpPreferences() {
        store.setFolder("content://tree/x", "Backups")
        // eigene Datei "autobackup", nicht "settings": BackupManager sichert nur "settings" und "profile".
        assertEquals("content://tree/x", ctx.getSharedPreferences(AutoBackupStore.PREFS, Context.MODE_PRIVATE).getString("folderUri", null))
        assertNull(ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("folderUri", null))
    }
}
