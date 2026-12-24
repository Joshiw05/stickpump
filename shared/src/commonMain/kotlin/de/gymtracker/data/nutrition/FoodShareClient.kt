package de.gymtracker.data.nutrition

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.FoodShare
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.toPrettyString
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Antwort eines HTTP-Aufrufs. */
class HttpReply(val code: Int, val body: String)

/** Keine Verbindung oder Zeitüberschreitung. Der Aufruf kann später wiederholt werden. */
class NetworkException(cause: Throwable? = null) : Exception("network", cause)

/** Sendet JSON per POST. Je Plattform umgesetzt (Android: HttpURLConnection, iOS: NSURLSession). */
interface JsonPoster {
    /** Wirft [NetworkException], wenn keine Antwort kam. HTTP-Fehlercodes kommen als [HttpReply]. */
    suspend fun post(url: String, body: String): HttpReply
}

sealed interface ShareResult {
    /** Neu bei Open Food Facts angelegt. */
    data class Created(val photoFailed: Boolean = false) : ShareResult

    /** Der Barcode gibt es dort schon. Nichts wurde überschrieben. */
    data object Exists : ShareResult

    /** Der Vermittler hat die Angaben abgelehnt. Erneutes Senden hilft nur nach einer Änderung. */
    data class Rejected(val message: String) : ShareResult

    /** Nicht gesendet (offline, Limit erreicht, abgeschaltet). Später erneut versuchen. */
    data class Retry(val message: String) : ShareResult
}

/**
 * Schickt ein eigenes Lebensmittel an den Vermittler auf stickpump.de, der es bei Open Food Facts einträgt.
 * Nur auf ausdrücklichen Tipp. Gesendet wird genau, was die Vorschau zeigt, plus eine zufällige Installations-ID.
 */
class FoodShareClient(private val poster: JsonPoster, private val prefs: KeyValueStore, private val endpoint: String = ENDPOINT) {

    /** Zufällige ID dieser Installation, damit Moderatoren einzelne Nutzer sperren können, ohne das App-Konto zu treffen. Kein Gerätebezug. */
    fun installationId(): String =
        prefs.getString(KEY_ID, null)?.takeIf { it.length == 32 }
            ?: List(32) { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("").also { id -> prefs.edit { putString(KEY_ID, id) } }

    @OptIn(ExperimentalEncodingApi::class)
    fun requestBody(food: CustomFoodEntity, appVersion: String, photoJpeg: ByteArray? = null): String = buildJsonObject {
        put("v", 1)
        put("appVersion", appVersion)
        put("appUuid", installationId())
        put("lang", if (AppLocale.isEnglish) "en" else "de")
        put("confirmedFromPackage", true)
        if (photoJpeg != null) {
            put("photoConfirmed", true)
            put("photoJpegBase64", Base64.encode(photoJpeg))
        }
        put("food", buildJsonObject {
            put("barcode", FoodShare.barcodeFor(food.barcode))
            put("name", food.name.trim())
            put("brands", food.brand?.trim())
            put("kcal", food.per100.kcal)
            put("proteinG", food.per100.proteinG)
            put("carbsG", food.per100.carbsG)
            put("fatG", food.per100.fatG)
            put("portionG", food.portionG)
        })
    }.toPrettyString()

    /** [photoJpeg]: freiwilliges Foto der Nährwerttabelle, als JPEG unter 1 MB. */
    suspend fun send(food: CustomFoodEntity, appVersion: String, photoJpeg: ByteArray? = null): ShareResult {
        if (photoJpeg != null && photoJpeg.size > MAX_PHOTO_BYTES) return ShareResult.Rejected(tr("Das Foto ist zu groß.", "The photo is too large."))
        FoodShare.problem(food.barcode, food.name, food.brand, food.per100, food.portionG)?.let { return ShareResult.Rejected(it) }
        val reply = try {
            poster.post(endpoint, requestBody(food, appVersion, photoJpeg))
        } catch (e: NetworkException) {
            return ShareResult.Retry(tr("Keine Verbindung. Nichts wurde gesendet.", "No connection. Nothing was sent."))
        }
        return parseReply(reply)
    }

    companion object {
        const val ENDPOINT = "https://stickpump.de/api/share-food.php"
        private const val KEY_ID = "installationId"
        const val PREFS = "food_share"
        const val MAX_PHOTO_BYTES = 1_000_000

        fun parseReply(reply: HttpReply): ShareResult {
            val o = runCatching { Json.parseToJsonElement(reply.body) as JsonObject }.getOrNull()
            val message = (o?.get("message") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            return when ((o?.get("status") as? JsonPrimitive)?.contentOrNull) {
                "created" -> ShareResult.Created(photoFailed = (o["photo"] as? JsonPrimitive)?.contentOrNull == "failed")
                "exists" -> ShareResult.Exists
                "rejected" -> ShareResult.Rejected(message ?: tr("Die Angaben wurden abgelehnt.", "The details were rejected."))
                "limited" -> ShareResult.Retry(message ?: tr("Gerade zu viele Anfragen. Bitte später erneut senden.", "Too many requests right now. Please send again later."))
                "disabled" -> ShareResult.Retry(message ?: tr("Teilen ist gerade nicht verfügbar. Bitte später erneut senden.", "Sharing is not available right now. Please send again later."))
                else -> ShareResult.Retry(message ?: tr("Open Food Facts ist gerade nicht erreichbar. Bitte später erneut senden.", "Open Food Facts is not reachable right now. Please send again later."))
            }
        }
    }
}
