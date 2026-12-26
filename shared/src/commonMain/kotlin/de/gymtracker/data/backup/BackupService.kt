package de.gymtracker.data.backup

import de.gymtracker.ui.common.PickedFile

/** Fehler mit Meldung für die Oberfläche. */
class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Eckdaten einer Sicherung. */
data class BackupInfo(val createdAt: String, val appVersion: String, val bytes: Long)

/** Vollständige Sicherung in eine Datei und zurück. */
interface BackupService {
    /** Null, wenn der Nutzer den Speicherdialog abbricht (unter iOS erscheint er erst nach dem Schreiben). */
    suspend fun export(target: PickedFile): BackupInfo?
    suspend fun restore(source: PickedFile): BackupInfo

    /**
     * Nur Web: Baut die Datei vorab, damit der nächste [export] sofort das Teilen-Blatt öffnet. Safari verlangt dafür, dass der
     * Tipp des Nutzers noch frisch ist. Die vorbereitete Datei gilt wenige Minuten.
     */
    suspend fun prepare() = Unit

    /** Nach [restore] nötig, damit alle Speicher frisch geladen werden. */
    fun restartApp()

    /**
     * Ob [restartApp] den ganzen Prozess neu startet (Android). Unter iOS baut es nur einen neuen Graphen im selben Prozess:
     * Texte, die einmal pro Prozess entstehen (Enum-Beschriftungen, Patchnotes), bleiben dann in der alten Sprache.
     */
    val restartsProcess: Boolean get() = true
}
