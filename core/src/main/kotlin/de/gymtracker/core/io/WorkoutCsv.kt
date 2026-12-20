package de.gymtracker.core.io

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.roundToInt

/** Herkunft einer importierten CSV-Datei. */
enum class CsvSource(val label: String) { STRONG("Strong"), HEVY("Hevy") }

data class ImportedSet(
    val type: SetType,
    val weightKg: Double,
    val reps: Int,
    /** Aus RPE umgerechnet (RIR = 10 − RPE, 0..6), null ohne Angabe. */
    val rir: Int?,
    val notes: String = "",
)

data class ImportedExercise(val name: String, val notes: String, val sets: List<ImportedSet>)

/** Ein Training aus der Datei. Zeiten sind lokale Uhrzeit (die Exporte enthalten keine Zeitzone). */
data class ImportedWorkout(
    val name: String,
    val start: LocalDateTime,
    val end: LocalDateTime?,
    val notes: String,
    val exercises: List<ImportedExercise>,
)

data class CsvImport(
    val source: CsvSource,
    val workouts: List<ImportedWorkout>,
    /** Zeilen ohne Kraftsatz (Cardio, Zeit, Pausen-Einträge), nicht importiert. */
    val skippedRows: Int,
    /** Datei enthielt keine Einheit; Gewichte wurden in [assumedUnit] gelesen. */
    val assumedUnit: WeightUnit?,
)

class CsvFormatException(message: String) : Exception(message)

/**
 * Liest Trainings-Exporte von Strong und Hevy (Kopfzeilen-basiert, Spaltenreihenfolge egal).
 *
 * Strong: `Date, Workout Name, Duration, Exercise Name, Set Order, Weight, Reps, Distance, Seconds, Notes,
 * Workout Notes, RPE`; ältere/lokalisierte Exporte mit Semikolon, `Weight Unit` und `Workout Duration`.
 * `Set Order` "W" = Aufwärmsatz, "D" = Drop-Satz, "F" = Satz bis Versagen, Zahl = Arbeitssatz.
 *
 * Hevy: `title, start_time, end_time, description, exercise_title, superset_id, exercise_notes, set_index,
 * set_type, weight_kg|weight_lbs, reps, distance_km|distance_miles, duration_seconds, rpe`;
 * `set_type` normal/warmup/dropset/failure, Datum z. B. "26 Jul 2024, 07:32".
 */
object WorkoutCsvImport {

    fun parse(text: String, defaultUnit: WeightUnit = WeightUnit.KG): CsvImport {
        val delimiter = Csv.detectDelimiter(text)
        val rows = Csv.parse(text, delimiter)
        if (rows.isEmpty()) throw CsvFormatException("Die Datei ist leer.")
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val body = rows.drop(1)
        val decimalComma = delimiter == ';'
        return when {
            "exercise_title" in header && "start_time" in header -> parseHevy(header, body)
            "exercise name" in header && "date" in header -> parseStrong(header, body, defaultUnit, decimalComma)
            else -> throw CsvFormatException("Unbekanntes Format. Erwartet wird ein CSV-Export aus Strong oder Hevy.")
        }
    }

    private class Cols(header: List<String>) {
        private val idx = header.withIndex().associate { it.value to it.index }
        fun has(name: String) = name in idx
        fun get(row: List<String>, name: String): String = idx[name]?.let { row.getOrNull(it) }?.trim().orEmpty()
    }

    private fun parseStrong(header: List<String>, body: List<List<String>>, defaultUnit: WeightUnit, decimalComma: Boolean): CsvImport {
        val c = Cols(header)
        val hasUnit = c.has("weight unit")
        var skipped = 0
        val groups = LinkedHashMap<Pair<String, String>, MutableList<List<String>>>()
        for (r in body) groups.getOrPut(c.get(r, "date") to c.get(r, "workout name")) { mutableListOf() }.add(r)
        val workouts = groups.map { (key, rows) ->
            val start = parseDateTime(key.first) ?: throw CsvFormatException("Unbekanntes Datum: ${key.first}")
            val durationText = c.get(rows.first(), "duration").ifEmpty { c.get(rows.first(), "workout duration") }
            val end = parseDuration(durationText)?.takeIf { it > 0 }?.let { start.plusSeconds(it) }
            val exercises = LinkedHashMap<String, Pair<String, MutableList<ImportedSet>>>()
            for (r in rows) {
                val name = c.get(r, "exercise name")
                val order = c.get(r, "set order").uppercase(Locale.ROOT)
                val type = when {
                    order == "W" -> SetType.WARMUP
                    order == "D" -> SetType.DROP
                    order == "F" || order.toIntOrNull() != null -> SetType.WORKING
                    else -> null // z. B. "Rest Timer"
                }
                val reps = parseNumber(c.get(r, "reps"), decimalComma)?.roundToInt() ?: 0
                val weight = parseNumber(c.get(r, "weight"), decimalComma) ?: 0.0
                if (name.isEmpty() || type == null || reps <= 0) { skipped++; continue }
                val unit = if (hasUnit) unitOf(c.get(r, "weight unit")) ?: defaultUnit else defaultUnit
                val set = ImportedSet(type, unit.toKg(weight), reps, rirFromRpe(parseNumber(c.get(r, "rpe"), decimalComma)), c.get(r, "notes"))
                exercises.getOrPut(name) { "" to mutableListOf() }.second.add(set)
            }
            ImportedWorkout(
                name = key.second.ifEmpty { "Training" },
                start = start,
                end = end,
                notes = c.get(rows.first(), "workout notes"),
                exercises = exercises.map { (n, v) -> ImportedExercise(n, v.first, v.second) },
            )
        }.filter { it.exercises.isNotEmpty() }
        return CsvImport(CsvSource.STRONG, workouts, skipped, if (hasUnit) null else defaultUnit)
    }

    private fun parseHevy(header: List<String>, body: List<List<String>>): CsvImport {
        val c = Cols(header)
        val lbs = !c.has("weight_kg") && c.has("weight_lbs")
        var skipped = 0
        val groups = LinkedHashMap<Pair<String, String>, MutableList<List<String>>>()
        for (r in body) groups.getOrPut(c.get(r, "title") to c.get(r, "start_time")) { mutableListOf() }.add(r)
        val workouts = groups.map { (key, rows) ->
            val start = parseDateTime(key.second) ?: throw CsvFormatException("Unbekanntes Datum: ${key.second}")
            val end = parseDateTime(c.get(rows.first(), "end_time"))?.takeIf { it.isAfter(start) }
            val exercises = LinkedHashMap<String, Pair<String, MutableList<ImportedSet>>>()
            for (r in rows) {
                val name = c.get(r, "exercise_title")
                val type = when (c.get(r, "set_type").lowercase(Locale.ROOT)) {
                    "warmup" -> SetType.WARMUP
                    "dropset" -> SetType.DROP
                    else -> SetType.WORKING
                }
                val reps = parseNumber(c.get(r, "reps"), false)?.roundToInt() ?: 0
                val raw = parseNumber(c.get(r, if (lbs) "weight_lbs" else "weight_kg"), false) ?: 0.0
                if (name.isEmpty() || reps <= 0) { skipped++; continue }
                val weight = if (lbs) WeightUnit.LB.toKg(raw) else raw
                val set = ImportedSet(type, weight, reps, rirFromRpe(parseNumber(c.get(r, "rpe"), false)))
                exercises.getOrPut(name) { c.get(r, "exercise_notes") to mutableListOf() }.second.add(set)
            }
            ImportedWorkout(
                name = key.first.ifEmpty { "Training" },
                start = start,
                end = end,
                notes = c.get(rows.first(), "description"),
                exercises = exercises.map { (n, v) -> ImportedExercise(n, v.first, v.second) },
            )
        }.filter { it.exercises.isNotEmpty() }
        return CsvImport(CsvSource.HEVY, workouts, skipped, null)
    }

    /** RIR = 10 − RPE, gerundet und auf 0..6 begrenzt (6 = "6+"). RPE außerhalb 1..10 wird ignoriert. */
    fun rirFromRpe(rpe: Double?): Int? {
        if (rpe == null || rpe < 1.0 || rpe > 10.0) return null
        return (10.0 - rpe).roundToInt().coerceIn(0, 6)
    }

    private fun unitOf(text: String): WeightUnit? = when (text.lowercase(Locale.ROOT)) {
        "kg", "kgs" -> WeightUnit.KG
        "lb", "lbs" -> WeightUnit.LB
        else -> null
    }

    /** Zahl mit Punkt oder (bei Semikolon-Dateien) Komma als Dezimaltrennzeichen. */
    fun parseNumber(text: String, decimalComma: Boolean): Double? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val normalized = if (decimalComma || (',' in t && '.' !in t)) t.replace(',', '.') else t
        return normalized.toDoubleOrNull()
    }

    private val formats: List<DateTimeFormatter> = listOf(
        "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm",
        "d MMM yyyy, HH:mm", "d MMM yyyy, HH:mm:ss", "d MMM yyyy HH:mm", "MMM d, yyyy, HH:mm", "MMM d, yyyy HH:mm",
        "dd.MM.yyyy HH:mm:ss", "dd.MM.yyyy HH:mm", "dd.MM.yyyy, HH:mm", "M/d/yyyy H:mm:ss", "M/d/yyyy H:mm", "M/d/yyyy, h:mm a",
    ).map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH) }

    private val dateOnly: List<DateTimeFormatter> = listOf("yyyy-MM-dd", "dd.MM.yyyy", "d MMM yyyy")
        .map { DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH) }

    /** Liest gängige Datumsformate der Exporte; eine Zeitzonen-Angabe am Ende (z. B. "+0000", "Z") wird ignoriert. */
    fun parseDateTime(text: String): LocalDateTime? {
        val t = text.trim().replace(Regex("""\s*(Z|[+-]\d{2}:?\d{2})$"""), "").replace(Regex("""\.\d+$"""), "")
        if (t.isEmpty()) return null
        for (f in formats) runCatching { return LocalDateTime.parse(t, f) }
        for (f in dateOnly) runCatching { return LocalDate.parse(t, f).atTime(12, 0) }
        return null
    }

    /** Dauer in Sekunden aus "1h 5m", "44m", "30s", "01:02:00", "62:00" oder einer reinen Sekundenzahl. */
    fun parseDuration(text: String): Long? {
        val t = text.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return null
        t.toLongOrNull()?.let { return it }
        if (':' in t) {
            val parts = t.split(':').map { it.toLongOrNull() ?: return null }
            return when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                else -> null
            }
        }
        val m = Regex("""(\d+)\s*([hms])""").findAll(t).toList()
        if (m.isEmpty()) return null
        return m.sumOf { r ->
            val v = r.groupValues[1].toLong()
            when (r.groupValues[2]) { "h" -> v * 3600; "m" -> v * 60; else -> v }
        }
    }
}

/**
 * Hilft beim Zuordnen fremder Übungsnamen: Strong schreibt "Bench Press (Barbell)", die Übungsdatenbank
 * eher "Barbell Bench Press". Liefert Namensvarianten in absteigender Priorität.
 */
object ExerciseNameMatch {
    private val suffix = Regex("""^(.*?)\s*\(([^)]+)\)\s*$""")

    fun candidates(name: String): List<String> {
        val n = name.trim().replace(Regex("""\s+"""), " ")
        val out = linkedSetOf(n)
        suffix.matchEntire(n)?.let { m ->
            val base = m.groupValues[1].trim()
            val qual = m.groupValues[2].trim()
            out += "$qual $base"
            out += "$base $qual"
            out += base
        }
        return out.filter { it.isNotEmpty() }
    }

    /** Equipment aus einem Namen wie "Curl (Dumbbell)" oder "Hantelcurl"; [Equipment.OTHER], wenn nichts passt. */
    fun guessEquipment(name: String): Equipment {
        val n = name.lowercase(Locale.ROOT)
        return when {
            "smith" in n || "multipresse" in n -> Equipment.SMITH_MACHINE
            "ez bar" in n || "ez-bar" in n || "sz-stange" in n -> Equipment.EZ_BAR
            "barbell" in n || "langhantel" in n -> Equipment.BARBELL
            "dumbbell" in n || "kurzhantel" in n -> Equipment.DUMBBELL
            "kettlebell" in n -> Equipment.KETTLEBELL
            "cable" in n || "kabel" in n -> Equipment.CABLE
            "machine" in n || "maschine" in n -> Equipment.MACHINE
            "band" in n -> Equipment.BANDS
            "bodyweight" in n || "körpergewicht" in n -> Equipment.BODYWEIGHT
            else -> Equipment.OTHER
        }
    }
}

/** Ein Satz für den eigenen CSV-Export. */
data class ExportSetRow(
    val start: LocalDateTime,
    val workoutName: String,
    val exercise: String,
    /** 1-basiert innerhalb der Übung. */
    val setIndex: Int,
    val setType: SetType,
    val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    val notes: String,
)

/** Eigener Export: eine Zeile pro Satz, Komma-getrennt, Punkt als Dezimaltrennzeichen, Gewicht immer in kg. */
object WorkoutCsvExport {
    val HEADER = listOf("date", "workout_name", "exercise", "set_index", "set_type", "weight_kg", "reps", "rir", "notes")
    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun write(rows: List<ExportSetRow>): String = Csv.write(
        listOf(HEADER) + rows.map { r ->
            listOf(
                dateFormat.format(r.start.with(ChronoField.SECOND_OF_MINUTE, 0)),
                r.workoutName,
                r.exercise,
                r.setIndex.toString(),
                r.setType.name.lowercase(Locale.ROOT),
                formatKg(r.weightKg),
                r.reps.toString(),
                r.rir?.toString().orEmpty(),
                r.notes,
            )
        },
    )

    private fun formatKg(kg: Double): String {
        val rounded = Math.round(kg * 100) / 100.0
        return if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
    }
}
