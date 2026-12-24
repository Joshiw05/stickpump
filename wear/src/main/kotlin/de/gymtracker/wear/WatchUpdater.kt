package de.gymtracker.wear

import de.gymtracker.core.i18n.tr
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import de.gymtracker.core.release.Changelog
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Was die Uhr beim Update anzeigt. */
data class UpdateStatus(val busy: Boolean = false, val message: String? = null)

/**
 * Holt die Uhr-App in genau der Version, die auf dem Handy läuft, aus den GitHub-Releases und installiert sie.
 * Kontakt zu GitHub gibt es nur auf Tastendruck. Android nimmt nur Updates mit derselben Signatur an.
 */
class WatchUpdater(private val context: Context) {
    val status = MutableStateFlow(UpdateStatus())
    val installed: String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty().substringBefore('-')

    /** @param activity sichtbarer Bildschirm, nur er darf die Nachfrage des Systems öffnen. */
    suspend fun install(activity: Context, version: String) {
        if (status.value.busy) return
        if (!context.packageManager.canRequestPackageInstalls()) {
            status.value = UpdateStatus(message = askPermission(activity))
            return
        }
        status.value = UpdateStatus(busy = true)
        val message = try {
            val apk = withContext(Dispatchers.IO) { download(version) }
            withContext(Dispatchers.IO) { commit(apk) }
            return // Weiter geht es in [resultReceiver].
        } catch (e: FileNotFoundException) {
            tr("Für Version $version gibt es keine Uhr-App.", "There is no watch app for version $version.")
        } catch (e: IOException) {
            Log.w(TAG, tr("Update fehlgeschlagen", "Update failed"), e)
            tr("Download fehlgeschlagen. Ist das Handy oder WLAN verbunden?", "Download failed. Is the phone or Wi-Fi connected?")
        } catch (e: RuntimeException) {
            Log.w(TAG, tr("Update fehlgeschlagen", "Update failed"), e)
            tr("Installation nicht möglich.", "Installation not possible.")
        }
        status.value = UpdateStatus(message = message)
    }

    private fun askPermission(activity: Context): String = try {
        activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
        tr("Erlaube Stickpump das Installieren und tippe dann noch einmal.", "Allow Stickpump to install, then tap again.")
    } catch (e: ActivityNotFoundException) {
        tr("Diese Uhr zeigt die Erlaubnis nicht an. Der Befehl dafür steht in der Anleitung auf GitHub.", "This watch does not show the permission. The command for it is in the guide on GitHub.")
    }

    private fun download(version: String): File {
        val file = File(context.cacheDir, "update.apk")
        val connection = URL(updateUrl(version)).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        try {
            connection.inputStream.use { extractApk(it, file) }
        } finally {
            connection.disconnect()
        }
        return file
    }

    private fun commit(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("wear", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            apk.delete()
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0 // Das System trägt das Ergebnis ein.
            val result = PendingIntent.getBroadcast(context, 0, Intent(ACTION_RESULT).setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable)
            session.commit(result.intentSender)
        }
    }

    /** Meldet das Ergebnis, solange [activity] sichtbar ist. Bei Erfolg beendet Android die App, dann kommt nichts mehr an. */
    fun register(activity: Context): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                when (val code = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        status.value = UpdateStatus(message = tr("Bitte auf der Uhr bestätigen.", "Please confirm on the watch."))
                        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let(activity::startActivity)
                    }
                    PackageInstaller.STATUS_SUCCESS -> status.value = UpdateStatus()
                    PackageInstaller.STATUS_FAILURE_ABORTED -> status.value = UpdateStatus(message = tr("Installation abgebrochen.", "Installation cancelled."))
                    else -> {
                        Log.w(TAG, "Installation: $code ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                        status.value = UpdateStatus(message = tr("Installation fehlgeschlagen ($code).", "Installation failed ($code)."))
                    }
                }
            }
        }
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(ACTION_RESULT), ContextCompat.RECEIVER_NOT_EXPORTED)
        return receiver
    }

    companion object {
        private const val TAG = "WatchUpdater"
        private const val ACTION_RESULT = "de.gymtracker.wear.UPDATE_RESULT"
        private const val MAX_BYTES = 50_000_000L

        /** Version für das Update-Angebot, null, wenn die Uhr auf dem Stand des Handys oder neuer ist. */
        fun offer(phone: String, installed: String): String? =
            phone.takeIf { VERSION.matches(it) && Changelog.compare(it, installed) > 0 }

        /** Die Version kommt vom Handy. Nur Ziffern und Punkte, damit daraus nie eine andere Adresse wird. */
        fun updateUrl(version: String): String {
            require(VERSION.matches(version))
            return "https://github.com/Joshiw05/stickpump/releases/download/v$version/Stickpump-Uhr-$version.zip"
        }

        private val VERSION = Regex("""\d+\.\d+\.\d+""")

        /** Schreibt die APK aus der ZIP nach [target]. */
        fun extractApk(zip: InputStream, target: File) = ZipInputStream(zip).use { input ->
            val entry = generateSequence { input.nextEntry }.firstOrNull { it.name.endsWith(".apk") } ?: throw IOException(tr("Keine APK in der ZIP", "No APK in the ZIP"))
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) throw IOException(tr("${entry.name} ist zu groß", "${entry.name} is too large"))
                    out.write(buffer, 0, n)
                }
            }
        }
    }
}
