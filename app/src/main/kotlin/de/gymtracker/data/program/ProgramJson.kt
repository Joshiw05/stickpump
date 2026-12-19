package de.gymtracker.data.program

import de.gymtracker.core.program.DayFile
import de.gymtracker.core.program.ExerciseRef
import de.gymtracker.core.program.PlannedExerciseFile
import de.gymtracker.core.program.PlannedSetFile
import de.gymtracker.core.program.ProgramFile
import de.gymtracker.core.program.WeekFile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Serialisierung des Plan-Austauschformats nach JSON. */
object ProgramJson {

    class ParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun toJson(file: ProgramFile): String = JSONObject().apply {
        put("app", "GymTracker")
        put("formatVersion", file.formatVersion)
        put("name", file.name)
        put("goal", file.goal)
        put("notes", file.notes)
        put("focus", JSONArray(file.focus))
        put("weeks", JSONArray(file.weeks.map { w ->
            JSONObject().apply {
                put("isDeload", w.isDeload)
                put("notes", w.notes)
                put("days", JSONArray(w.days.map { d ->
                    JSONObject().apply {
                        put("name", d.name)
                        put("exercises", JSONArray(d.exercises.map(::exerciseJson)))
                    }
                }))
            }
        }))
    }.toString(2)

    private fun exerciseJson(e: PlannedExerciseFile) = JSONObject().apply {
        put("exercise", JSONObject().apply {
            put("externalId", e.exercise.externalId ?: JSONObject.NULL)
            put("name", e.exercise.name)
            put("equipment", e.exercise.equipment)
            put("primary", JSONArray(e.exercise.primary))
            put("secondary", JSONArray(e.exercise.secondary))
        })
        put("supersetGroup", e.supersetGroup ?: JSONObject.NULL)
        put("progressionRule", e.progressionRule)
        put("restSeconds", e.restSeconds)
        put("notes", e.notes)
        put("sets", JSONArray(e.sets.map { s ->
            JSONObject().apply {
                put("setType", s.setType)
                put("repsMin", s.repsMin)
                put("repsMax", s.repsMax)
                put("targetRir", s.targetRir ?: JSONObject.NULL)
                put("targetWeightKg", s.targetWeightKg ?: JSONObject.NULL)
                put("percentOf1Rm", s.percentOf1Rm ?: JSONObject.NULL)
            }
        }))
    }

    /** Parst JSON. Wirft [ParseException] mit verständlicher Meldung bei kaputten Dateien. */
    fun fromJson(text: String): ProgramFile = try {
        val o = JSONObject(text)
        ProgramFile(
            formatVersion = o.optInt("formatVersion", 0),
            name = o.optString("name"),
            goal = o.optString("goal", "HYPERTROPHY"),
            notes = o.optString("notes"),
            focus = strings(o.arr("focus")),
            weeks = objects(o.arr("weeks")).map { w ->
                WeekFile(
                    isDeload = w.optBoolean("isDeload"),
                    notes = w.optString("notes"),
                    days = objects(w.arr("days")).map { d ->
                        DayFile(d.optString("name"), objects(d.arr("exercises")).map(::exerciseFrom))
                    },
                )
            },
        )
    } catch (e: JSONException) {
        throw ParseException("Datei ist kein gültiger GymTracker-Plan", e)
    } catch (e: ClassCastException) {
        throw ParseException("Datei ist kein gültiger GymTracker-Plan", e)
    }

    private fun exerciseFrom(o: JSONObject): PlannedExerciseFile {
        val ref = o.optJSONObject("exercise") ?: throw ParseException("Übung ohne Referenz")
        return PlannedExerciseFile(
            exercise = ExerciseRef(
                externalId = ref.optString("externalId").takeIf { it.isNotEmpty() && !ref.isNull("externalId") },
                name = ref.optString("name"),
                equipment = ref.optString("equipment", "OTHER"),
                primary = strings(ref.arr("primary")),
                secondary = strings(ref.arr("secondary")),
            ),
            supersetGroup = if (o.isNull("supersetGroup") || !o.has("supersetGroup")) null else o.optInt("supersetGroup"),
            progressionRule = o.optString("progressionRule", "DOUBLE_PROGRESSION"),
            restSeconds = o.optInt("restSeconds", 120),
            notes = o.optString("notes"),
            sets = objects(o.arr("sets")).map { s ->
                PlannedSetFile(
                    setType = s.optString("setType", "WORKING"),
                    repsMin = s.optInt("repsMin", 0),
                    repsMax = s.optInt("repsMax", 0),
                    targetRir = if (s.isNull("targetRir") || !s.has("targetRir")) null else s.optInt("targetRir"),
                    targetWeightKg = if (s.isNull("targetWeightKg") || !s.has("targetWeightKg")) null else s.optDouble("targetWeightKg"),
                    percentOf1Rm = if (s.isNull("percentOf1Rm") || !s.has("percentOf1Rm")) null else s.optDouble("percentOf1Rm"),
                )
            },
        )
    }

    /** Liefert das Array zu `key`, null wenn der Schlüssel fehlt. Falscher Typ ist ein Fehler. */
    private fun JSONObject.arr(key: String): JSONArray? {
        if (!has(key) || isNull(key)) return null
        return opt(key) as? JSONArray ?: throw ParseException("Feld \"$key\" muss eine Liste sein")
    }

    private fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
    private fun objects(a: JSONArray?): List<JSONObject> = if (a == null) emptyList() else List(a.length()) { a.getJSONObject(it) }
}
