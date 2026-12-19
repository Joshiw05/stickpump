package de.gymtracker.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.AppState
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestTimerServiceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val nm get() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun setUp() {
        AppState.inForeground = false
    }

    @After
    fun tearDown() {
        AppState.inForeground = false
    }

    private fun startIntent(endAt: Long) = Intent(ctx, RestTimerService::class.java).putExtra("end_at", endAt)

    @Test
    fun runningTimerShowsForegroundCountdownWithChronometer() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() + 60_000))
        val service = controller.create().startCommand(0, 1).get()
        val n = assertNotNull(shadowOf(service).lastForegroundNotification)
        assertTrue(n.extras.getBoolean("android.chronometerCountDown"), "Countdown, kein Hochzählen")
        assertNotNull(nm.getNotificationChannel(RestTimerService.CHANNEL_COUNTDOWN))
        assertNotNull(nm.getNotificationChannel(RestTimerService.CHANNEL_ALERT))
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel(RestTimerService.CHANNEL_COUNTDOWN).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(RestTimerService.CHANNEL_ALERT).importance)
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "vor Ablauf kein Alarm")
        controller.destroy()
    }

    @Test
    fun finishedTimerInBackgroundAlertsAndStopsItself() {
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() - 1))
        val service = controller.create().startCommand(0, 1).get()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNotNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "Pause vorbei muss gemeldet werden")
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun finishedTimerInForegroundStaysQuiet() {
        AppState.inForeground = true
        val controller = Robolectric.buildService(RestTimerService::class.java, startIntent(System.currentTimeMillis() - 1))
        val service = controller.create().startCommand(0, 1).get()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertNull(shadowOf(nm).getNotification(RestTimerService.NOTIFICATION_ALERT), "App sichtbar: ViewModel übernimmt")
        assertTrue(shadowOf(service).isStoppedBySelf)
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
