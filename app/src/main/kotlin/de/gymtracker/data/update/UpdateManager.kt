package de.gymtracker.data.update

import de.gymtracker.core.i18n.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.core.release.UpdateCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lädt die APK eines Releases und startet den System-Installer.
 * Die Installation selbst übernimmt Android; es akzeptiert nur Updates mit derselben Signatur.
 */
class UpdateManager(private val context: Context) : Updater() {
    override val suffix = ".apk"
    override val installLabel = tr("Herunterladen und installieren", "Download and install")
    override val installHint = tr("Die APK kommt aus den GitHub-Releases dieser App. Android prüft die Signatur und installiert nur Updates mit ", "The APK comes from this app's GitHub releases. Android checks the signature and only installs updates with ") +
        tr("demselben Schlüssel. Deine Daten bleiben erhalten.", "the same key. Your data is kept.")

    override suspend fun install(release: RemoteRelease, onProgress: (Float) -> Unit) {
        if (!canInstall()) {
            openInstallPermissionSettings()
            throw UpdateException(tr("Bitte erlaube Stickpump in den folgenden Einstellungen das Installieren von Apps und tippe danach erneut auf Installieren.", "Please allow Stickpump to install apps in the following settings, then tap Install again."))
        }
        install(download(release, onProgress))
    }

    private suspend fun download(release: RemoteRelease, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(release.fileUrl)
        require(UpdateCheck.isTrustedUrl(url, suffix)) { tr("Unerwartete Download-Adresse", "Unexpected download address") }
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "Stickpump-${release.version}.apk")
        val conn = open(url)
        try {
            check(conn)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.fileSize
            var done = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else -1f)
                    }
                }
            }
        } catch (e: IOException) {
            target.delete()
            throw UpdateException(tr("Download unterbrochen. Bitte Internetverbindung prüfen.", "Download interrupted. Please check your internet connection."), e)
        } finally {
            conn.disconnect()
        }
        if (target.length() < 1_000_000) { // eine echte APK ist deutlich größer; schützt vor Fehlerseiten
            target.delete()
            throw UpdateException(tr("Die heruntergeladene Datei ist unvollständig.", "The downloaded file is incomplete."))
        }
        target
    }

    /** Darf die App APKs installieren? Ab Android 8 ist das eine Freigabe pro App. */
    private fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Öffnet die Systemeinstellung, in der man dieser App das Installieren erlaubt. */
    private fun openInstallPermissionSettings() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            check(conn)
            conn.inputStream.use { it.readBytes().decodeToString() }
        } catch (e: IOException) {
            throw UpdateException(tr("GitHub ist nicht erreichbar. Bitte Internetverbindung prüfen.", "GitHub is not reachable. Please check your internet connection."), e)
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw UpdateException(tr("GitHub ist nicht erreichbar.", "GitHub is not reachable."), e)
        }
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Stickpump-App")
        return conn
    }

    private fun check(conn: HttpURLConnection) {
        val code = try {
            conn.responseCode
        } catch (e: IOException) {
            throw UpdateException(tr("GitHub ist nicht erreichbar. Bitte Internetverbindung prüfen.", "GitHub is not reachable. Please check your internet connection."), e)
        }
        if (code in 200..299) return
        throw httpError(code)
    }
}
