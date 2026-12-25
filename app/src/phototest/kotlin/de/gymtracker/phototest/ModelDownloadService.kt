package de.gymtracker.phototest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/** Zustand des Modell-Downloads, wird von der Oberfläche beobachtet. */
data class DownloadState(val running: Boolean = false, val doneMb: Long = 0, val totalMb: Long = 0, val message: String = "", val finished: Boolean = false)

/**
 * Lädt das Modell im Vordergrunddienst: läuft weiter, wenn das Display sich sperrt oder die App im Hintergrund ist,
 * setzt nach Abbrüchen mit Range an der Teildatei fort und versucht es bei Netzfehlern erneut.
 */
class ModelDownloadService : Service() {
    companion object {
        private val _state = MutableStateFlow(DownloadState())
        val state: StateFlow<DownloadState> = _state
        const val EXTRA_URL = "url"
        const val EXTRA_TARGET = "target"
        private const val CHANNEL = "model_download"

        fun start(context: Context, url: String, target: File) {
            context.startForegroundService(Intent(context, ModelDownloadService::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_TARGET, target.absolutePath))
        }
        fun stop(context: Context) = context.stopService(Intent(context, ModelDownloadService::class.java))
    }

    private val scope = CoroutineScope(Dispatchers.IO)
    private var job: Job? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL); val target = intent?.getStringExtra(EXTRA_TARGET)?.let(::File)
        if (url == null || target == null) { stopSelf(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Modell-Download", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notification("Modell wird geladen …", 0, 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (job?.isActive == true) return START_NOT_STICKY
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stickpump:model").apply { acquire(3 * 60 * 60 * 1000L) }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "stickpump:model").apply { acquire() }
        job = scope.launch { download(url, target, nm) }
        return START_NOT_STICKY
    }

    private suspend fun download(url: String, target: File, nm: NotificationManager) {
        val part = File(target.path + ".part")
        _state.value = DownloadState(running = true, message = "Verbinde …")
        var failures = 0
        while (scope.isActive) {
            try {
                val have = if (part.exists()) part.length() else 0L
                val c = URL(url).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = true; c.connectTimeout = 20_000; c.readTimeout = 30_000
                if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                val code = c.responseCode
                if (code == 416) { part.renameTo(target); break }  // Teildatei ist schon vollständig
                if (code != 200 && code != 206) throw java.io.IOException("HTTP $code")
                val resumed = code == 206
                val total = (if (resumed) have else 0L) + c.contentLengthLong
                var done = if (resumed) have else 0L
                c.inputStream.use { i -> RandomAccessFile(part, "rw").use { f ->
                    if (resumed) f.seek(have) else f.setLength(0)
                    val buf = ByteArray(1 shl 16); var n: Int; var last = 0L
                    while (i.read(buf).also { n = it } > 0) {
                        f.write(buf, 0, n); done += n
                        if (done - last > 10_000_000) { last = done; failures = 0; publish(nm, done, total) }
                    }
                } }
                if (total > 0 && part.length() < total) throw java.io.IOException("unvollständig")
                part.renameTo(target); break
            } catch (e: Exception) {
                failures++
                if (failures > 30) { _state.value = DownloadState(message = "Download fehlgeschlagen: ${e.message}"); release(); stopSelf(); return }
                _state.value = _state.value.copy(message = "Verbindung weg, neuer Versuch … (${e.message})")
                delay(minOf(30_000L, 2_000L * failures))
            }
        }
        _state.value = DownloadState(finished = true, doneMb = target.length() / 1_000_000, totalMb = target.length() / 1_000_000)
        release(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    private fun publish(nm: NotificationManager, done: Long, total: Long) {
        val pct = if (total > 0) (done * 100 / total).toInt() else 0
        _state.value = DownloadState(true, done / 1_000_000, total / 1_000_000, "Lade Modell … ${done / 1_000_000} von ${total / 1_000_000} MB ($pct %)")
        nm.notify(1, notification("Modell wird geladen … $pct %", pct, 100))
    }

    private fun notification(text: String, progress: Int, max: Int): Notification =
        NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Foto-Test").setContentText(text)
            .setProgress(max, progress, max == 0).setOngoing(true).setOnlyAlertOnce(true).build()

    private fun release() { runCatching { wake?.release() }; runCatching { wifi?.release() } }

    override fun onDestroy() { job?.cancel(); release(); super.onDestroy() }
}
