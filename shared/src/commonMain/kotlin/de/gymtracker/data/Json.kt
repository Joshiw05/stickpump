package de.gymtracker.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/*
 * Nachsichtiges Lesen von JSON: Fehlende Felder und `null` ergeben den Standardwert, Zahlen dürfen auch als Text dastehen.
 * Ein falscher Aufbau (Liste statt Objekt und Ähnliches) wirft [IllegalArgumentException].
 */

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
private val json = Json {
    isLenient = true
    prettyPrint = true
    prettyPrintIndent = "  "
}

internal fun parseJson(text: String): JsonElement = json.parseToJsonElement(text.removePrefix("\uFEFF"))
internal fun JsonElement.toPrettyString(): String = json.encodeToString(JsonElement.serializer(), this)

private fun JsonObject.value(key: String): JsonElement? = get(key)?.takeIf { it !is JsonNull }
private fun JsonObject.primitive(key: String): String? = (value(key) as? JsonPrimitive)?.content

internal fun JsonObject.string(key: String): String = requireNotNull(value(key)) { "\"$key\" fehlt" }.jsonPrimitive.content
internal fun JsonObject.stringOrNull(key: String): String? = primitive(key)?.takeIf { it.isNotEmpty() }
internal fun JsonObject.intOrNull(key: String): Int? = doubleOrNull(key)?.toInt()
internal fun JsonObject.doubleOrNull(key: String): Double? = primitive(key)?.toDoubleOrNull()?.takeIf { it.isFinite() }
internal fun JsonObject.double(key: String): Double = requireNotNull(doubleOrNull(key)) { "\"$key\" ist keine Zahl" }
internal fun JsonObject.boolean(key: String): Boolean = primitive(key).equals("true", ignoreCase = true)

internal fun JsonObject.obj(key: String): JsonObject = requireNotNull(value(key)) { "\"$key\" fehlt" }.jsonObject
internal fun JsonObject.array(key: String): JsonArray = requireNotNull(value(key)) { "\"$key\" fehlt" }.jsonArray
internal fun JsonObject.arrayOrNull(key: String): JsonArray? = value(key)?.jsonArray

internal fun JsonArray.strings(): List<String> = map { it.jsonPrimitive.content }
internal fun JsonArray.objects(): List<JsonObject> = map { it.jsonObject }
