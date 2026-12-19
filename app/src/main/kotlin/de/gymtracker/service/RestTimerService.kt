package de.gymtracker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import de.gymtracker.AppState
import de.gymtracker.MainActivity
import de.gymtracker.R

/**
 * Foreground-Service für den Pausentimer: hält den Prozess am Leben, zeigt den Countdown in der Benachrichtigung
 * und meldet das Pausenende (Vibration + Benachrichtigung), wenn die App im Hintergrund ist. Ist die App sichtbar,
 * übernimmt das ViewModel die Rückmeldung, damit nichts doppelt vibriert.
 */
class RestTimerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var endAtMs = 0L

    private val finish = Runnable {
        if (!AppState.inForeground) alert()
        stopForegroundCompat()
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            handler.removeCallbacks(finish)
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        endAtMs = intent?.getLongExtra(EXTRA_END_AT, 0L) ?: 0L
        createChannels()
        val notification = countdownNotification(endAtMs)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_COUNTDOWN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_COUNTDOWN, notification)
        }
        handler.removeCallbacks(finish)
        handler.postDelayed(finish, (endAtMs - System.currentTimeMillis()).coerceAtLeast(0))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(finish)
        super.onDestroy()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun countdownNotification(endAt: Long): Notification =
        NotificationCompat.Builder(this, CHANNEL_COUNTDOWN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.rest_notification_title))
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(endAt)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp())
            .build()

    private fun alert() {
        val n = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.rest_over))
            .setContentText(getString(R.string.rest_notification_over_text))
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp())
            .build()
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ALERT, n)
        vibrate()
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_COUNTDOWN, getString(R.string.rest_channel_countdown), NotificationManager.IMPORTANCE_LOW),
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERT, getString(R.string.rest_channel_alert), NotificationManager.IMPORTANCE_HIGH),
        )
    }

    companion object {
        const val CHANNEL_COUNTDOWN = "rest_countdown"
        const val CHANNEL_ALERT = "rest_alert"
        const val NOTIFICATION_COUNTDOWN = 1001
        const val NOTIFICATION_ALERT = 1002
        private const val EXTRA_END_AT = "end_at"
        private const val ACTION_STOP = "de.gymtracker.action.STOP_REST"

        /** Startet (oder aktualisiert) den Countdown bis [endAtMs]. Aus dem Vordergrund aufrufen. */
        fun start(context: Context, endAtMs: Long) {
            val intent = Intent(context, RestTimerService::class.java).putExtra(EXTRA_END_AT, endAtMs)
            try {
                context.startForegroundService(intent)
            } catch (_: RuntimeException) {
                // Start aus dem Hintergrund verboten: dann gibt es eben nur die Anzeige in der App.
            }
        }

        fun stop(context: Context) {
            // Kein Start, wenn der Service nicht läuft: startService mit STOP würde ihn sonst nur kurz hochfahren.
            context.stopService(Intent(context, RestTimerService::class.java))
        }
    }
}
