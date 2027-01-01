package de.gymtracker.data.stats

import de.gymtracker.core.i18n.tr

import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.ExercisePoint
import de.gymtracker.core.stats.MuscleLevel
import de.gymtracker.core.stats.MuscleRecovery
import de.gymtracker.core.stats.PersonalRecord
import de.gymtracker.core.stats.RecordSet
import de.gymtracker.core.stats.Records
import de.gymtracker.core.stats.Recovery
import de.gymtracker.core.stats.RecoverySet
import de.gymtracker.core.stats.SessionStat
import de.gymtracker.core.stats.SetRecord
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.stats.StrengthLevels
import de.gymtracker.core.stats.StrengthStandards
import de.gymtracker.core.stats.Summaries
import de.gymtracker.core.stats.VolumeMath
import de.gymtracker.core.stats.WeekMath
import de.gymtracker.core.stats.WeekSummary
import de.gymtracker.data.AssetSource
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.dao.RecordSetRow
import de.gymtracker.data.db.dao.TrainedExerciseRow
import de.gymtracker.data.settings.SettingsStore
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** Rekord mit Übungsnamen für die Rekordliste. */
data class RecordEntry(val record: PersonalRecord, val exerciseName: String)

fun RecordSetRow.toRecordSet() = RecordSet(setId, exerciseId, startedAt, weightKg, reps, rir, setType)

/** Wochenvolumen je Muskel, plus Summen je Körperregion. */
data class WeekVolume(val weekStart: Instant, val muscles: Map<Muscle, Double>) {
    val regions: Map<BodyRegion, Double> get() = VolumeMath.byRegion(muscles)
}

data class LevelsResult(
    val bodyWeightKg: Double,
    val sex: Sex,
    val levelNames: List<String>,
    val muscles: Map<Muscle, MuscleLevel>,
    /** Seed-ID zu Anzeigename, damit die Level-Liste die Übungsnamen der App zeigt. */
    val exerciseNames: Map<String, String> = emptyMap(),
)

/** Datenzugriff für Dashboard, Volumen, Levels und Übungsverlauf. Rechnet in `:core`, hier nur Abfragen. */
class StatsRepository(
    private val db: GymDatabase,
    private val profile: ProfileStore,
    private val settings: SettingsStore,
    private val assets: AssetSource,
) {
    private val dao get() = db.sessionDao()

    val standards: StrengthStandards by lazy {
        StrengthStandardsParser.parse(assets.text("strength_standards.json"))
    }

    private val bodyMapMale: BodyMapData by lazy {
        BodyMapData.parse(assets.text("bodymap.json"))
    }
    private val bodyMapFemale: BodyMapData by lazy {
        BodyMapData.parse(assets.text("bodymap_female.json"))
    }

    /** Körperkarte passend zur gewählten Referenz (Mann/Frau). */
    val bodyMap: BodyMapData get() = if (sex == Sex.FEMALE) bodyMapFemale else bodyMapMale

    var bodyWeightKg: Double
        get() = profile.bodyWeightKg
        set(value) { profile.bodyWeightKg = value }

    var sex: Sex
        get() = profile.sex
        set(value) { profile.sex = value }

    /** Die letzten [weeks] Wochen, älteste zuerst. */
    suspend fun weekly(now: Instant, zone: TimeZone, weeks: Int): List<WeekSummary> {
        val from = WeekMath.weekStartAgo(now, zone, weeks - 1)
        val stats = dao.sessionStats(from).map {
            SessionStat(it.startedAt, Summaries.duration(it.startedAt, it.endedAt), it.workingSets, it.tonnageKg)
        }
        return Summaries.weekly(stats, now, zone, weeks)
    }

    /** Gewichtetes Satzvolumen je Muskel für die letzten [weeks] Wochen, älteste zuerst. */
    suspend fun weeklyVolume(now: Instant, zone: TimeZone, weeks: Int): List<WeekVolume> =
        (weeks - 1 downTo 0).map { ago ->
            val start = WeekMath.weekStartAgo(now, zone, ago)
            val rows = dao.volumeByMuscle(start, WeekMath.nextWeek(start, zone), settings.current.secondaryWeight)
            WeekVolume(start, rows.associate { it.muscle to it.sets })
        }

    suspend fun levels(): LevelsResult {
        val sets = dao.strengthSets().map { SetRecord(de.gymtracker.core.catalog.VariantId.source(it.externalId), it.startedAt, it.weightKg, it.reps, it.rir) }
        val best = StrengthLevels.bestE1rm(sets)
        val confirmed = StrengthLevels.confirmedE1rm(sets)
        val bw = profile.bodyWeightKg
        return LevelsResult(bw, profile.sex, standards.levelNames.map(::displayLevelName), StrengthLevels.muscleLevels(best, standards, bw, profile.sex, confirmed), dao.exerciseNamesByExternalId().associate { it.externalId to it.name })
    }

    /** Erholungszustand je Muskel aus den Arbeitssätzen der letzten 7 Tage. */
    suspend fun recovery(now: Instant): Map<Muscle, MuscleRecovery> {
        val from = now - Recovery.WINDOW_DAYS.days
        val sets = dao.recentMuscleSets(from, settings.current.secondaryWeight)
            .map { RecoverySet(it.muscle, it.weight, it.doneAt.toEpochMilliseconds()) }
        return Recovery.compute(sets, now.toEpochMilliseconds())
    }

    suspend fun trainedExercises(): List<TrainedExerciseRow> = dao.trainedExercises()

    /** Persönliche Rekorde aus der gesamten Historie, neueste zuerst. */
    suspend fun records(): List<RecordEntry> {
        val rows = dao.recordSets()
        val names = rows.associate { it.exerciseId to it.name }
        return Records.feed(rows.map { it.toRecordSet() }).map { RecordEntry(it, names[it.key].orEmpty()) }
    }

    suspend fun exerciseSeries(exerciseId: Long): List<ExercisePoint> =
        Summaries.exerciseSeries(
            dao.workingSetHistory(exerciseId, limit = 2000).map { SetRecord(exerciseId.toString(), it.startedAt, it.weightKg, it.reps, it.rir) },
        )
}

/** Stufennamen stehen deutsch in der Datentabelle; angezeigt werden sie in der App-Sprache. */
internal fun displayLevelName(de: String): String = when (de) {
    "Anfänger" -> tr("Anfänger", "Beginner")
    "Geübt" -> tr("Geübt", "Novice")
    "Fortgeschritten" -> tr("Fortgeschritten", "Intermediate")
    "Experte" -> tr("Experte", "Advanced")
    else -> de
}
