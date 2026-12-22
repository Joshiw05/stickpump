package de.gymtracker.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.gymtracker.data.body.BodyAnalysisStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.dao.BodyMetricDao
import de.gymtracker.data.db.dao.ExerciseDao
import de.gymtracker.data.db.dao.NutritionDao
import de.gymtracker.data.db.dao.ProgramDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.io.WorkoutCsvRepository
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.seed.ExerciseSeeder
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import javax.inject.Singleton

/** Die Klassen aus `:shared` kennen Hilt nicht (iOS), deshalb werden sie hier gebaut. */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun settings(@ApplicationContext c: Context): SettingsStore = SettingsStore(c)
    @Provides @Singleton fun onboarding(@ApplicationContext c: Context): OnboardingStore = OnboardingStore(c)
    @Provides @Singleton fun weekdays(@ApplicationContext c: Context): WeekdayStore = WeekdayStore(c)
    @Provides @Singleton fun profile(@ApplicationContext c: Context): ProfileStore = ProfileStore(c)
    @Provides @Singleton fun bodyAnalysis(@ApplicationContext c: Context): BodyAnalysisStore = BodyAnalysisStore(c)
    @Provides @Singleton fun machines(@ApplicationContext c: Context): MachineCatalog = MachineCatalog(c)

    @Provides @Singleton
    fun seeder(@ApplicationContext c: Context, db: GymDatabase, machines: MachineCatalog): ExerciseSeeder = ExerciseSeeder(c, db, machines)

    @Provides @Singleton
    fun stats(@ApplicationContext c: Context, db: GymDatabase, profile: ProfileStore, settings: SettingsStore): StatsRepository =
        StatsRepository(db, profile, settings, c)

    @Provides @Singleton fun exercises(dao: ExerciseDao) = ExerciseRepository(dao)
    @Provides @Singleton fun gyms(db: GymDatabase) = GymRepository(db)
    @Provides @Singleton fun programs(db: GymDatabase) = ProgramRepository(db)
    @Provides @Singleton fun progression(db: GymDatabase) = ProgressionService(db)
    @Provides @Singleton fun csv(db: GymDatabase) = WorkoutCsvRepository(db)

    @Provides @Singleton
    fun workouts(db: GymDatabase, dao: SessionDao, programs: ProgramDao, progression: ProgressionService) =
        WorkoutRepository(db, dao, programs, progression)

    @Provides @Singleton fun foods(foods: FoodDatabase, dao: NutritionDao) = FoodRepository(foods, dao)

    @Provides @Singleton
    fun nutrition(dao: NutritionDao, body: BodyMetricDao, sessions: SessionDao, profile: ProfileStore) =
        NutritionRepository(dao, body, sessions, profile)
}
