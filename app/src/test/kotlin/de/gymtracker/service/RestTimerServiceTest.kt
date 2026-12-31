package de.gymtracker.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.AppState
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestTimerServiceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun setUp() {
        org.robolectric.shadows.ShadowAlarmManager.setAutoSchedule(true)
        AppState.inForeground = false
    }

    @After
    fun tearDown() {
        AppState.inForeground = false
    }

    private fun startIntent(endAt: Long) = Intent(ctx, RestTimerService::class.java)
        .putExtra(RestTimerService.EXTRA_END_AT, endAt)
        .putExtra(RestTimerService.EXTRA_TITLE, "Bankdrücken")
        .putExtra(RestTimerService.EXTRA_TEXT, "Satz 3/4 · 80 kg × 8")
        .putExtra(RestTimerService.EXTRA_STARTED_AT, 1_000L)

    @Test
    fun runningTimerShowsForegroundCountdownWithChronometer() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() + 60_000))
        val service = controller.create().startCommand(0, 1).get()
        val n = assertNotNull(shadowOf(service).lastForegroundNotification)
        assertTrue(n.extras.getBoolean("android.chronometerCountDown"), "Countdown, kein Hochzählen")
        assertEquals("Bankdrücken", n.extras.getCharSequence("android.title").toString())
        assertEquals("Danach: Satz 3/4 · 80 kg × 8", n.extras.getCharSequence("android.text").toString())
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        val open = shadowOf(n.contentIntent).savedIntent
        assertTrue(open.getBooleanExtra(RestTimerService.EXTRA_OPEN_WORKOUT, false), "Tippen öffnet das Training")
        assertNotNull(nm.getNotificationChannel(RestTimerService.CHANNEL_COUNTDOWN))
        assertNotNull(nm.getNotificationChannel(RestTimerService.CHANNEL_ALERT))
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel(RestTimerService.CHANNEL_COUNTDOWN).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(RestTimerService.CHANNEL_ALERT).importance)
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "vor Ablauf kein Alarm")
        controller.destroy()
    }

    @Test
    fun finishedRestInBackgroundAlertsAndWorkoutNotificationStays() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() + 50))
        val service = controller.create().startCommand(0, 1).get()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertNotNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "Pause vorbei muss gemeldet werden")
        assertTrue(!shadowOf(service).isStoppedBySelf, "Training läuft weiter")
        val n = assertNotNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_COUNTDOWN))
        assertTrue(!n.extras.getBoolean("android.chronometerCountDown"), "ohne Pause zählt die Trainingszeit hoch")
        assertEquals(1_000L, n.`when`)
        assertEquals("Satz 3/4 · 80 kg × 8", n.extras.getCharSequence("android.text").toString())
        controller.destroy()
    }

    @Test
    fun withoutRestNoAlertIsScheduled() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(0L))
        val service = controller.create().startCommand(0, 1).get()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMinutes(5))
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT))
        val n = assertNotNull(shadowOf(service).lastForegroundNotification)
        assertTrue(!n.extras.getBoolean("android.chronometerCountDown"))
        assertTrue(RestTimerService.running)
        controller.destroy()
        assertTrue(!RestTimerService.running)
    }

    @Test
    fun finishedTimerInForegroundStaysQuiet() {
        AppState.inForeground = true
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() + 50))
        controller.create().startCommand(0, 1)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "App sichtbar: ViewModel übernimmt")
        controller.destroy()
    }

    @Test
    fun stopActionCancelsPendingAlert() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() + 50))
        val service = controller.create().startCommand(0, 1).get()
        controller.destroy()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "nach destroy kein Alarm mehr")
        assertNotNull(service)
    }
}
