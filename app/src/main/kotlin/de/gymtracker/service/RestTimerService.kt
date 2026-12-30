package de.gymtracker.service

import de.gymtracker.core.i18n.tr
import android.app.AlarmManager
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
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import de.gymtracker.AppState
import de.gymtracker.MainActivity
import de.gymtracker.R
import de.gymtracker.data.settings.withAppLanguage

/**
 * Foreground-Service für das laufende Training: dauerhafte Benachrichtigung mit aktueller Übung und nächstem Satz.
 * Läuft eine Pause, zählt sie als Countdown herunter, sonst zählt die Trainingszeit hoch. Das Pausenende wird
 * (Vibration + Benachrichtigung) gemeldet, wenn die App im Hintergrund ist; ist sie sichtbar, übernimmt das
 * ViewModel die Rückmeldung, damit nichts doppelt vibriert. Antippen öffnet das laufende Training.
 */
class RestTimerService : Service() {
    /** Benachrichtigungen folgen der App-Sprache, nicht der des Geräts. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLanguage())
    }


    private var endAtMs = 0L
    private var title = ""
    private var text = ""
    private var startedAtMs = 0L

    /** Pausenende: melden und die Benachrichtigung ohne Countdown weiterzeigen (das Training läuft weiter). */
    private val finish = AlarmManager.OnAlarmListener {
        if (!AppState.inForeground) alert()
        endAtMs = 0L
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_COUNTDOWN, workoutNotification())
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scheduleRestEnd(0L)
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        endAtMs = intent?.getLongExtra(EXTRA_END_AT, 0L) ?: 0L
        title = intent?.getStringExtra(EXTRA_TITLE) ?: getString(R.string.workout_notification_running)
        text = intent?.getStringExtra(EXTRA_TEXT).orEmpty()
        startedAtMs = intent?.getLongExtra(EXTRA_STARTED_AT, 0L)?.takeIf { it > 0 } ?: System.currentTimeMillis()
        createChannels()
        val notification = workoutNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_COUNTDOWN, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_COUNTDOWN, notification)
        }
        scheduleRestEnd(endAtMs)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        scheduleRestEnd(0L)
        super.onDestroy()
    }

    /** Ein Wecker statt einer Verzögerung im Code: Die steht still, solange das Handy bei dunklem Bildschirm schläft. 0 = keine Pause. */
    private fun scheduleRestEnd(endAtMs: Long) {
        val alarms = getSystemService(AlarmManager::class.java) ?: return
        alarms.cancel(finish)
        if (endAtMs <= 0) return
        val wait = (endAtMs - System.currentTimeMillis()).coerceAtLeast(0)
        alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, "Pausenende", finish, Handler(Looper.getMainLooper()))
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_WORKOUT, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Pause läuft: Countdown bis zum Pausenende. Sonst: Trainingszeit seit Start, hochzählend. */
    private fun workoutNotification(): Notification {
        val resting = endAtMs > System.currentTimeMillis()
        return NotificationCompat.Builder(this, CHANNEL_COUNTDOWN)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(if (resting && text.isNotEmpty()) tr("Danach: $text", "Then: $text") else text)
            .setSubText(getString(if (resting) R.string.workout_notification_rest else R.string.workout_notification_running))
            .setUsesChronometer(true)
            .setChronometerCountDown(resting)
            .setWhen(if (resting) endAtMs else startedAtMs)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp())
            .build()
    }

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
        internal const val EXTRA_END_AT = "end_at"
        internal const val EXTRA_TITLE = "title"
        internal const val EXTRA_TEXT = "text"
        internal const val EXTRA_STARTED_AT = "started_at"

        /** Extra am Öffnen-Intent: MainActivity springt ins laufende Training. */
        const val EXTRA_OPEN_WORKOUT = "de.gymtracker.extra.OPEN_WORKOUT"
        private const val ACTION_STOP = "de.gymtracker.action.STOP_REST"

        /** true, solange der Service läuft; dann reicht ein einfaches startService für Aktualisierungen. */
        @Volatile
        var running = false
            private set

        /**
         * Zeigt oder aktualisiert die Trainings-Benachrichtigung. [restEndAtMs] null = keine Pause.
         * Der erste Start muss aus dem Vordergrund kommen (Android 12+ verbietet Foreground-Services aus dem Hintergrund).
         */
        fun show(context: Context, title: String, text: String, startedAtMs: Long, restEndAtMs: Long?) {
            val intent = Intent(context, RestTimerService::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_TEXT, text)
                .putExtra(EXTRA_STARTED_AT, startedAtMs)
                .putExtra(EXTRA_END_AT, restEndAtMs ?: 0L)
            try {
                if (running) context.startService(intent) else context.startForegroundService(intent)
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
