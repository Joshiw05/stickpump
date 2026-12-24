package de.gymtracker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.backup.BackupFolder
import de.gymtracker.data.backup.BackupScheduler
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.backup.IosBackup
import de.gymtracker.data.backup.IosBackupFolder
import de.gymtracker.data.backup.IosBackupScheduler
import de.gymtracker.data.bundledAssets
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.health.AppleHealthGateway
import de.gymtracker.data.health.HealthGateway
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.openFoodDatabase
import de.gymtracker.data.update.IosUpdater
import de.gymtracker.data.update.SigningStore
import de.gymtracker.data.update.Updater
import de.gymtracker.data.update.scheduleSigningNotification
import de.gymtracker.data.update.signingPeriod
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.training.WorkoutBanner
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.Foundation.NSBundle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/** Ergänzt [AppGraph] um die iOS-Teile. */
class IosGraph(private val scope: CoroutineScope, private val onRestart: () -> Unit) : AppGraph() {
    override val db by lazy { openGymDatabase() }
    override val foodDb by lazy { openFoodDatabase() }
    override val assets = bundledAssets()
    override val haptics = Haptics {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
    override val restNotifier: RestNotifier = LocalNotificationRestNotifier()
    private val iosBackup by lazy { IosBackup(db, settings, ::prefs, platform.appVersion, onRestart = onRestart) }
    override val backup: BackupService get() = iosBackup
    override val backupScheduler: BackupScheduler by lazy { IosBackupScheduler(scope) { backupRunner } }
    override fun backupFolder(uri: String): BackupFolder = IosBackupFolder(uri, iosBackup)
    override val healthGateway: HealthGateway = AppleHealthGateway
    override fun prefs(name: String) = keyValueStore(name)

    override val platform: PlatformUi = IosUi
    override val signing by lazy { signingPeriod()?.let { SigningStore(prefs(SigningStore.PREFS), it, schedule = ::scheduleSigningNotification) } }
}

internal object IosUi : PlatformUi {
    override val appVersion = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""
    override val healthService = "Apple Health"
    override val healthRevokePath = "Health > Profilbild > Apps > Stickpump"
    override val healthMissingHint = "Manche Sideloading-Tools entfernen beim Signieren das Recht dafür."
    override val folderExamples = "iCloud Drive, Google Drive, Nextcloud oder auf dem iPhone selbst"
    /** Nur bei Installation über AltStore (Profil liegt in der App). TestFlight und App Store aktualisieren selbst. */
    override val updater: Updater? = if (NSBundle.mainBundle.pathForResource("embedded", "mobileprovision") != null) IosUpdater else null
    override val canScan get() = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) != null

    @Composable override fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) =
        de.gymtracker.ui.nutrition.BarcodeCamera(active, onCode, denied)

    @Composable
    override fun rememberHealthPermissions(onResult: (Set<String>) -> Unit): (Set<String>) -> Unit {
        val scope = rememberCoroutineScope()
        val result by rememberUpdatedState(onResult)
        return remember(scope) { { wanted -> scope.launch { result(AppleHealthGateway.request(wanted)) } } }
    }

    /** Google verlangt für iOS eine eigene Anmeldung. Bis dahin geht Google Drive über die Ordnerauswahl. */
    @Composable override fun rememberDriveConnect(viewModel: AutoBackupViewModel): ((forRestore: Boolean) -> Unit)? = null
}

/**
 * iOS erlaubt keinen laufenden Dienst im Hintergrund. Stattdessen wird das Pausenende als Mitteilung geplant.
 * Ist die App offen, zeigt iOS sie nicht an, dann meldet sich die Haptik.
 */
private class LocalNotificationRestNotifier : RestNotifier {
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private var plannedEndMs: Long? = null

    /** Tipp auf die Mitteilung zum Pausenende öffnet das laufende Training. Als Feld, weil iOS den Delegate nur schwach hält. */
    private val tapHandler = object : NSObject(), UNUserNotificationCenterDelegateProtocol {
        override fun userNotificationCenter(
            center: UNUserNotificationCenter, didReceiveNotificationResponse: UNNotificationResponse, withCompletionHandler: () -> Unit,
        ) {
            if (didReceiveNotificationResponse.notification.request.identifier == ID) AppState.openWorkoutRequest.value = true
            withCompletionHandler()
        }
    }

    init { center.delegate = tapHandler }

    override fun show(banner: WorkoutBanner) {
        if (banner.restEndAtMs == plannedEndMs) return
        stop()
        val end = banner.restEndAtMs ?: return
        val seconds = (end - Clock.System.now().toEpochMilliseconds()) / 1000.0
        if (seconds <= 0) return
        plannedEndMs = end
        val content = UNMutableNotificationContent().apply {
            setTitle("Los!")
            setBody(listOf(banner.title, banner.text).filter { it.isNotBlank() }.joinToString(" · "))
            setSound(UNNotificationSound.defaultSound)
        }
        center.addNotificationRequest(
            UNNotificationRequest.requestWithIdentifier(ID, content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)), null,
        )
    }

    override fun stop() {
        plannedEndMs = null
        center.removePendingNotificationRequestsWithIdentifiers(listOf(ID))
    }

    private companion object { const val ID = "rest-end" }
}
