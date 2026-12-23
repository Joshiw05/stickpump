package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

/** Ordner, dessen Dateien als Datenströme gelesen und geschrieben werden. */
interface StreamFolder {
    suspend fun list(): List<FolderEntry>
    suspend fun create(name: String): FolderEntry
    suspend fun openForWrite(entry: FolderEntry): OutputStream
    suspend fun openForRead(entry: FolderEntry): InputStream
    suspend fun delete(entry: FolderEntry)
}

/** Verbindet einen [StreamFolder] mit dem [BackupManager]. */
class StreamBackupFolder(
    private val files: StreamFolder,
    private val exporter: suspend (OutputStream) -> BackupInfo,
    private val restorer: suspend (InputStream) -> BackupInfo,
) : BackupFolder {
    override suspend fun list() = files.list()
    override suspend fun create(name: String) = files.create(name)
    override suspend fun export(entry: FolderEntry) = files.openForWrite(entry).use { exporter(it) }
    override suspend fun restore(entry: FolderEntry) = files.openForRead(entry).use { restorer(it) }
    override suspend fun delete(entry: FolderEntry) = files.delete(entry)
}

/** SAF-Ordner (Tree-URI mit dauerhafter Berechtigung): Google Drive, Nextcloud, lokale Ordner usw. */
class SafBackupFolder(private val context: Context, private val tree: Uri) : StreamFolder {
    private val resolver get() = context.contentResolver

    private val rootDoc: Uri
        get() = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    override suspend fun list(): List<FolderEntry> = withContext(Dispatchers.IO) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val cursor = resolver.query(children, projection, null, null, null)
            ?: throw BackupException(tr("Der Sicherungsordner ist nicht erreichbar.", "The backup folder is not reachable."))
        cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (c.getString(4) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                    add(FolderEntry(c.getString(1).orEmpty(), docUri.toString(), if (c.isNull(2)) 0L else c.getLong(2), if (c.isNull(3)) 0L else c.getLong(3)))
                }
            }
        }
    }

    override suspend fun create(name: String): FolderEntry = withContext(Dispatchers.IO) {
        val uri = try {
            DocumentsContract.createDocument(resolver, rootDoc, "application/zip", name)
        } catch (e: Exception) {
            throw BackupException(tr("Im Sicherungsordner konnte keine Datei angelegt werden. Bitte den Ordner neu wählen.", "No file could be created in the backup folder. Please choose the folder again."), e)
        } ?: throw BackupException(tr("Im Sicherungsordner konnte keine Datei angelegt werden. Bitte den Ordner neu wählen.", "No file could be created in the backup folder. Please choose the folder again."))
        // Manche Anbieter hängen eine Endung an oder ändern den Namen; der echte Name zählt für die Rotation.
        val real = resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: name
        FolderEntry(real, uri.toString(), 0L, 0L)
    }

    override suspend fun openForWrite(entry: FolderEntry): OutputStream = withContext(Dispatchers.IO) {
        resolver.openOutputStream(Uri.parse(entry.id), "wt") ?: throw BackupException(tr("Sicherungsdatei konnte nicht geöffnet werden.", "The backup file could not be opened."))
    }

    override suspend fun openForRead(entry: FolderEntry): InputStream = withContext(Dispatchers.IO) {
        resolver.openInputStream(Uri.parse(entry.id)) ?: throw BackupException(tr("Sicherungsdatei konnte nicht geöffnet werden.", "The backup file could not be opened."))
    }

    override suspend fun delete(entry: FolderEntry) {
        withContext(Dispatchers.IO) { DocumentsContract.deleteDocument(resolver, Uri.parse(entry.id)) }
    }
}
