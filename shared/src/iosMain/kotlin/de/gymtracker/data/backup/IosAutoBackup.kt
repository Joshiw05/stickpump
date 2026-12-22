@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package de.gymtracker.data.backup

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid

/** Kennung für einen im Dateidialog gewählten Ordner, die einen Neustart übersteht. Null, wenn iOS den Zugriff verweigert. */
internal fun folderBookmark(url: NSURL): String? {
    val access = url.startAccessingSecurityScopedResource()
    try {
        return url.bookmarkDataWithOptions(0u, null, null, null)?.base64EncodedStringWithOptions(0u)
    } finally {
        if (access) url.stopAccessingSecurityScopedResource()
    }
}

/**
 * Ein in "Dateien" gewählter Ordner, auch aus iCloud Drive oder von anderen Anbietern. Zugriffe laufen über [NSFileCoordinator],
 * damit iOS ausgelagerte Dateien vorher lädt und der Anbieter Änderungen hochlädt.
 */
internal class IosBackupFolder(private val bookmark: String, private val backup: IosBackup) : BackupFolder {
    private val files = NSFileManager.defaultManager

    override suspend fun list(): List<FolderEntry> = access { folder ->
        val names = files.contentsOfDirectoryAtPath(folder.path!!, null) ?: throw unreachable()
        names.filterIsInstance<String>().map { raw ->
            val attributes = files.attributesOfItemAtPath("${folder.path}/$raw", null)
            // iCloud ersetzt ausgelagerte Dateien durch Platzhalter wie ".Name.zip.icloud".
            val name = if (raw.startsWith(".") && raw.endsWith(PLACEHOLDER)) raw.drop(1).removeSuffix(PLACEHOLDER) else raw
            FolderEntry(
                name = name, id = name,
                size = (attributes?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0,
                modifiedMs = ((attributes?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970 ?: 0.0).times(1000).toLong(),
            )
        }
    }

    /** Die Datei entsteht erst beim Schreiben, dann gleich vollständig. */
    override suspend fun create(name: String) = FolderEntry(name, name, 0, 0)

    override suspend fun export(entry: FolderEntry): BackupInfo = withTemp { temp ->
        val info = backup.exportTo(temp)
        access { folder ->
            coordinate(folder.child(entry.id), write = true) { url ->
                files.removeItemAtURL(url, null)
                if (!files.copyItemAtPath(temp, url.path!!, null)) throw BackupException("In den Ordner kann nicht geschrieben werden. Ist genug Platz frei?")
            }
        }
        info
    }

    override suspend fun restore(entry: FolderEntry): BackupInfo = withTemp { temp ->
        access { folder ->
            coordinate(folder.child(entry.id), write = false) { url ->
                if (!files.copyItemAtPath(url.path!!, temp, null)) throw BackupException("Datei konnte nicht geöffnet werden.")
            }
        }
        backup.restoreFrom(temp)
    }

    override suspend fun delete(entry: FolderEntry) = access { folder ->
        coordinate(folder.child(entry.id), write = true) { url ->
            if (!files.removeItemAtURL(url, null)) throw BackupException("Datei konnte nicht gelöscht werden.")
        }
    }

    private fun NSURL.child(name: String) = checkNotNull(URLByAppendingPathComponent(name))

    private fun unreachable() = BackupException("Der Sicherungsordner ist nicht erreichbar. Bitte den Ordner neu wählen.")

    private suspend fun <R> access(block: (NSURL) -> R): R = withContext(Dispatchers.IO) {
        val data = NSData.create(base64EncodedString = bookmark, options = 0u) ?: throw unreachable()
        val url = NSURL.URLByResolvingBookmarkData(data, 0u, null, null, null) ?: throw unreachable()
        val access = url.startAccessingSecurityScopedResource()
        try { block(url) } finally { if (access) url.stopAccessingSecurityScopedResource() }
    }

    /** Fehler aus [block] dürfen nicht durch den Objective-C-Aufruf laufen und werden deshalb erst danach geworfen. */
    private fun coordinate(url: NSURL, write: Boolean, block: (NSURL) -> Unit) = memScoped {
        val error = alloc<ObjCObjectVar<NSError?>>()
        var result: Result<Unit>? = null
        val run = { target: NSURL? -> result = runCatching { block(target ?: url) } }
        val coordinator = NSFileCoordinator()
        if (write) coordinator.coordinateWritingItemAtURL(url, 0u, error.ptr, run) else coordinator.coordinateReadingItemAtURL(url, 0u, error.ptr, run)
        (result ?: throw BackupException(error.value?.localizedDescription ?: "Der Sicherungsordner ist nicht erreichbar.")).getOrThrow()
    }

    private inline fun <R> withTemp(block: (path: String) -> R): R {
        val path = NSTemporaryDirectory() + NSUUID().UUIDString + ".zip"
        try { return block(path) } finally { files.removeItemAtPath(path, null) }
    }

    private companion object { const val PLACEHOLDER = ".icloud" }
}

/**
 * iOS garantiert keine Hintergrundarbeit zu festen Zeiten. Fällige Sicherungen laufen deshalb beim Öffnen der App,
 * die nach dem Training sofort. Verlässt der Nutzer die App dabei, gibt iOS ihr noch etwas Zeit zum Fertigwerden.
 */
internal class IosBackupScheduler(private val scope: CoroutineScope, private val runner: () -> AutoBackupRunner) : BackupScheduler {
    override fun sync() = Unit
    override fun onAppOpened() = run(force = false)
    override fun backupAfterWorkout() = run(force = true)

    private fun run(force: Boolean) {
        scope.launch(Dispatchers.Main) {
            val app = UIApplication.sharedApplication
            var task = UIBackgroundTaskInvalid
            fun end() { app.endBackgroundTask(task); task = UIBackgroundTaskInvalid }
            task = app.beginBackgroundTaskWithExpirationHandler { end() }
            // Fehler speichert der Runner, die Einstellungen zeigen sie.
            try { withContext(Dispatchers.IO) { runner().run(force) } } finally { end() }
        }
    }
}
