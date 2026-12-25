package de.gymtracker.ui

import androidx.compose.runtime.Composable
import de.gymtracker.data.nutrition.JsonPoster
import de.gymtracker.data.update.Updater
import de.gymtracker.ui.settings.AutoBackupViewModel

/**
 * Was auf jeder Plattform anders arbeitet oder heißt. Android und iOS haben denselben Funktionsumfang, deshalb gibt es hier
 * nur Schalter für das, was Apple Web-Apps verwehrt ([hasHealth], [hasBackupFolder]), und [rememberDriveConnect].
 */
interface PlatformUi {
    /** Versionsname ohne Zusatz, z. B. "4.0.1". */
    val appVersion: String

    /** Name des Gesundheitsdienstes. */
    val healthService: String

    /** Wo man dem Dienst die Freigabe wieder entzieht. */
    val healthRevokePath: String

    /** Was man tun kann, wenn der Dienst auf dem Gerät fehlt. */
    val healthMissingHint: String

    /** Beispiele für Orte, die als Sicherungsordner taugen. */
    val folderExamples: String

    /** Gibt es eine Kamera für den Barcode-Scan? */
    val canScan: Boolean

    /** Gibt es einen Gesundheitsdienst? Nur in der Web-App nicht, dort entfallen die Seiten dazu. */
    val hasHealth: Boolean get() = true

    /** Kann die App dauerhaft in einen Ordner schreiben? Die Web-App kann es nicht und erinnert stattdessen ([de.gymtracker.AppGraph.backupReminder]). */
    val hasBackupFolder: Boolean get() = true

    /** Demo auf der Webseite: Beispieldaten ohne Speicher. Sicherung, Spenden und Teilen entfallen. */
    val isDemo: Boolean get() = false

    /** Sucht und installiert der Nutzer Updates selbst? Die Web-App lädt neue Fassungen von allein, dort entfällt der Abschnitt. */
    val hasUpdater: Boolean get() = true
    val updater: Updater

    /** Hinweis, wie man die Web-App einrichtet. Nur im Browser, native Apps sind schon installiert. */
    val appInstall: AppInstall? get() = null

    /** HTTP-POST für "Lebensmittel teilen". Wird nur auf ausdrücklichen Tipp aufgerufen. */
    val poster: JsonPoster

    /** Kamerabild mit [de.gymtracker.ui.nutrition.ScanFrame]. Ohne Erlaubnis erscheint [denied]. */
    @Composable fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit)

    /** Fragt die Berechtigungen des Gesundheitsdienstes an. [onResult] bekommt alle danach erteilten. */
    @Composable fun rememberHealthPermissions(onResult: (Set<String>) -> Unit): (Set<String>) -> Unit

    /** Verbindet direkt mit Google Drive und meldet das Ergebnis an [viewModel]. Null, wenn die Plattform dafür keine Anmeldung hat. */
    @Composable fun rememberDriveConnect(viewModel: AutoBackupViewModel): ((forRestore: Boolean) -> Unit)?
}
