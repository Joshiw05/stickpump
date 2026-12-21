package de.gymtracker.data.io

import androidx.room.withTransaction
import de.gymtracker.core.io.CsvImport
import de.gymtracker.core.io.ExerciseNameMatch
import de.gymtracker.core.io.ExportSetRow
import de.gymtracker.core.io.ImportedWorkout
import de.gymtracker.core.io.WorkoutCsvExport
import de.gymtracker.core.io.WorkoutCsvImport
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

data class CsvExport(val text: String, val sets: Int)

/** Ergebnis eines CSV-Imports für die Zusammenfassung. */
data class CsvImportSummary(
    val source: String,
    val workouts: Int,
    val sets: Int,
    val newExercises: List<String>,
    /** Trainings mit gleichem Start und Namen, die schon vorhanden waren. */
    val duplicates: Int,
    val skippedRows: Int,
    val assumedUnit: WeightUnit?,
)

/**
 * CSV-Export der gesamten Trainingshistorie (ein Satz pro Zeile) und Import von Strong-/Hevy-Exporten.
 * Das Zerlegen der Dateien liegt getestet in `:core` ([WorkoutCsvImport], [WorkoutCsvExport]).
 */
@Singleton
class WorkoutCsvRepository @Inject constructor(private val db: GymDatabase) {
    private val sessions get() = db.sessionDao()
    private val exercises get() = db.exerciseDao()

    /** Alle beendeten Trainings als CSV-Text; Zeiten in [zone]. */
    suspend fun exportCsv(zone: TimeZone = TimeZone.currentSystemDefault()): CsvExport {
        val rows = ArrayList<ExportSetRow>()
        for (s in sessions.finishedSessions()) {
            val full = sessions.getFull(s.id) ?: continue
            val start = s.startedAt.toLocalDateTime(zone)
            for (ex in full.exercises.sortedBy { it.sessionExercise.position }) {
                ex.sets.filter { it.isCompleted }.sortedBy { it.position }.forEachIndexed { i, set ->
                    rows += ExportSetRow(
                        start = start,
                        workoutName = s.name,
                        exercise = ex.exercise.name,
                        setIndex = i + 1,
                        setType = set.setType,
                        weightKg = set.weightKg,
                        reps = set.reps,
                        rir = set.rir,
                        notes = set.notes,
                    )
                }
            }
        }
        return CsvExport(WorkoutCsvExport.write(rows), rows.size)
    }

    /** Liest die Datei (wirft [de.gymtracker.core.io.CsvFormatException]) und speichert die Trainings. */
    suspend fun importCsv(text: String, defaultUnit: WeightUnit, zone: TimeZone = TimeZone.currentSystemDefault()): CsvImportSummary =
        save(WorkoutCsvImport.parse(text, defaultUnit), zone)

    suspend fun save(parsed: CsvImport, zone: TimeZone): CsvImportSummary = db.withTransaction {
        val cache = HashMap<String, Long>()
        val created = ArrayList<String>()
        var workouts = 0
        var sets = 0
        var duplicates = 0
        for (w in parsed.workouts) {
            val startedAt = w.start.toInstant(zone)
            if (sessions.sessionExists(startedAt, w.name)) { duplicates++; continue }
            val endedAt = w.end?.toInstant(zone) ?: startedAt.plus(estimatedDuration(w))
            val sessionId = sessions.insertSession(
                WorkoutSessionEntity(name = w.name, startedAt = startedAt, endedAt = endedAt, notes = w.notes, isBackfilled = true),
            )
            w.exercises.forEachIndexed { pos, ex ->
                val key = ex.name.trim().lowercase(Locale.ROOT)
                val exerciseId = cache.getOrPut(key) {
                    resolve(ex.name) ?: exercises.insert(
                        ExerciseEntity(name = ex.name.trim(), equipment = ExerciseNameMatch.guessEquipment(ex.name), isCustom = true),
                    ).also { created += ex.name.trim() }
                }
                val seId = sessions.insertSessionExercise(
                    SessionExerciseEntity(sessionId = sessionId, exerciseId = exerciseId, position = pos, notes = ex.notes),
                )
                var lastParent: Long? = null
                ex.sets.forEachIndexed { i, s ->
                    val id = sessions.insertSet(
                        LoggedSetEntity(
                            sessionExerciseId = seId,
                            position = i,
                            setType = s.type,
                            weightKg = s.weightKg,
                            reps = s.reps,
                            rir = s.rir,
                            parentSetId = if (s.type == SetType.DROP) lastParent else null,
                            completedAt = startedAt,
                            notes = s.notes,
                        ),
                    )
                    if (s.type == SetType.WORKING) lastParent = id
                    sets++
                }
            }
            workouts++
        }
        CsvImportSummary(parsed.source.label, workouts, sets, created, duplicates, parsed.skippedRows, parsed.assumedUnit)
    }

    /** Deutscher oder englischer Name, ohne Groß-/Kleinschreibung, mit Strong-Varianten wie "Bench Press (Barbell)". */
    private suspend fun resolve(name: String): Long? {
        for (candidate in ExerciseNameMatch.candidates(name)) exercises.findByName(candidate)?.let { return it.id }
        return null
    }

    /** Ohne Endzeit: grob 3 Minuten pro Satz, mindestens 20 Minuten. */
    private fun estimatedDuration(w: ImportedWorkout): Duration =
        maxOf(20L, 3L * w.exercises.sumOf { it.sets.size }).minutes
}
