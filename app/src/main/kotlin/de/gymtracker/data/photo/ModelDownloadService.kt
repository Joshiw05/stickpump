package de.gymtracker.data.photo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import de.gymtracker.MainActivity
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.settings.withAppLanguage
import de.gymtracker.ui.nutrition.PhotoModel
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lädt das Modell der Foto-Erkennung im Vordergrunddienst: läuft weiter, wenn das Display sperrt oder die App im Hintergrund ist,
 * setzt nach Abbrüchen an der Teildatei fort und versucht es bei Netzfehlern erneut. Fertig ist es erst nach geprüfter Größe und SHA-256.
 */
class ModelDownloadService : Service() {
    companion object {
        private const val CHANNEL = "model_download"
        private const val NOTIFICATION = 20
        private const val MAX_FAILURES = 30
        private const val LOCK_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) { context.startForegroundService(Intent(context, ModelDownloadService::class.java)) }
        fun stop(context: Context) { context.stopService(Intent(context, ModelDownloadService::class.java)) }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val files by lazy { ModelFiles.of(this) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var running = false

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(newBase.withAppLanguage())
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, tr("Modell für die Foto-Erkennung", "Photo recognition model"), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification(null), type)
        if (running) return START_NOT_STICKY
        running = true
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stickpump:model").apply { acquire(LOCK_MS) }
        @Suppress("DEPRECATION") // Der Nachfolger wirkt nur bei eingeschaltetem Display.
        wifi = applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "stickpump:model")?.apply { acquire() }
        files.model.value = PhotoModel.Loading(files.partialMb, ModelFiles.SIZE_MB)
        scope.launch {
            val problem = try {
                download()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: e::class.simpleName
            }
            files.refresh(problem)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Wirft mit anzeigbarer Meldung, wenn es endgültig nicht klappt. */
    private suspend fun download() {
        val missing = ModelFiles.SIZE - files.partial.length() + ModelFiles.SPARE_BYTES - files.partial.parentFile!!.usableSpace
        if (missing > 0) throw IOException(tr("Es fehlen ${missing / 1_000_000 + 1} MB freier Speicher.", "${missing / 1_000_000 + 1} MB of free storage are missing."))
        var failures = 0
        while (files.partial.length() < ModelFiles.SIZE) {
            try {
                fetch { failures = 0 }
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                if (++failures > MAX_FAILURES) throw IOException(tr("Die Verbindung ist zu oft abgebrochen. Du kannst den Download fortsetzen.", "The connection broke too often. You can resume the download."))
                files.model.value = PhotoModel.Loading(files.partialMb, ModelFiles.SIZE_MB, tr("Verbindung unterbrochen, neuer Versuch folgt.", "Connection lost, retrying."))
                delay(minOf(30_000L, 2_000L * failures))
            }
        }
        files.model.value = PhotoModel.Loading(ModelFiles.SIZE_MB, ModelFiles.SIZE_MB, tr("Datei wird geprüft.", "Checking file."))
        if (files.partial.length() != ModelFiles.SIZE || sha256(files.partial) != ModelFiles.SHA256) {
            files.partial.delete()
            throw IOException(tr("Die geladene Datei ist beschädigt. Bitte lade sie neu.", "The downloaded file is damaged. Please download it again."))
        }
        if (!files.partial.renameTo(files.file)) throw IOException(tr("Die Datei ließ sich nicht speichern.", "The file could not be saved."))
    }

    private suspend fun fetch(onProgress: () -> Unit) {
        val have = files.partial.length()
        val c = URL(ModelFiles.URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            val code = c.responseCode
            if (code != 200 && code != 206) throw IOException("HTTP $code")
            // 200 trotz Range heißt: Der Server liefert alles noch einmal.
            var done = if (code == 206) have else 0L
            c.inputStream.use { input ->
                RandomAccessFile(files.partial, "rw").use { out ->
                    out.setLength(done)
                    out.seek(done)
                    val buffer = ByteArray(1 shl 16)
                    var shown = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (done > ModelFiles.SIZE) break // falsche Datei, die Prüfung verwirft sie
                        if (done - shown > 10_000_000) {
                            shown = done
                            onProgress()
                            files.model.value = PhotoModel.Loading(done / 1_000_000, ModelFiles.SIZE_MB)
                            notifications.notify(NOTIFICATION, notification((done * 100 / ModelFiles.SIZE).toInt()))
                        }
                    }
                }
            }
            if (done < ModelFiles.SIZE) throw IOException("incomplete")
        } finally {
            c.disconnect()
        }
    }

    private suspend fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun notification(percent: Int?): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(tr("Modell für die Foto-Erkennung wird geladen", "Downloading photo recognition model"))
        .setContentText(percent?.let { "$it %" })
        .setProgress(100, percent ?: 0, percent == null)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
        .setOngoing(true).setOnlyAlertOnce(true).build()

    /** Android 15 beendet solche Dienste nach 6 Stunden am Tag. Die Teildatei bleibt zum Fortsetzen. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        scope.cancel()
        runCatching { if (wake?.isHeld == true) wake?.release() }
        runCatching { if (wifi?.isHeld == true) wifi?.release() }
        // Angehalten oder von Android beendet: Der Zustand folgt wieder den Dateien.
        if (files.model.value is PhotoModel.Loading) files.refresh()
        super.onDestroy()
    }
}
