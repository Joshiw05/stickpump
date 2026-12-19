package de.gymtracker.data.stats

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.ExercisePoint
import de.gymtracker.core.stats.MuscleLevel
import de.gymtracker.core.stats.SessionStat
import de.gymtracker.core.stats.SetRecord
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.stats.StrengthLevels
import de.gymtracker.core.stats.StrengthStandards
import de.gymtracker.core.stats.Summaries
import de.gymtracker.core.stats.VolumeMath
import de.gymtracker.core.stats.WeekMath
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.db.dao.TrainedExerciseRow
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Wochenvolumen je Muskel, plus Summen je Körperregion. */
data class WeekVolume(val weekStart: Instant, val muscles: Map<Muscle, Double>) {
    val regions: Map<BodyRegion, Double> get() = VolumeMath.byRegion(muscles)
}

data class LevelsResult(
    val bodyWeightKg: Double,
    val sex: Sex,
    val levelNames: List<String>,
    val muscles: Map<Muscle, MuscleLevel>,
)

/** Datenzugriff für Dashboard, Volumen, Levels und Übungsverlauf. Rechnet in `:core`, hier nur Abfragen. */
@Singleton
class StatsRepository @Inject constructor(
    private val db: GymDatabase,
    private val profile: ProfileStore,
    private val settings: SettingsStore,
    @ApplicationContext private val context: Context,
) {
    private val dao get() = db.sessionDao()

    val standards: StrengthStandards by lazy {
        StrengthStandardsParser.parse(context.assets.open("strength_standards.json").bufferedReader().use { it.readText() })
    }

    val bodyMap: BodyMapData by lazy {
        BodyMapData.parse(context.assets.open("bodymap.json").bufferedReader().use { it.readText() })
    }

    var bodyWeightKg: Double
        get() = profile.bodyWeightKg
        set(value) { profile.bodyWeightKg = value }

    var sex: Sex
        get() = profile.sex
        set(value) { profile.sex = value }

    /** Die letzten [weeks] Wochen, älteste zuerst. */
    suspend fun weekly(now: Instant, zone: ZoneId, weeks: Int): List<WeekSummary> {
        val from = WeekMath.weekStartAgo(now, zone, weeks - 1)
        val stats = dao.sessionStats(from).map {
            SessionStat(it.startedAt, Summaries.duration(it.startedAt, it.endedAt), it.workingSets, it.tonnageKg)
        }
        return Summaries.weekly(stats, now, zone, weeks)
    }

    /** Gewichtetes Satzvolumen je Muskel für die letzten [weeks] Wochen, älteste zuerst. */
    suspend fun weeklyVolume(now: Instant, zone: ZoneId, weeks: Int): List<WeekVolume> =
        (weeks - 1 downTo 0).map { ago ->
            val start = WeekMath.weekStartAgo(now, zone, ago)
            val rows = dao.volumeByMuscle(start, WeekMath.nextWeek(start, zone), settings.current.secondaryWeight)
            WeekVolume(start, rows.associate { it.muscle to it.sets })
        }

    suspend fun levels(): LevelsResult {
        val sets = dao.strengthSets().map { SetRecord(it.externalId, it.startedAt, it.weightKg, it.reps, it.rir) }
        val best = StrengthLevels.bestE1rm(sets)
        val bw = profile.bodyWeightKg
        return LevelsResult(bw, profile.sex, standards.levelNames, StrengthLevels.muscleLevels(best, standards, bw, profile.sex))
    }

    suspend fun trainedExercises(): List<TrainedExerciseRow> = dao.trainedExercises()

    suspend fun exerciseSeries(exerciseId: Long): List<ExercisePoint> =
        Summaries.exerciseSeries(
            dao.workingSetHistory(exerciseId, limit = 2000).map { SetRecord(exerciseId.toString(), it.startedAt, it.weightKg, it.reps, it.rir) },
        )
}
