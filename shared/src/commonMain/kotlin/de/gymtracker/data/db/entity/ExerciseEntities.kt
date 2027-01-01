package de.gymtracker.data.db.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.ForceType
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole

/**
 * Übung. `externalId` verweist auf die Seed-Quelle (z. B. free-exercise-db),
 * damit ein erneuter Import Duplikate vermeidet. Eigene Übungen haben `isCustom = true`.
 */
@Entity(
    tableName = "exercise",
    indices = [Index(value = ["externalId"], unique = true), Index("name")],
)
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val externalId: String? = null,
    val name: String,
    /** Englischer Originalname der Seed-Quelle (Suche auf Englisch, Zuordnung der Animationen). Leer bei eigenen Übungen. */
    @androidx.room.ColumnInfo(defaultValue = "")
    val nameEn: String = "",
    val equipment: Equipment,
    val category: ExerciseCategory = ExerciseCategory.STRENGTH,
    val mechanic: Mechanic? = null,
    val force: ForceType? = null,
    val instructions: String = "",
    /** Relative Bildpfade (Assets) oder Content-URIs. */
    val imagePaths: List<String> = emptyList(),
    /** Eigener Demo-Video-Link (https) oder lokale Content-URI. */
    val videoUri: String? = null,
    val notes: String = "",
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
)

/** Zuordnung Übung zu Muskel mit Rolle (primär/sekundär). */
@Entity(
    tableName = "exercise_muscle",
    primaryKeys = ["exerciseId", "muscle"],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("muscle")],
)
data class ExerciseMuscleEntity(
    val exerciseId: Long,
    val muscle: Muscle,
    val role: MuscleRole,
)

data class ExerciseWithMuscles(
    @Embedded val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "exerciseId")
    val muscles: List<ExerciseMuscleEntity>,
) {
    val primary: List<Muscle> get() = exercise.trained(muscles, MuscleRole.PRIMARY)
    val secondary: List<Muscle> get() = exercise.trained(muscles, MuscleRole.SECONDARY)
}

/** Muskeln einer Übung. Cardio hat keine, auch wenn die Übungsdaten (oder eine ältere Sicherung) welche nennen. */
fun ExerciseEntity.trained(muscles: List<ExerciseMuscleEntity>, role: MuscleRole): List<Muscle> =
    if (category == ExerciseCategory.CARDIO) emptyList() else muscles.filter { it.role == role }.map { it.muscle }

/** Name für die Einordnung nach Schlüsselwörtern (englisch, falls vorhanden). */
val ExerciseEntity.matchName: String get() = nameEn.ifBlank { name }
