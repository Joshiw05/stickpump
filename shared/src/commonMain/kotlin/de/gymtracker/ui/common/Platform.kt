package de.gymtracker.ui.common

import androidx.compose.runtime.Composable

/** Eine Datei, die der Nutzer im Dateidialog gewählt hat. */
interface PickedFile {
    suspend fun readText(): String

    /** False, wenn der Nutzer das Speichern abgebrochen hat. */
    suspend fun writeText(text: String): Boolean
}

/** Dialog "Speichern unter". Die zurückgegebene Funktion öffnet ihn mit einem Namensvorschlag. */
@Composable
expect fun rememberSaveFile(mimeType: String, onPicked: (PickedFile) -> Unit): (suggestedName: String) -> Unit

/** Teilen-Menü des Systems. Die zurückgegebene Funktion legt eine Textdatei mit diesem Namen an und bietet sie anderen Apps an. */
@Composable
expect fun rememberShareFile(mimeType: String = "application/octet-stream"): (fileName: String, text: String) -> Unit

/** Dialog "Datei öffnen". */
@Composable
expect fun rememberOpenFile(mimeTypes: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit

/** Auswahl eines Ordners mit dauerhaftem Zugriff. [onPicked] bekommt die Kennung zum Speichern und den Namen für die Anzeige. */
@Composable
expect fun rememberPickFolder(onDenied: () -> Unit, onPicked: (uri: String, label: String) -> Unit): () -> Unit

/** Auswahl eines Videos auf dem Gerät als dauerhafter Verweis. */
@Composable
expect fun rememberPickVideo(onPicked: (uri: String) -> Unit): () -> Unit

/**
 * Auswahl eines Fotos aus der Galerie. [onPicked] bekommt es als JPEG, auf höchstens 1600 Pixel Kantenlänge verkleinert
 * (bleibt unter 1 MB). Bei Abbruch oder Fehler wird nichts gemeldet.
 */
@Composable
expect fun rememberPickPhoto(onPicked: (jpeg: ByteArray) -> Unit): () -> Unit

/** Öffnet einen Link oder ein lokales Video in der passenden App. */
@Composable
expect fun rememberOpenLink(): (uri: String) -> Unit

/** Während eines Trainings: Bildschirm anlassen und einmal nach der Erlaubnis für Benachrichtigungen fragen. */
@Composable
expect fun WorkoutScreenEffects()

/** In einem Dialogfenster aufrufen: Es öffnet und schließt aus der Mitte, siehe [StickMotion.DIALOG_IN_MS]. */
@Composable
expect fun DialogMotion()
