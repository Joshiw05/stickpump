package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Liefert ein gültiges OAuth-Token für den Drive-Bereich "appdata" oder wirft eine [BackupException] mit verständlichem Text. */
fun interface DriveTokenProvider {
    suspend fun token(): String
}

/**
 * Sicherungsordner im versteckten App-Datenbereich von Google Drive (Scope drive.appdata, REST v3, ohne Google-Bibliothek).
 * Die Dateien sind nur für diese App sichtbar und zählen zum Drive-Speicher des Nutzers. Kein Server der App.
 */
class DriveBackupFolder(
    private val tokens: DriveTokenProvider,
    private val apiBase: String = "https://www.googleapis.com",
    private val cacheDir: java.io.File,
) : StreamFolder {

    override suspend fun list(): List<FolderEntry> = withContext(Dispatchers.IO) {
        val out = mutableListOf<FolderEntry>()
        var page: String? = null
        do {
            val q = buildString {
                append("$apiBase/drive/v3/files?spaces=appDataFolder&pageSize=100")
                append("&fields=").append(enc("nextPageToken,files(id,name,size,modifiedTime)"))
                if (page != null) append("&pageToken=").append(enc(page!!))
            }
            val json = JSONObject(request("GET", q).use { it.readBytes().decodeToString() })
            val files = json.optJSONArray("files") ?: JSONArray()
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                out += FolderEntry(
                    name = f.optString("name"),
                    id = f.getString("id"),
                    size = f.optString("size", "0").toLongOrNull() ?: 0L,
                    modifiedMs = f.optString("modifiedTime").takeIf { it.isNotBlank() }?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() } ?: 0L,
                )
            }
            page = json.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (page != null)
        out
    }

    override suspend fun create(name: String): FolderEntry = withContext(Dispatchers.IO) {
        val meta = JSONObject().put("name", name).put("mimeType", "application/zip").put("parents", JSONArray().put("appDataFolder"))
        val json = JSONObject(
            request("POST", "$apiBase/drive/v3/files?fields=id,name", body = meta.toString().toByteArray(), contentType = "application/json; charset=UTF-8")
                .use { it.readBytes().decodeToString() },
        )
        FolderEntry(json.optString("name", name), json.getString("id"), 0L, 0L)
    }

    /** Schreibt zuerst in eine Cache-Datei; beim Schließen wird sie hochgeladen. Fehler dabei kommen als Exception aus close(). */
    override suspend fun openForWrite(entry: FolderEntry): OutputStream = withContext(Dispatchers.IO) {
        val tmp = java.io.File.createTempFile("drive-upload", ".zip", cacheDir)
        object : FileOutputStream(tmp) {
            private var closed = false
            override fun close() {
                if (closed) return
                closed = true
                super.close()
                try {
                    runBlocking(Dispatchers.IO) {
                        upload("$apiBase/upload/drive/v3/files/${enc(entry.id)}?uploadType=media", tmp)
                    }
                } finally {
                    tmp.delete()
                }
            }
        }
    }

    override suspend fun openForRead(entry: FolderEntry): InputStream = withContext(Dispatchers.IO) {
        request("GET", "$apiBase/drive/v3/files/${enc(entry.id)}?alt=media")
    }

    override suspend fun delete(entry: FolderEntry) {
        withContext(Dispatchers.IO) { request("DELETE", "$apiBase/drive/v3/files/${enc(entry.id)}").close() }
    }

    private suspend fun upload(url: String, file: java.io.File) {
        val conn = open("PATCH", url, tokens.token())
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/zip")
        conn.setFixedLengthStreamingMode(file.length())
        try {
            FileInputStream(file).use { src -> conn.outputStream.use { src.copyTo(it) } }
            check(conn)
            conn.inputStream.close()
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun request(method: String, url: String, body: ByteArray? = null, contentType: String? = null): InputStream {
        val conn = open(method, url, tokens.token())
        try {
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType ?: "application/octet-stream")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            check(conn)
            // Antwort vollständig puffern, damit die Verbindung sofort frei ist (Sicherungen sind klein, wenige MB).
            val buf = ByteArrayOutputStream()
            runCatching { conn.inputStream.use { it.copyTo(buf) } }
            return buf.toByteArray().inputStream()
        } finally {
            conn.disconnect()
        }
    }

    private fun open(method: String, url: String, token: String): HttpURLConnection {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw BackupException(tr("Google Drive ist nicht erreichbar.", "Google Drive is not reachable."), e)
        }
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        // HttpURLConnection kennt PATCH nicht; der Override über X-HTTP-Method-Override wird von Google akzeptiert.
        if (method == "PATCH") {
            conn.requestMethod = "POST"
            conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        } else {
            conn.requestMethod = method
        }
        conn.setRequestProperty("Authorization", "Bearer $token")
        return conn
    }

    private fun check(conn: HttpURLConnection) {
        val code = try {
            conn.responseCode
        } catch (e: IOException) {
            throw BackupException(tr("Google Drive ist nicht erreichbar. Bitte Internetverbindung prüfen.", "Google Drive is not reachable. Please check your internet connection."), e)
        }
        if (code in 200..299) return
        val detail = runCatching { conn.errorStream?.use { it.readBytes().decodeToString() } }.getOrNull()
            ?.let { runCatching { JSONObject(it).getJSONObject("error").optString("message") }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
        throw BackupException(
            when (code) {
                401 -> tr("Google Drive hat die Anmeldung abgelehnt. Bitte in den Einstellungen erneut mit Google verbinden.", "Google Drive rejected the sign-in. Please reconnect with Google in Settings.")
                403 -> tr("Google Drive verweigert den Zugriff${detail?.let { ": $it" }.orEmpty()}. Ist die Drive API im Google-Projekt aktiviert und der Speicher nicht voll?", "Google Drive denies access${detail?.let { ": $it" }.orEmpty()}. Is the Drive API enabled in the Google project and the storage not full?")
                404 -> tr("Die Sicherungsdatei existiert in Google Drive nicht (mehr).", "The backup file no longer exists in Google Drive.")
                else -> tr("Google Drive meldet Fehler $code${detail?.let { ": $it" }.orEmpty()}.", "Google Drive reports error $code${detail?.let { ": $it" }.orEmpty()}.")
            },
        )
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
