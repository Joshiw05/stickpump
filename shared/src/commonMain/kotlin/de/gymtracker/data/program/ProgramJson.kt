package de.gymtracker.data.program

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.program.DayFile
import de.gymtracker.core.program.ExerciseRef
import de.gymtracker.core.program.PlannedExerciseFile
import de.gymtracker.core.program.PlannedSetFile
import de.gymtracker.core.program.ProgramFile
import de.gymtracker.core.program.WeekFile
import de.gymtracker.data.boolean
import de.gymtracker.data.doubleOrNull
import de.gymtracker.data.intOrNull
import de.gymtracker.data.objects
import de.gymtracker.data.parseJson
import de.gymtracker.data.stringOrNull
import de.gymtracker.data.strings
import de.gymtracker.data.toPrettyString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Serialisierung des Plan-Austauschformats nach JSON. */
object ProgramJson {

    class ParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun toJson(file: ProgramFile): String = buildJsonObject {
        put("app", "Stickpump")
        put("formatVersion", file.formatVersion)
        put("name", file.name)
        put("goal", file.goal)
        put("notes", file.notes)
        putStrings("focus", file.focus)
        putObjects("weeks", file.weeks) { w ->
            put("isDeload", w.isDeload)
            put("notes", w.notes)
            putObjects("days", w.days) { d ->
                put("name", d.name)
                putObjects("exercises", d.exercises) { putExercise(it) }
            }
        }
    }.toPrettyString()

    private fun JsonObjectBuilder.putExercise(e: PlannedExerciseFile) {
        putJsonObject("exercise") {
            put("externalId", e.exercise.externalId)
            put("name", e.exercise.name)
            put("equipment", e.exercise.equipment)
            putStrings("primary", e.exercise.primary)
            putStrings("secondary", e.exercise.secondary)
        }
        put("supersetGroup", e.supersetGroup)
        put("progressionRule", e.progressionRule)
        put("restSeconds", e.restSeconds)
        put("notes", e.notes)
        e.cardioMinutes?.let { put("cardioMinutes", it) }
        putObjects("sets", e.sets) { s ->
            put("setType", s.setType)
            put("repsMin", s.repsMin)
            put("repsMax", s.repsMax)
            put("targetRir", s.targetRir)
            put("targetWeightKg", s.targetWeightKg)
            put("percentOf1Rm", s.percentOf1Rm)
        }
    }

    private fun JsonObjectBuilder.putStrings(key: String, values: List<String>) = putJsonArray(key) { values.forEach { add(it) } }
    private fun <T> JsonObjectBuilder.putObjects(key: String, values: List<T>, write: JsonObjectBuilder.(T) -> Unit) =
        putJsonArray(key) { values.forEach { v -> addJsonObject { write(v) } } }

    /** Parst JSON. Wirft [ParseException] mit verständlicher Meldung bei kaputten Dateien. */
    fun fromJson(text: String): ProgramFile = try {
        val o = parseJson(text).jsonObject
        ProgramFile(
            formatVersion = o.intOrNull("formatVersion") ?: 0,
            name = o.text("name"),
            goal = o.text("goal", "HYPERTROPHY"),
            notes = o.text("notes"),
            focus = o.arr("focus").strings(),
            weeks = o.arr("weeks").objects().map { w ->
                WeekFile(
                    isDeload = w.boolean("isDeload"),
                    notes = w.text("notes"),
                    days = w.arr("days").objects().map { d -> DayFile(d.text("name"), d.arr("exercises").objects().map(::exerciseFrom)) },
                )
            },
        )
    } catch (e: IllegalArgumentException) {
        throw ParseException(tr("Datei ist kein gültiger Stickpump-Plan", "File is not a valid Stickpump plan"), e)
    }

    private fun exerciseFrom(o: JsonObject): PlannedExerciseFile {
        val ref = o["exercise"] as? JsonObject ?: throw ParseException(tr("Übung ohne Referenz", "Exercise without reference"))
        return PlannedExerciseFile(
            exercise = ExerciseRef(
                externalId = ref.stringOrNull("externalId"),
                name = ref.text("name"),
                equipment = ref.text("equipment", "OTHER"),
                primary = ref.arr("primary").strings(),
                secondary = ref.arr("secondary").strings(),
            ),
            supersetGroup = o.intOrNull("supersetGroup"),
            progressionRule = o.text("progressionRule", "DOUBLE_PROGRESSION"),
            restSeconds = o.intOrNull("restSeconds") ?: 120,
            notes = o.text("notes"),
            sets = o.arr("sets").objects().map { s ->
                PlannedSetFile(
                    setType = s.text("setType", "WORKING"),
                    repsMin = s.intOrNull("repsMin") ?: 0,
                    repsMax = s.intOrNull("repsMax") ?: 0,
                    targetRir = s.intOrNull("targetRir"),
                    targetWeightKg = s.doubleOrNull("targetWeightKg"),
                    percentOf1Rm = s.doubleOrNull("percentOf1Rm"),
                )
            },
            cardioMinutes = o.intOrNull("cardioMinutes"),
        )
    }

    private fun JsonObject.text(key: String, default: String = ""): String = stringOrNull(key) ?: default

    /** Liefert die Liste zu `key`, leer wenn der Schlüssel fehlt. Falscher Typ ist ein Fehler. */
    private fun JsonObject.arr(key: String): JsonArray = when (val v = get(key)) {
        null, JsonNull -> JsonArray(emptyList())
        is JsonArray -> v
        else -> throw ParseException("Feld \"$key\" muss eine Liste sein")
    }
}
