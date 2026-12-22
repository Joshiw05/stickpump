package de.gymtracker.data.backup

/** Eine Datei im Sicherungsordner. [id] ist unter Android bei SAF die Dokument-URI, unter iOS der Dateiname. */
data class FolderEntry(val name: String, val id: String, val size: Long, val modifiedMs: Long)

/** Zugriff auf den vom Nutzer gewählten Sicherungsordner. */
interface BackupFolder {
    suspend fun list(): List<FolderEntry>
    suspend fun create(name: String): FolderEntry

    /** Schreibt eine vollständige Sicherung in die Datei. */
    suspend fun export(entry: FolderEntry): BackupInfo

    /** Stellt aus der Datei wieder her (strenge Prüfung und before-restore.zip im [BackupService]). */
    suspend fun restore(entry: FolderEntry): BackupInfo
    suspend fun delete(entry: FolderEntry)
}

/** Plant die regelmäßige Sicherung und die nach einem Training. */
interface BackupScheduler {
    /** Aktualisiert die Planung passend zur Konfiguration. */
    fun sync()

    /** Die App wurde geöffnet. */
    fun onAppOpened() = sync()

    /** Sicherung kurz nach einem beendeten Training. */
    fun backupAfterWorkout()
}

/** Wert im [AutoBackupStore] statt einer Ordner-URI, wenn die Sicherung direkt nach Google Drive geht. */
const val DRIVE_TARGET = "drive:appdata"
const val DRIVE_LABEL = "Google Drive (App-Daten)"
