package de.gymtracker.ui

import androidx.compose.runtime.Composable
import de.gymtracker.ui.onboarding.OnboardingPage
import de.gymtracker.ui.onboarding.OnboardingViewModel

/** Bildschirme und Abschnitte, die es nur auf einer Plattform gibt oder die dort anders arbeiten. */
interface PlatformUi {
    /** Versionsname ohne Zusatz, z. B. "4.0.1". */
    val appVersion: String

    /** Name des Gesundheitsdienstes, null = hier (noch) nicht angebunden. */
    val healthService: String?

    /** Gibt es eine Kamera für den Barcode-Scan? */
    val canScan: Boolean

    /** Gibt es die automatische Sicherung in einen Ordner? */
    val hasAutoBackup: Boolean

    /** Schritte der Einrichtung, die diese Plattform nicht kann. */
    val hiddenOnboardingPages: Set<OnboardingPage>

    @Composable fun HealthSection()
    @Composable fun AutoBackupSection()

    /** Suche nach einer neuen Version auf der Seite "Version und Patchnotes". */
    @Composable fun UpdateSection()

    /** Kamerabild mit [de.gymtracker.ui.nutrition.ScanFrame]. Ohne Erlaubnis erscheint [denied]. */
    @Composable fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit)

    /** Inhalt eines Einrichtungsschritts: [OnboardingPage.RESTORE], [OnboardingPage.HEALTH] oder [OnboardingPage.BACKUP]. */
    @Composable fun OnboardingStep(page: OnboardingPage, viewModel: OnboardingViewModel)
}
