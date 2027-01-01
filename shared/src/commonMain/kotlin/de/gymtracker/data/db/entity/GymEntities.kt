package de.gymtracker.data.db.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.gymtracker.core.model.Equipment

/**
 * Gym-Profil mit verfügbarem Equipment und Gewichtsabstufungen.
 * Alle Gewichte in kg.
 */
@Entity(tableName = "gym_profile")
data class GymProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val equipment: Set<Equipment>,
    val isDefault: Boolean = false,
    val barWeightKg: Double = 20.0,
    val ezBarWeightKg: Double = 10.0,
    /** Verfügbare Scheiben je Größe (eine Größe pro Eintrag, Paare werden angenommen). */
    val platesKg: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25),
    val dumbbellMinKg: Double = 2.0,
    val dumbbellMaxKg: Double = 50.0,
    val dumbbellStepKg: Double = 2.0,
    val cableStepKg: Double = 2.5,
    /** `externalId` der vorhandenen Geräte; null = alle (auch künftige). Siehe `hasMachine`. */
    val machines: List<String>? = null,
)

/**
 * Gewichtsstapel einer Maschine im Profil. Optional an eine Übung gebunden.
 * `addOnWeightsKg` sind kleine Zusatzgewichte (z. B. 1.25 Magnet-Plate).
 */
@Entity(
    tableName = "machine_stack",
    foreignKeys = [
        ForeignKey(
            entity = GymProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["gymProfileId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("gymProfileId"), Index("exerciseId")],
)
data class MachineStackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gymProfileId: Long,
    val exerciseId: Long? = null,
    val name: String,
    val minKg: Double,
    val maxKg: Double,
    val stepKg: Double,
    val addOnWeightsKg: List<Double> = emptyList(),
)

data class GymProfileWithStacks(
    @Embedded val profile: GymProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "gymProfileId")
    val stacks: List<MachineStackEntity>,
)
