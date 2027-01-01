package de.gymtracker.data.db.entity

import de.gymtracker.core.model.MuscleRole
import de.gymtracker.data.db.InstantMillis
import kotlinx.serialization.Serializable
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.model.SetType
import kotlin.time.Instant

/** Trainingsplan: Program > Week > Day > PlannedExercise > PlannedSet. */
@Entity(tableName = "program")
@Serializable data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val goal: ProgramGoal,
    val source: ProgramSource = ProgramSource.CUSTOM,
    val gymProfileId: Long? = null,
    val notes: String = "",
    val isActive: Boolean = false,
    val isArchived: Boolean = false,
    @Serializable(with = InstantMillis::class) val createdAt: Instant,
)

/** Fokus-Muskelgruppen eines Plans (bekommen mehr Wochenvolumen). */
@Entity(
    tableName = "program_focus",
    primaryKeys = ["programId", "muscle"],
    foreignKeys = [
        ForeignKey(ProgramEntity::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE),
    ],
)
@Serializable data class ProgramFocusEntity(
    val programId: Long,
    val muscle: Muscle,
)

@Entity(
    tableName = "program_week",
    foreignKeys = [
        ForeignKey(ProgramEntity::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["programId", "weekIndex"], unique = true)],
)
@Serializable data class ProgramWeekEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val weekIndex: Int,
    val isDeload: Boolean = false,
    val notes: String = "",
)

@Entity(
    tableName = "program_day",
    foreignKeys = [
        ForeignKey(ProgramWeekEntity::class, ["id"], ["weekId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["weekId", "dayIndex"], unique = true)],
)
@Serializable data class ProgramDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weekId: Long,
    val dayIndex: Int,
    val name: String,
)

@Entity(
    tableName = "planned_exercise",
    foreignKeys = [
        ForeignKey(ProgramDayEntity::class, ["id"], ["dayId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("dayId"), Index("exerciseId")],
)
@Serializable data class PlannedExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val exerciseId: Long,
    val position: Int,
    /** Gleiche Gruppe = Supersatz. Null = kein Supersatz. */
    val supersetGroup: Int? = null,
    val progressionRule: ProgressionRule = ProgressionRule.DOUBLE_PROGRESSION,
    val restSeconds: Int = 120,
    val notes: String = "",
    /** Zieldauer einer Cardioübung. Sie hat keine geplanten Sätze. */
    val cardioMinutes: Int? = null,
)

@Entity(
    tableName = "planned_set",
    foreignKeys = [
        ForeignKey(PlannedExerciseEntity::class, ["id"], ["plannedExerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("plannedExerciseId")],
)
@Serializable data class PlannedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plannedExerciseId: Long,
    val position: Int,
    val setType: SetType = SetType.WORKING,
    val repsMin: Int,
    val repsMax: Int,
    /** Ziel-RIR 0..6 (6 = 6+). */
    val targetRir: Int? = null,
    val targetWeightKg: Double? = null,
    /** Alternativ prozentual vom geschätzten 1RM (0.0..1.0), für Grundübungen. */
    val percentOf1Rm: Double? = null,
)

data class PlannedExerciseWithSets(
    @Embedded val plannedExercise: PlannedExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id")
    val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "plannedExerciseId")
    val sets: List<PlannedSetEntity>,
    @Relation(parentColumn = "exerciseId", entityColumn = "exerciseId")
    val muscles: List<ExerciseMuscleEntity> = emptyList(),
) {
    val primary: List<Muscle> get() = muscles.filter { it.role == MuscleRole.PRIMARY }.map { it.muscle }
}

data class ProgramDayWithExercises(
    @Embedded val day: ProgramDayEntity,
    @Relation(entity = PlannedExerciseEntity::class, parentColumn = "id", entityColumn = "dayId")
    val exercises: List<PlannedExerciseWithSets>,
)

data class ProgramWeekWithDays(
    @Embedded val week: ProgramWeekEntity,
    @Relation(entity = ProgramDayEntity::class, parentColumn = "id", entityColumn = "weekId")
    val days: List<ProgramDayWithExercises>,
)

data class ProgramFull(
    @Embedded val program: ProgramEntity,
    @Relation(parentColumn = "id", entityColumn = "programId")
    val focus: List<ProgramFocusEntity>,
    @Relation(entity = ProgramWeekEntity::class, parentColumn = "id", entityColumn = "programId")
    val weeks: List<ProgramWeekWithDays>,
)
