package de.gymtracker.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.core.release.UpdateCheck
import de.gymtracker.core.release.UpdateStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Prüft die GitHub-Releases auf eine neuere Version, lädt die APK und startet den System-Installer.
 * Es wird nur auf ausdrücklichen Tastendruck im Versionsbildschirm Kontakt zu GitHub aufgenommen.
 * Die Installation selbst übernimmt Android; es akzeptiert nur Updates mit derselben Signatur.
 */
class UpdateManager(private val context: Context) {

    suspend fun check(current: String): UpdateStatus = withContext(Dispatchers.IO) {
        val body = get("https://api.github.com/repos/Joshiw05/stickpump/releases?per_page=30")
        UpdateCheck.evaluate(current, parse(body))
    }

    /** [onProgress] bekommt Werte von 0 bis 1 (oder -1, wenn die Größe unbekannt ist). */
    suspend fun download(release: RemoteRelease, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val url = requireNotNull(release.apkUrl)
        require(UpdateCheck.isTrustedApkUrl(url)) { "Unerwartete Download-Adresse" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "Stickpump-${release.version}.apk")
        val conn = open(url)
        try {
            check(conn)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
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
            throw UpdateException("Download unterbrochen. Bitte Internetverbindung prüfen.", e)
        } finally {
            conn.disconnect()
        }
        if (target.length() < 1_000_000) { // eine echte APK ist deutlich größer; schützt vor Fehlerseiten
            target.delete()
            throw UpdateException("Die heruntergeladene Datei ist unvollständig.")
        }
        target
    }

    /** Darf die App APKs installieren? Ab Android 8 ist das eine Freigabe pro App. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Öffnet die Systemeinstellung, in der man dieser App das Installieren erlaubt. */
    fun openInstallPermissionSettings() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun parse(body: String): List<RemoteRelease> {
        val arr = JSONArray(body)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val assets = o.optJSONArray("assets") ?: JSONArray()
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk") }
                // Bevorzugt die versionierte Datei, nicht den wandernden "Stickpump.apk"-Alias.
                .sortedBy { if (it.optString("name") == "Stickpump.apk") 1 else 0 }
                .firstOrNull()
            RemoteRelease(
                tag = o.optString("tag_name"),
                draft = o.optBoolean("draft"),
                prerelease = o.optBoolean("prerelease"),
                apkUrl = apk?.optString("browser_download_url")?.takeIf { it.isNotBlank() },
                apkSize = apk?.optLong("size") ?: 0L,
                notes = o.optString("body"),
            )
        }
    }

    private fun get(url: String): String {
        val conn = open(url)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            check(conn)
            return conn.inputStream.use { it.readBytes().decodeToString() }
        } catch (e: IOException) {
            throw UpdateException("GitHub ist nicht erreichbar. Bitte Internetverbindung prüfen.", e)
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw UpdateException("GitHub ist nicht erreichbar.", e)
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
            throw UpdateException("GitHub ist nicht erreichbar. Bitte Internetverbindung prüfen.", e)
        }
        if (code in 200..299) return
        throw UpdateException(
            when (code) {
                403, 429 -> "GitHub begrenzt gerade die Anfragen. Bitte später erneut versuchen."
                404 -> "Release nicht gefunden."
                else -> "GitHub hat mit Fehler $code geantwortet."
            },
        )
    }
}
