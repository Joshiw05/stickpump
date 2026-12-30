package de.gymtracker.wear

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.Manifest.permission.BODY_SENSORS
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import de.gymtracker.core.watch.VitalsRecorder
import de.gymtracker.core.watch.WatchClient
import de.gymtracker.core.watch.WatchRest
import de.gymtracker.core.watch.doneSets
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Läuft, solange trainiert wird: misst den Puls, meldet das Pausenende und hält die App über das Symbol auf dem
 * Zifferblatt erreichbar. Endet von selbst mit dem Training, auch wenn es am Handy beendet wird.
 */
class WorkoutService : Service() {
    /** Benachrichtigung in der Sprache der App (Handy), nicht der Systemsprache der Uhr. */
    override fun attachBaseContext(newBase: Context) {
        val config = android.content.res.Configuration(newBase.resources.configuration)
            .apply { setLocale(java.util.Locale.forLanguageTag(de.gymtracker.core.i18n.AppLocale.language.tag)) }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private val store get() = (application as WearApp).store
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sensor by lazy { VitalsSensor(this) }
    private var measuring = false
    private val repSensor by lazy { RepSensor(this) }

    /** Satz, der nach der laufenden Pause gezählt wird. */
    private var countAfterRest: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            store.client.map { it.view()?.workout?.rest }.distinctUntilChanged().collect(::scheduleRestEnd)
        }
        scope.launch {
            combine(store.client, store.countReps) { client, on -> if (on) countTask(client) else null }.distinctUntilChanged().collect(::count)
        }
        scope.launch {
            store.client.map(::task).distinctUntilChanged().collectLatest { task ->
                if (task == null) finish() else {
                    // Cardio beginnt oder endet, oder ein neues Training ohne Lücke dazwischen: alte Messung beenden, sonst liefe sie weiter.
                    if (measuring) stopMeasuring()
                    measure(task)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notification = notification()
            val type = when {
                Build.VERSION.SDK_INT < 34 -> 0
                canMeasure() -> ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
                else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIFICATION, notification, type)
        } catch (e: RuntimeException) {
            // Neustart durch das System aus dem Hintergrund kann verboten sein. Beim nächsten Öffnen geht es weiter.
            Log.w(TAG, "Kein Vordergrunddienst", e)
            stopSelf()
            return START_NOT_STICKY
        }
        // Erlaubnis kam erst nach dem ersten Start.
        if (!measuring) task(store.client.value)?.let { scope.launch { measure(it) } }
        return START_STICKY
    }

    override fun onDestroy() {
        scheduleRestEnd(null)
        count(null)
        store.saveRecording()
        store.bpm.value = null
        store.vitals.value = null
        scope.cancel()
        super.onDestroy()
    }

    private fun canMeasure() =
        listOf(BODY_SENSORS, ACTIVITY_RECOGNITION).any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    /** Was gemessen wird: das Training und darin die laufende Cardio-Einheit (Start und Aktivität). */
    private data class Task(val workout: Long, val cardioStart: Long?, val activity: String?)

    private fun task(client: WatchClient): Task? {
        val run = client.cardio?.takeIf { it.stopped == null }
        return client.view()?.workout?.let { Task(it.startedAtMs, run?.startedAtMs, run?.activity) }
    }

    private suspend fun measure(task: Task) {
        if (measuring || !canMeasure()) return
        measuring = true
        try {
            measuring = sensor.start(task.activity) { resumed ->
                store.cardio.value = CardioLive()
                Listener(store.record(task.workout, sameMeasurement = resumed), cardio = task.activity != null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Uhr ohne Health Services oder ohne Erlaubnis: Training geht ohne Puls weiter.
            Log.w(TAG, "Keine Pulsmessung", e)
            measuring = false
        }
        while (measuring) {
            delay(SAVE_EVERY_MS)
            store.saveRecording()
        }
    }

    private suspend fun stopMeasuring() {
        measuring = false
        store.bpm.value = null
        store.vitals.value = null
        sensor.stop()
    }

    private suspend fun finish() {
        stopMeasuring()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private inner class Listener(private val recorder: VitalsRecorder, private val cardio: Boolean) : VitalsSensor.Listener {
        override fun onHeartRate(atMs: Long, bpm: Double) {
            synchronized(store) {
                recorder.heartRate(atMs, bpm)
                store.vitals.value = recorder.snapshot()
            }
            store.bpm.value = bpm.roundToInt()
        }

        override fun onCalories(total: Double) = synchronized(store) {
            recorder.calories(total)
            store.vitals.value = recorder.snapshot()
            if (cardio) store.cardio.update { it.copy(kcal = total.roundToInt()) }
        }
        override fun onDistance(meters: Double) = store.cardio.update { it.copy(distanceMeters = meters) }
        override fun onSignalLost() { store.bpm.value = 0 }
    }

    // Wiederholungen

    /** Gezählt wird außerhalb der Pause, je Satz von vorn. */
    private data class CountTask(val doneSets: Int, val restEndAtMs: Long?)

    private fun countTask(client: WatchClient): CountTask? =
        client.view()?.workout?.takeIf { client.cardio == null }?.let { CountTask(it.doneSets, it.rest?.endAtMs) }

    private fun count(task: CountTask?) {
        repSensor.stop()
        store.reps.value = null
        countAfterRest = null
        if (task == null) return
        if ((task.restEndAtMs ?: 0) > System.currentTimeMillis()) countAfterRest = task.doneSets else startCounting(task.doneSets)
    }

    private fun startCounting(doneSets: Int) {
        countAfterRest = null
        repSensor.start { store.reps.value = RepCount(doneSets, it) }
    }

    // Pausenende

    private val restOver = AlarmManager.OnAlarmListener {
        getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 500), -1))
        countAfterRest?.let(::startCounting)
    }

    /** Ein Wecker statt einer Verzögerung im Code, weil die Uhr bei dunklem Bildschirm schläft. */
    private fun scheduleRestEnd(rest: WatchRest?) {
        val alarms = getSystemService(AlarmManager::class.java) ?: return
        alarms.cancel(restOver)
        val wait = (rest ?: return).endAtMs - System.currentTimeMillis()
        if (wait <= 0) return
        alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, TAG, restOver, Handler(Looper.getMainLooper()))
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.workout_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = getString(R.string.workout_running)
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle(text)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(open)
        OngoingActivity.Builder(applicationContext, NOTIFICATION, builder)
            .setStaticIcon(R.drawable.ic_workout)
            .setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate(text).build())
            .build()
            .apply(applicationContext)
        return builder.build()
    }

    companion object {
        private const val TAG = "WorkoutService"
        private const val CHANNEL = "workout"
        private const val NOTIFICATION = 1
        private const val SAVE_EVERY_MS = 60_000L

        /** Nur bei sichtbarer App aufrufen, sonst verbietet Android den Start. */
        fun start(context: Context) = context.startForegroundService(Intent(context, WorkoutService::class.java))
    }
}
