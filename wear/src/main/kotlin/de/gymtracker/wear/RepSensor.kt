package de.gymtracker.wear

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import de.gymtracker.core.watch.RepCounter

/** Liest das Gyroskop und zählt Wiederholungen. Braucht den Vordergrunddienst, sonst liefert Android bei dunklem Bildschirm nichts. */
class RepSensor(context: Context) {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val gyroscope = sensors?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    // Ohne Wecksperre schläft der Prozessor beim Satz mit dunklem Bildschirm ein und es fehlen Messwerte.
    private val awake = context.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stickpump:reps")?.apply { setReferenceCounted(false) }
    private val handler = Handler(Looper.getMainLooper())
    private var listener: SensorEventListener? = null

    /** Zählt von vorn und meldet jede Änderung, höchstens [MAX_MS] lang, damit ein vergessener Satz den Akku nicht leert. */
    fun start(onCount: (Int) -> Unit) {
        stop()
        val sensor = gyroscope ?: return
        val counter = RepCounter()
        val l = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val before = counter.count
                val (x, y, z) = event.values
                counter.add(event.timestamp / 1_000_000, x.toDouble(), y.toDouble(), z.toDouble())
                if (counter.count != before) onCount(counter.count)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (sensors?.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME, handler) != true) return
        listener = l
        awake?.acquire(MAX_MS)
        handler.postDelayed(::stop, this, MAX_MS)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(this)
        listener?.let { sensors?.unregisterListener(it) }
        listener = null
        if (awake?.isHeld == true) awake.release()
    }

    companion object {
        private const val MAX_MS = 10 * 60_000L

        fun available(context: Context) = context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_GYROSCOPE)
    }
}
