package de.gymtracker

import androidx.compose.runtime.Composable
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.backup.IosBackup
import de.gymtracker.data.bundledAssets
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.openFoodDatabase
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.onboarding.OnboardingPage
import de.gymtracker.ui.onboarding.OnboardingViewModel
import de.gymtracker.ui.training.WorkoutBanner
import kotlin.time.Clock
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.Foundation.NSBundle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter

/** Ergänzt [AppGraph] um die iOS-Teile. Automatische Sicherung und Apple Health fehlen noch, siehe `docs/IOS-PLAN.md`. */
class IosGraph(private val onRestart: () -> Unit) : AppGraph() {
    override val db by lazy { openGymDatabase() }
    override val foodDb by lazy { openFoodDatabase() }
    override val assets = bundledAssets()
    override val haptics = Haptics {
        UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
    override val restNotifier: RestNotifier = LocalNotificationRestNotifier()
    override val backup: BackupService by lazy { IosBackup(db, settings, ::prefs, platform.appVersion, onRestart = onRestart) }
    override fun prefs(name: String) = keyValueStore(name)

    override val platform: PlatformUi = IosUi
}

internal object IosUi : PlatformUi {
    override val appVersion = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""
    override val healthService: String? = null
    override val hasAutoBackup = false
    override val canScan get() = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) != null
    override val hiddenOnboardingPages = setOf(OnboardingPage.RESTORE, OnboardingPage.HEALTH, OnboardingPage.BACKUP)

    @Composable override fun HealthSection() = Unit
    @Composable override fun AutoBackupSection() = Unit
    @Composable override fun UpdateSection() = Unit
    @Composable override fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) =
        de.gymtracker.ui.nutrition.BarcodeCamera(active, onCode, denied)
    @Composable override fun OnboardingStep(page: OnboardingPage, viewModel: OnboardingViewModel) = Unit
}

/**
 * iOS erlaubt keinen laufenden Dienst im Hintergrund. Stattdessen wird das Pausenende als Mitteilung geplant.
 * Ist die App offen, zeigt iOS sie nicht an, dann meldet sich die Haptik.
 */
private class LocalNotificationRestNotifier : RestNotifier {
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private var plannedEndMs: Long? = null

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
