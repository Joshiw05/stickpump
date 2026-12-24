package de.gymtracker.data.nutrition

import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.entity.CustomFoodEntity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FoodShareClientTest {
    private class MemStore : KeyValueStore, KeyValueStore.Editor {
        val map = mutableMapOf<String, Any>()
        override val keys get() = map.keys
        override fun contains(key: String) = key in map
        override fun getString(key: String, default: String?) = map[key] as? String ?: default
        override fun getInt(key: String, default: Int) = map[key] as? Int ?: default
        override fun getLong(key: String, default: Long) = map[key] as? Long ?: default
        override fun getFloat(key: String, default: Float) = map[key] as? Float ?: default
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun edit(block: KeyValueStore.Editor.() -> Unit) = block()
        override fun putString(key: String, value: String) { map[key] = value }
        override fun putInt(key: String, value: Int) { map[key] = value }
        override fun putLong(key: String, value: Long) { map[key] = value }
        override fun putFloat(key: String, value: Float) { map[key] = value }
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private class FakePoster(val reply: () -> HttpReply) : JsonPoster {
        var calls = 0
        var lastBody = ""
        override suspend fun post(url: String, body: String): HttpReply { calls++; lastBody = body; return reply() }
    }

    private val food = CustomFoodEntity(1, "Skyr Natur", Nutrients(63.0, 11.0, 4.0, 0.2), 150.0, "4006381333931", brand = "Ehrmann")
    private fun reply(status: String, code: Int = 200) = HttpReply(code, """{"status":"$status","message":"m"}""")

    @Test fun sendsOnlyTheShownFieldsAndStableInstallationId() = runBlocking<Unit> {
        val poster = FakePoster { reply("created") }
        val client = FoodShareClient(poster, MemStore())
        assertIs<ShareResult.Created>(client.send(food, "4.8.0"))
        val o = JSONObject(poster.lastBody)
        assertEquals(setOf("v", "appVersion", "appUuid", "lang", "confirmedFromPackage", "food"), o.keys().asSequence().toSet())
        assertEquals(setOf("barcode", "name", "brands", "kcal", "proteinG", "carbsG", "fatG", "portionG"), o.getJSONObject("food").keys().asSequence().toSet())
        assertEquals("4006381333931", o.getJSONObject("food").getString("barcode"))
        assertEquals(32, o.getString("appUuid").length)
        client.send(food, "4.8.0")
        assertEquals(o.getString("appUuid"), JSONObject(poster.lastBody).getString("appUuid"))
    }

    @Test fun photoIsSentAsBase64OnlyWhenGiven() = runBlocking<Unit> {
        val poster = FakePoster { HttpReply(200, """{"status":"created","photo":"failed","message":"m"}""") }
        val client = FoodShareClient(poster, MemStore())
        val r = client.send(food, "4.8.0", byteArrayOf(1, 2, 3))
        assertEquals(ShareResult.Created(photoFailed = true), r)
        val o = JSONObject(poster.lastBody)
        assertEquals("AQID", o.getString("photoJpegBase64"))
        assertEquals(true, o.getBoolean("photoConfirmed"))
        client.send(food, "4.8.0")
        assertEquals(false, JSONObject(poster.lastBody).has("photoJpegBase64"))
        assertIs<ShareResult.Rejected>(client.send(food, "4.8.0", ByteArray(1_000_001)))
    }

    @Test fun invalidFoodIsRejectedWithoutNetwork() = runBlocking<Unit> {
        val poster = FakePoster { reply("created") }
        val r = FoodShareClient(poster, MemStore()).send(food.copy(barcode = null), "4.8.0")
        assertIs<ShareResult.Rejected>(r)
        assertEquals(0, poster.calls)
    }

    @Test fun missingBrandIsRejectedWithoutNetwork() = runBlocking<Unit> {
        val poster = FakePoster { reply("created") }
        assertIs<ShareResult.Rejected>(FoodShareClient(poster, MemStore()).send(food.copy(brand = null), "5.0.1"))
        assertEquals(0, poster.calls)
    }

    @Test fun repliesMapToResults() {
        assertIs<ShareResult.Exists>(FoodShareClient.parseReply(reply("exists")))
        assertIs<ShareResult.Rejected>(FoodShareClient.parseReply(reply("rejected", 400)))
        assertIs<ShareResult.Retry>(FoodShareClient.parseReply(reply("limited", 429)))
        assertIs<ShareResult.Retry>(FoodShareClient.parseReply(reply("disabled", 503)))
        assertIs<ShareResult.Retry>(FoodShareClient.parseReply(HttpReply(502, "<html>")))
    }

    @Test fun noConnectionMeansRetry() = runBlocking<Unit> {
        val r = FoodShareClient(FakePoster { throw NetworkException() }, MemStore()).send(food, "4.8.0")
        assertTrue(r is ShareResult.Retry)
    }
}
