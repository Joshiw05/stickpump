package de.gymtracker.ui.nutrition

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow

/** Das Sprachmodell der Foto-Erkennung auf dem Gerät. */
sealed interface PhotoModel {
    /** Nicht geladen. [partial]: Ein angefangener Download lässt sich fortsetzen. [problem] ist eine anzeigbare Meldung. */
    data class Missing(val partial: Boolean = false, val problem: String? = null) : PhotoModel
    /** [problem] ist gesetzt, solange die Verbindung fehlt und der Download es weiter versucht. */
    data class Loading(val doneMb: Long, val totalMb: Long, val problem: String? = null) : PhotoModel
    data object Ready : PhotoModel
}

/** Startet Kamera oder Galerie. */
class PhotoPicker(val take: () -> Unit, val choose: () -> Unit)

/**
 * Liest ein Foto einer Mahlzeit mit einem Modell auf dem Gerät. Es nennt nur Lebensmittel und Gramm, die Nährwerte kommen aus der Datenbank.
 * Gibt es nur unter Android ([de.gymtracker.ui.PlatformUi.mealPhotos]).
 */
interface MealPhotoReader {
    val model: StateFlow<PhotoModel>

    /** Falsch auf Geräten mit so wenig Arbeitsspeicher, dass die Auswertung wahrscheinlich abbricht. */
    val enoughMemory: Boolean

    fun cancelDownload()

    /** Löscht das Modell und einen angefangenen Download. */
    fun delete()

    /** Antwort des Modells im Wortlaut. Abbrechen der Coroutine bricht auch das Rechnen ab. */
    suspend fun read(jpeg: ByteArray, hint: String): String

    /** Gibt den Arbeitsspeicher des Modells frei. */
    fun release()

    /** Startet den Download. Er läuft weiter, wenn das Display sperrt. */
    @Composable fun rememberDownload(): () -> Unit

    /** [onPhoto] bekommt das Bild aufrecht als JPEG, [onProblem] eine anzeigbare Meldung. */
    @Composable fun rememberPicker(onPhoto: (ByteArray) -> Unit, onProblem: (String) -> Unit): PhotoPicker
}
