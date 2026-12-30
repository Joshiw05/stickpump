package de.gymtracker.data.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.dao.ExerciseDao
import de.gymtracker.data.db.dao.GymProfileDao
import de.gymtracker.data.db.dao.NutritionDao
import de.gymtracker.data.db.dao.ProgramDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.GymProfileEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.data.db.entity.MachineStackEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.PlannedSetEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramFocusEntity
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.MealTemplateEntity
import de.gymtracker.data.db.entity.MealTemplateItemEntity
import de.gymtracker.data.db.entity.SessionVitalsEntity
import de.gymtracker.data.db.entity.WorkoutSessionEntity

/**
 * Zentrale Datenbank. Schema wird nach shared/schemas exportiert.
 * Jede Schemaänderung: Version erhöhen und Migration (oder AutoMigration) ergänzen.
 */
@Database(
    entities = [
        ExerciseEntity::class,
        ExerciseMuscleEntity::class,
        GymProfileEntity::class,
        MachineStackEntity::class,
        ProgramEntity::class,
        ProgramFocusEntity::class,
        ProgramWeekEntity::class,
        ProgramDayEntity::class,
        PlannedExerciseEntity::class,
        PlannedSetEntity::class,
        WorkoutSessionEntity::class,
        SessionExerciseEntity::class,
        LoggedSetEntity::class,
        CardioLogEntity::class,
        BodyMetricEntity::class,
        FoodEntryEntity::class,
        CustomFoodEntity::class,
        CalorieTargetEntity::class,
        SessionVitalsEntity::class,
        MealTemplateEntity::class,
        MealTemplateItemEntity::class,
        de.gymtracker.data.db.entity.TrashEntity::class,
    ],
    version = GymDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
@ConstructedBy(GymDatabaseConstructor::class)
abstract class GymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun gymProfileDao(): GymProfileDao
    abstract fun programDao(): ProgramDao
    abstract fun sessionDao(): SessionDao
    abstract fun bodyMetricDao(): BodyMetricDao
    abstract fun nutritionDao(): NutritionDao
    abstract fun trashDao(): de.gymtracker.data.db.dao.TrashDao

    companion object {
        const val NAME = "gymtracker.db"
        const val VERSION = 12
    }
}

/** Room erzeugt die `actual`-Objekte je Plattform. */
@Suppress("KotlinNoActualForExpect")
expect object GymDatabaseConstructor : RoomDatabaseConstructor<GymDatabase> {
    override fun initialize(): GymDatabase
}
