package de.gymtracker.data.nutrition

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** POST mit JSON-Körper über HttpURLConnection. Nur https. */
object AndroidJsonPoster : JsonPoster {
    override suspend fun post(url: String, body: String): HttpReply = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "https only" }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Stickpump-App")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            HttpReply(code, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
        } catch (e: IOException) {
            throw NetworkException(e)
        } finally {
            conn.disconnect()
        }
    }
}
