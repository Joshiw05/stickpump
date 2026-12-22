package de.gymtracker

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.InitializerViewModelFactoryBuilder
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.gymtracker.data.AssetSource
import de.gymtracker.data.Haptics
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.body.BodyAnalysisStore
import de.gymtracker.data.db.GymDatabase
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
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.body.BodyAnalysisViewModel
import de.gymtracker.ui.body.BodyDataViewModel
import de.gymtracker.ui.calendar.CalendarViewModel
import de.gymtracker.ui.exercises.ExerciseBrowserViewModel
import de.gymtracker.ui.exercises.ExerciseDetailViewModel
import de.gymtracker.ui.exercises.ExerciseEditViewModel
import de.gymtracker.ui.exercises.ExercisesViewModel
import de.gymtracker.ui.nutrition.AppPartsViewModel
import de.gymtracker.ui.nutrition.CoachViewModel
import de.gymtracker.ui.nutrition.FoodAddViewModel
import de.gymtracker.ui.nutrition.NutritionSetupViewModel
import de.gymtracker.ui.nutrition.TodayViewModel
import de.gymtracker.ui.onboarding.OnboardingViewModel
import de.gymtracker.ui.plans.GeneratorViewModel
import de.gymtracker.ui.plans.PlanDisplayViewModel
import de.gymtracker.ui.plans.PlansViewModel
import de.gymtracker.ui.plans.ProgramBuilderViewModel
import de.gymtracker.ui.progress.ProgressViewModel
import de.gymtracker.ui.settings.GymEditViewModel
import de.gymtracker.ui.settings.GymsViewModel
import de.gymtracker.ui.settings.SettingsViewModel
import de.gymtracker.ui.training.DashboardViewModel
import de.gymtracker.ui.training.MotionLookupViewModel
import de.gymtracker.ui.training.PlateCalcViewModel
import de.gymtracker.ui.training.SessionDetailViewModel
import de.gymtracker.ui.training.SessionEditViewModel
import de.gymtracker.ui.training.TrainingViewModel
import de.gymtracker.ui.training.WorkoutViewModel

/**
 * Baut alle gemeinsamen Klassen der App, jede höchstens einmal und erst bei Bedarf.
 * Android und iOS ergänzen, was nur sie haben (Datenbankdatei, Haptik, Benachrichtigung, eigene Bildschirme).
 */
abstract class AppGraph {
    abstract val db: GymDatabase
    protected abstract val foodDb: FoodDatabase
    abstract val assets: AssetSource
    abstract val haptics: Haptics
    abstract val restNotifier: RestNotifier
    abstract val platform: PlatformUi
    /** Null, solange die Plattform noch keine Sicherung kann. */
    abstract val backup: BackupService?
    abstract fun prefs(name: String): KeyValueStore

    val settings by lazy { SettingsStore(prefs(SettingsStore.PREFS)) }
    val onboarding by lazy { OnboardingStore(prefs(OnboardingStore.PREFS)) }
    val weekdays by lazy { WeekdayStore(prefs(WeekdayStore.PREFS)) }
    val profile by lazy { ProfileStore(prefs(ProfileStore.PREFS)) }
    val bodyAnalysis by lazy { BodyAnalysisStore(prefs(BodyAnalysisStore.PREFS)) }

    val machines by lazy { MachineCatalog(assets) }
    val seeder by lazy { ExerciseSeeder(assets, prefs(ExerciseSeeder.PREFS), db, machines) }
    val exercises by lazy { ExerciseRepository(db.exerciseDao()) }
    val gyms by lazy { GymRepository(db) }
    val programs by lazy { ProgramRepository(db) }
    val progression by lazy { ProgressionService(db) }
    val workouts by lazy { WorkoutRepository(db, db.sessionDao(), db.programDao(), progression) }
    val csv by lazy { WorkoutCsvRepository(db) }
    val stats by lazy { StatsRepository(db, profile, settings, assets) }
    val foods by lazy { FoodRepository(foodDb, db.nutritionDao()) }
    val nutrition by lazy { NutritionRepository(db.nutritionDao(), db.bodyMetricDao(), db.sessionDao(), profile) }

    val viewModels by lazy { viewModelFactory { registerViewModels(); registerPlatformViewModels() } }

    protected open fun InitializerViewModelFactoryBuilder.registerPlatformViewModels() = Unit

    private fun InitializerViewModelFactoryBuilder.registerViewModels() {
        initializer { AppPartsViewModel(nutrition, settings, db.sessionDao()) }
        initializer { OnboardingViewModel(onboarding, programs, profile, settings) }
        initializer { SettingsViewModel(settings, backup, csv, nutrition) }
        initializer { GymsViewModel(gyms) }
        initializer { GymEditViewModel(createSavedStateHandle(), gyms) }

        initializer { TrainingViewModel(workouts, programs, gyms, weekdays) }
        initializer { DashboardViewModel(profile, db.bodyMetricDao()) }
        initializer { WorkoutViewModel(workouts, haptics, progression, restNotifier, settings, exercises, machines) }
        initializer { MotionLookupViewModel(machines) }
        initializer { PlateCalcViewModel(gyms) }
        initializer { SessionDetailViewModel(createSavedStateHandle(), workouts, machines, settings) }
        initializer { SessionEditViewModel(createSavedStateHandle(), workouts) }
        initializer { CalendarViewModel(workouts) }

        initializer { ExercisesViewModel(exercises, gyms, machines, createSavedStateHandle()) }
        initializer { ExerciseBrowserViewModel(exercises) }
        initializer { ExerciseDetailViewModel(createSavedStateHandle(), exercises, gyms, machines, workouts) }
        initializer { ExerciseEditViewModel(createSavedStateHandle(), exercises) }

        initializer { PlansViewModel(programs) }
        initializer { ProgramBuilderViewModel(createSavedStateHandle(), programs, weekdays) }
        initializer { PlanDisplayViewModel(machines, settings) }
        initializer { GeneratorViewModel(programs, gyms) }

        initializer { ProgressViewModel(stats, workouts) }
        initializer { BodyDataViewModel(db.bodyMetricDao(), profile) }
        initializer { de.gymtracker.ui.progress.BodyDataViewModel(db.bodyMetricDao()) }
        initializer { BodyAnalysisViewModel(db.bodyMetricDao(), db.sessionDao(), bodyAnalysis) }

        initializer { TodayViewModel(nutrition) }
        initializer { CoachViewModel(nutrition) }
        initializer { NutritionSetupViewModel(nutrition) }
        initializer { FoodAddViewModel(createSavedStateHandle(), foods, nutrition) }
    }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph fehlt") }
