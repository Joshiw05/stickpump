package de.gymtracker.data.nutrition

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.FoodShare
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.toPrettyString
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
    data object Created : ShareResult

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

    fun requestBody(food: CustomFoodEntity, appVersion: String): String = buildJsonObject {
        put("v", 1)
        put("appVersion", appVersion)
        put("appUuid", installationId())
        put("lang", if (AppLocale.isEnglish) "en" else "de")
        put("confirmedFromPackage", true)
        put("food", buildJsonObject {
            put("barcode", FoodShare.barcodeFor(food.barcode))
            put("name", food.name.trim())
            put("kcal", food.per100.kcal)
            put("proteinG", food.per100.proteinG)
            put("carbsG", food.per100.carbsG)
            put("fatG", food.per100.fatG)
            put("portionG", food.portionG)
        })
    }.toPrettyString()

    suspend fun send(food: CustomFoodEntity, appVersion: String): ShareResult {
        FoodShare.problem(food.barcode, food.name, food.per100, food.portionG)?.let { return ShareResult.Rejected(it) }
        val reply = try {
            poster.post(endpoint, requestBody(food, appVersion))
        } catch (e: NetworkException) {
            return ShareResult.Retry(tr("Keine Verbindung. Nichts wurde gesendet.", "No connection. Nothing was sent."))
        }
        return parseReply(reply)
    }

    companion object {
        const val ENDPOINT = "https://stickpump.de/api/share-food.php"
        private const val KEY_ID = "installationId"
        const val PREFS = "food_share"

        fun parseReply(reply: HttpReply): ShareResult {
            val o = runCatching { Json.parseToJsonElement(reply.body) as JsonObject }.getOrNull()
            val message = (o?.get("message") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            return when ((o?.get("status") as? JsonPrimitive)?.contentOrNull) {
                "created" -> ShareResult.Created
                "exists" -> ShareResult.Exists
                "rejected" -> ShareResult.Rejected(message ?: tr("Die Angaben wurden abgelehnt.", "The details were rejected."))
                "limited" -> ShareResult.Retry(message ?: tr("Gerade zu viele Anfragen. Bitte später erneut senden.", "Too many requests right now. Please send again later."))
                "disabled" -> ShareResult.Retry(message ?: tr("Teilen ist gerade nicht verfügbar. Bitte später erneut senden.", "Sharing is not available right now. Please send again later."))
                else -> ShareResult.Retry(message ?: tr("Open Food Facts ist gerade nicht erreichbar. Bitte später erneut senden.", "Open Food Facts is not reachable right now. Please send again later."))
            }
        }
    }
}
