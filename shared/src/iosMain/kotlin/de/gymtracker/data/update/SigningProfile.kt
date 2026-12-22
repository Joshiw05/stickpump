package de.gymtracker.data.update

import de.gymtracker.core.release.SigningExpiry
import de.gymtracker.core.release.SigningExpiryRules
import de.gymtracker.core.release.SigningPeriod
import de.gymtracker.ui.settings.expiryText
import kotlin.time.Clock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.datetime.TimeZone
import platform.Foundation.NSBundle
import platform.Foundation.NSISOLatin1StringEncoding
import platform.Foundation.NSString
import platform.Foundation.stringWithContentsOfFile
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter

/** Laufzeit aus dem Profil, das beim Signieren in die App kommt. Null im Simulator und bei Installation über den App Store. */
@OptIn(ExperimentalForeignApi::class)
internal fun signingPeriod(): SigningPeriod? {
    val path = NSBundle.mainBundle.pathForResource("embedded", "mobileprovision") ?: return null
    // Der lesbare Teil steckt in Binärdaten. Latin-1 kennt jedes Byte, daher geht das Lesen nie schief.
    return NSString.stringWithContentsOfFile(path, NSISOLatin1StringEncoding, null)?.let(SigningExpiryRules::parse)
}

private const val ID = "signing-expiry"

/** Mitteilung einen Tag vor dem Ablauf. Ersetzt eine früher geplante. */
internal fun scheduleSigningNotification(expiry: SigningExpiry) {
    val center = UNUserNotificationCenter.currentNotificationCenter()
    center.removePendingNotificationRequestsWithIdentifiers(listOf(ID))
    val seconds = (expiry.notifyAt - Clock.System.now()).inWholeSeconds
    if (seconds <= 0) return
    val latest = if (expiry.estimated) "spätestens " else ""
    val content = UNMutableNotificationContent().apply {
        setTitle("Stickpump läuft ${latest}morgen ab")
        setBody(
            "Öffne AltStore und tippe auf „Refresh“. Die Signatur gilt nur noch bis ${expiryText(expiry.at, expiry.notifyAt, TimeZone.currentSystemDefault())}, danach " +
                "startet die App nicht mehr. Deine Daten bleiben erhalten.",
        )
        setSound(UNNotificationSound.defaultSound)
    }
    center.addNotificationRequest(
        UNNotificationRequest.requestWithIdentifier(ID, content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds.toDouble(), repeats = false)), null,
    )
}
