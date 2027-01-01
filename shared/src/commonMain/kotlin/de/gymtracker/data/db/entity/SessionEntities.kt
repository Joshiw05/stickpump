package de.gymtracker.data.db.entity

import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.Muscle
import de.gymtracker.data.db.InstantMillis
import kotlinx.serialization.Serializable
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.gymtracker.core.model.RepType
import de.gymtracker.core.model.SetType
import de.gymtracker.core.watch.WorkoutVitals
import kotlin.time.Instant

/**
 * Durchgeführtes Training. `endedAt == null` bedeutet laufende Session.
 * Nachträglich eingetragene Historie setzt `isBackfilled = true`.
 */
@Entity(
    tableName = "workout_session",
    foreignKeys = [
        ForeignKey(ProgramDayEntity::class, ["id"], ["programDayId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(GymProfileEntity::class, ["id"], ["gymProfileId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("programDayId"), Index("gymProfileId"), Index("startedAt")],
)
@Serializable data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programDayId: Long? = null,
    val gymProfileId: Long? = null,
    val name: String = "",
    @Serializable(with = InstantMillis::class) val startedAt: Instant,
    @Serializable(with = InstantMillis::class) val endedAt: Instant? = null,
    val bodyWeightKg: Double? = null,
    val notes: String = "",
    val isBackfilled: Boolean = false,
    /** Spindnummer im Studio, optional. Freitext, weil manche Spinde Buchstaben haben. */
    val lockerNumber: String? = null,
)

/** Übung innerhalb einer Session. `replacedExerciseId` hält den Übungstausch fest. */
@Entity(
    tableName = "session_exercise",
    foreignKeys = [
        ForeignKey(WorkoutSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(PlannedExerciseEntity::class, ["id"], ["plannedExerciseId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("sessionId"), Index("exerciseId"), Index("plannedExerciseId")],
)
@Serializable data class SessionExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: Long,
    val plannedExerciseId: Long? = null,
    val replacedExerciseId: Long? = null,
    val position: Int,
    val supersetGroup: Int? = null,
    val notes: String = "",
)

/**
 * Geloggter Satz. Drop-Sets: `setType = DROP` und `parentSetId` zeigt auf den Ausgangssatz.
 * Teilwiederholungen werden in `partialReps` getrennt gezählt.
 */
@Entity(
    tableName = "logged_set",
    foreignKeys = [
        ForeignKey(SessionExerciseEntity::class, ["id"], ["sessionExerciseId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(LoggedSetEntity::class, ["id"], ["parentSetId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sessionExerciseId"), Index("parentSetId")],
)
@Serializable data class LoggedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionExerciseId: Long,
    val position: Int,
    val setType: SetType = SetType.WORKING,
    val repType: RepType = RepType.FULL,
    val weightKg: Double,
    val reps: Int,
    val partialReps: Int = 0,
    /** 0..6, 6 = 6+. Null = nicht angegeben. */
    val rir: Int? = null,
    val parentSetId: Long? = null,
    val isCompleted: Boolean = true,
    @Serializable(with = InstantMillis::class) val completedAt: Instant? = null,
    val notes: String = "",
)

/** Puls und Kalorien eines Trainings von der Uhr, siehe [WorkoutVitals]. */
@Entity(
    tableName = "session_vitals",
    foreignKeys = [ForeignKey(WorkoutSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
@Serializable data class SessionVitalsEntity(
    @PrimaryKey val sessionId: Long,
    val stepSeconds: Int,
    /** Pulswerte mit Komma getrennt, 0 = Lücke. Eine Zeile je Training statt Hunderter je Messwert. */
    val bpm: String,
    val kcal: Double? = null,
) {
    fun toVitals() = WorkoutVitals(stepSeconds, bpm.split(',').mapNotNull { it.toIntOrNull() }, kcal)

    companion object {
        fun of(sessionId: Long, v: WorkoutVitals) = SessionVitalsEntity(sessionId, v.stepSeconds, v.bpm.joinToString(","), v.kcal)
    }
}

/** Einfaches Cardio-Log: Dauer, Distanz, am Laufband Steigung, Kalorien von Hand. */
@Entity(
    tableName = "cardio_log",
    foreignKeys = [
        ForeignKey(WorkoutSessionEntity::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("sessionId"), Index("exerciseId"), Index("performedAt")],
)
@Serializable data class CardioLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long? = null,
    val exerciseId: Long? = null,
    val activity: String,
    val durationSeconds: Int,
    val distanceMeters: Double? = null,
    @Serializable(with = InstantMillis::class) val performedAt: Instant,
    val notes: String = "",
    val inclinePercent: Double? = null,
    val kcal: Int? = null,
)

data class SessionExerciseWithSets(
    @Embedded val sessionExercise: SessionExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionExerciseId")
    val sets: List<LoggedSetEntity>,
    @Relation(parentColumn = "exerciseId", entityColumn = "exerciseId")
    val muscles: List<ExerciseMuscleEntity> = emptyList(),
) {
    val primary: List<Muscle> get() = exercise.trained(muscles, MuscleRole.PRIMARY)

    /** Sätze in Anzeigereihenfolge, siehe [warmupsFirst]. */
    fun orderedSets(): List<LoggedSetEntity> = sets.warmupsFirst()
}

/**
 * Aufwärmsätze stehen immer vorn, auch wenn sie erst später dazukamen. `position` bleibt dabei unverändert:
 * Die Uhr spricht Sätze eines bei ihr gestarteten Trainings über diese Stelle an.
 */
fun List<LoggedSetEntity>.warmupsFirst(): List<LoggedSetEntity> = sortedWith(compareBy({ it.setType != SetType.WARMUP }, { it.position }))

data class SessionFull(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(entity = SessionExerciseEntity::class, parentColumn = "id", entityColumn = "sessionId")
    val exercises: List<SessionExerciseWithSets>,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val cardio: List<CardioLogEntity>,
)

/** Projektion für Historie/Progression: ein Arbeitssatz mit Datum. */
data class SetHistoryRow(
    val sessionId: Long,
    @Serializable(with = InstantMillis::class) val startedAt: Instant,
    val weightKg: Double,
    val reps: Int,
    val rir: Int?,
    val setType: SetType,
    /** Training aus einer Deload-Woche des Plans. */
    val deload: Boolean = false,
)
