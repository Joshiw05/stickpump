package de.gymtracker.data.backup

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import kotlin.concurrent.thread
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Minimaler Drive-Ersatz (appDataFolder) auf einem lokalen Port. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DriveBackupFolderTest {
    private lateinit var server: ServerSocket
    private val names = linkedMapOf<String, String>()
    private val data = linkedMapOf<String, ByteArray>()
    private val auth = mutableListOf<String?>()
    private val overrides = mutableListOf<String?>()
    private var failWith: Int? = null
    private lateinit var folder: DriveBackupFolder

    private class Req(val method: String, val uri: URI, val headers: Map<String, String>, val body: ByteArray)

    private fun readLine(i: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = i.read()
            if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8")
            if (c == '\n'.code) return b.toString("UTF-8").trimEnd('\r')
            b.write(c)
        }
    }

    private fun serve() {
        while (!server.isClosed) {
            val sock = try { server.accept() } catch (e: Exception) { return }
            sock.use {
                val inp = it.getInputStream()
                val first = readLine(inp)?.split(' ') ?: return@use
                val headers = mutableMapOf<String, String>()
                while (true) {
                    val l = readLine(inp)
                    if (l.isNullOrEmpty()) break
                    headers[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim()
                }
                val len = headers["content-length"]?.toInt() ?: 0
                val body = ByteArray(len).also { buf -> var n = 0; while (n < len) { val r = inp.read(buf, n, len - n); if (r < 0) break; n += r } }
                val (code, resp) = handle(Req(first[0], URI(first[1]), headers, body))
                val out = it.getOutputStream()
                out.write("HTTP/1.1 $code X\r\nContent-Length: ${resp.size}\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(resp)
                out.flush()
            }
        }
    }

    private fun handle(r: Req): Pair<Int, ByteArray> {
        auth += r.headers["authorization"]
        overrides += r.headers["x-http-method-override"]
        failWith?.let { return it to """{"error":{"message":"nope"}}""".toByteArray() }
        val path = r.uri.path
        val query = r.uri.query.orEmpty()
        val id = path.substringAfterLast('/')
        return when {
            path == "/drive/v3/files" && r.method == "GET" -> {
                assertTrue("spaces=appDataFolder" in query)
                val arr = JSONArray()
                names.forEach { (i, n) -> arr.put(JSONObject().put("id", i).put("name", n).put("size", data[i]!!.size.toString()).put("modifiedTime", "2026-12-20T10:00:00.000Z")) }
                200 to JSONObject().put("files", arr).toString().toByteArray()
            }
            path == "/drive/v3/files" && r.method == "POST" -> {
                val meta = JSONObject(r.body.decodeToString())
                assertEquals("appDataFolder", meta.getJSONArray("parents").getString(0))
                val newId = "id${names.size + 1}"
                names[newId] = meta.getString("name"); data[newId] = ByteArray(0)
                200 to JSONObject().put("id", newId).put("name", meta.getString("name")).toString().toByteArray()
            }
            path.startsWith("/upload/drive/v3/files/") && r.method == "POST" -> { data[id] = r.body; 200 to "{}".toByteArray() }
            path.startsWith("/drive/v3/files/") && r.method == "GET" -> 200 to (data[id] ?: ByteArray(0))
            path.startsWith("/drive/v3/files/") && r.method == "DELETE" -> { names.remove(id); data.remove(id); 200 to ByteArray(0) }
            else -> 400 to ByteArray(0)
        }
    }

    @Before
    fun start() {
        server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { serve() }
        folder = DriveBackupFolder({ "tok" }, "http://127.0.0.1:${server.localPort}", cacheDir = java.io.File(System.getProperty("java.io.tmpdir")!!))
    }

    @After
    fun stop() = server.close()

    @Test
    fun writeListReadDeleteRoundTrip() = runBlocking {
        val entry = folder.create("gymtracker-auto-20261220-100000.zip")
        folder.openForWrite(entry).use { it.write(byteArrayOf(1, 2, 3, 4)) }
        val listed = folder.list()
        assertEquals(listOf("gymtracker-auto-20261220-100000.zip"), listed.map { it.name })
        assertEquals(4L, listed.single().size)
        assertTrue(listed.single().modifiedMs > 0)
        assertContentEquals(byteArrayOf(1, 2, 3, 4), folder.openForRead(listed.single()).use { it.readBytes() })
        folder.delete(listed.single())
        assertTrue(folder.list().isEmpty())
        assertTrue(auth.all { it == "Bearer tok" })
        assertTrue("PATCH" in overrides)
    }

    @Test
    fun rejectedLoginGivesReadableError() {
        failWith = 401
        val e = assertFailsWith<BackupException> { runBlocking { folder.list() } }
        assertTrue("erneut" in e.message.orEmpty())
    }

    @Test
    fun forbiddenIncludesServerDetail() {
        failWith = 403
        val e = assertFailsWith<BackupException> { runBlocking { folder.list() } }
        assertTrue("nope" in e.message.orEmpty())
    }
}
