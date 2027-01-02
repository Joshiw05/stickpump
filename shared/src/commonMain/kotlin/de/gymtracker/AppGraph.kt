package de.gymtracker

import de.gymtracker.core.i18n.tr
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.InitializerViewModelFactoryBuilder
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.gymtracker.data.AssetSource
import de.gymtracker.data.Haptics
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.LiveWorkout
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.backup.AutoBackupRunner
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.data.backup.BackupFolder
import de.gymtracker.data.backup.BackupScheduler
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.body.BodyAnalysisStore
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.health.HealthGateway
import de.gymtracker.data.health.HealthSettings
import de.gymtracker.data.health.StepsRepository
import de.gymtracker.data.health.HealthSyncRepository
import de.gymtracker.data.health.HealthWorkoutExporter
import de.gymtracker.data.io.WorkoutCsvRepository
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.MealPhotoStore
import de.gymtracker.data.nutrition.PackageSplitStore
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.seed.ExerciseSeeder
import de.gymtracker.data.settings.InstallStore
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.data.settings.SupportStore
import de.gymtracker.data.settings.WeekdayStore
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.data.stats.StatsRepository
import de.gymtracker.data.update.SigningStore
import de.gymtracker.data.watch.WatchSync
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
import de.gymtracker.ui.nutrition.MealPhotoViewModel
import de.gymtracker.ui.nutrition.NutritionSetupViewModel
import de.gymtracker.ui.nutrition.TodayViewModel
import de.gymtracker.ui.onboarding.OnboardingGateViewModel
import de.gymtracker.ui.onboarding.OnboardingViewModel
import de.gymtracker.ui.plans.GeneratorViewModel
import de.gymtracker.ui.plans.PlanDisplayViewModel
import de.gymtracker.ui.plans.PlansViewModel
import de.gymtracker.ui.plans.ProgramBuilderViewModel
import de.gymtracker.ui.progress.ProgressViewModel
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.settings.CustomFoodsViewModel
import de.gymtracker.ui.settings.GymEditViewModel
import de.gymtracker.ui.settings.GymsViewModel
import de.gymtracker.ui.settings.HealthViewModel
import de.gymtracker.ui.settings.SettingsViewModel
import de.gymtracker.ui.training.DashboardViewModel
import de.gymtracker.ui.training.MotionLookupViewModel
import de.gymtracker.ui.training.PlateCalcViewModel
import de.gymtracker.ui.training.SessionDetailViewModel
import de.gymtracker.ui.training.SessionEditViewModel
import de.gymtracker.ui.training.TrainingViewModel
import de.gymtracker.ui.training.WorkoutViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Baut alle gemeinsamen Klassen der App, jede höchstens einmal und erst bei Bedarf.
 * Android und iOS ergänzen, was nur sie haben (Datenbankdatei, Haptik, Benachrichtigung, Gesundheitsdienst, Zugriff auf den Sicherungsordner).
 */
abstract class AppGraph {
    abstract val db: GymDatabase
    protected abstract val foodDb: FoodDatabase
    abstract val assets: AssetSource
    abstract val haptics: Haptics
    abstract val restNotifier: RestNotifier
    abstract val platform: PlatformUi

    /** Ablauf der Signatur. Nur iOS nach Installation über AltStore, Android-Signaturen laufen nicht ab. */
    open val signing: SigningStore? = null
    abstract val backup: BackupService

    /** Erinnerung an die Sicherung von Hand. Nur dort, wo es keinen Sicherungsordner gibt. */
    open val backupReminder: AutoBackupStore? = null
    abstract val backupScheduler: BackupScheduler
    abstract val healthGateway: HealthGateway
    abstract fun prefs(name: String): KeyValueStore

    /** Zugriff auf den Sicherungsordner mit der gespeicherten Kennung. */
    protected abstract fun backupFolder(uri: String): BackupFolder

    /** Gibt die dauerhafte Erlaubnis für einen nicht mehr genutzten Ordner zurück. */
    protected open fun releaseFolder(uri: String) = Unit

    /** Siehe [InstallStore.freshInstall]. */
    protected open val freshInstall get() = false

    /** Löscht alle Daten. Nur nötig, wenn [freshInstall] wahr sein kann. */
    protected open suspend fun wipe() = Unit

    val settings by lazy { SettingsStore(prefs(SettingsStore.PREFS)) }
    val support by lazy { SupportStore(prefs(SupportStore.PREFS)) }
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
    private val liveWorkout = LiveWorkout()
    val watch by lazy {
        WatchSync(db, workouts, programs, gyms, weekdays, settings, liveWorkout, restNotifier, prefs(WatchSync.PREFS), platform.appVersion)
    }
    val csv by lazy { WorkoutCsvRepository(db) }
    val stats by lazy { StatsRepository(db, profile, settings, assets) }
    val foods by lazy { FoodRepository(foodDb, db.nutritionDao()) }
    val mealPhotoStore by lazy { MealPhotoStore(prefs(MealPhotoStore.PREFS)) }
    private val packageSplits by lazy { PackageSplitStore(prefs(PackageSplitStore.PREFS)) }
    val nutrition by lazy { NutritionRepository(db.nutritionDao(), db.bodyMetricDao(), db.sessionDao(), profile) }

    protected val backupStore by lazy { AutoBackupStore(prefs(AutoBackupStore.PREFS)) }
    protected val backupRunner by lazy { AutoBackupRunner(backupStore, folderOf = ::backupFolder) }
    private val install by lazy { InstallStore(prefs(InstallStore.PREFS), freshInstall, platform.appVersion) }

    private val healthSettings by lazy { HealthSettings(prefs(HealthSettings.PREFS)) }
    val healthSync by lazy { HealthSyncRepository(healthGateway, db.bodyMetricDao(), healthSettings, profile) }
    private val healthWorkouts by lazy { HealthWorkoutExporter(healthGateway, db.sessionDao(), healthSettings) }

    /** Einmal je Graph: Grunddaten anlegen und nach jedem beendeten Training sichern und an den Gesundheitsdienst melden. */
    fun start(scope: CoroutineScope) {
        // Erster Start: Seed-Übungen importieren (läuft im Hintergrund, die UI beobachtet die DB).
        scope.launch { seeder.seedIfNeeded() }
        // Ohne Gym-Profil gäbe es kein Standard-Equipment, daher beim Start eines anlegen.
        scope.launch { gyms.ensureDefault() }
        scope.launch {
            var wasRunning = false
            workouts.observeRunning().collect { running ->
                if (wasRunning && running == null) {
                    runCatching { backupScheduler.backupAfterWorkout() }
                    runCatching { healthWorkouts.exportPending() }
                }
                wasRunning = running != null
            }
        }
    }

    /**
     * Beim Öffnen der App: Messwerte holen, ausstehende Trainings schreiben, Sicherung planen. Der Gesundheitsdienst wird nur mit
     * schon erteilter Erlaubnis gefragt. Fehler bleiben still, der Status steht in den Einstellungen.
     */
    fun refresh(scope: CoroutineScope) {
        signing?.refresh()
        scope.launch { runCatching { healthSync.syncIfPermitted() } }
        scope.launch { runCatching { healthWorkouts.exportPending() } }
        scope.launch { runCatching { backupScheduler.onAppOpened() } }
    }

    val foodShare by lazy { de.gymtracker.data.nutrition.FoodShareClient(platform.poster, prefs(de.gymtracker.data.nutrition.FoodShareClient.PREFS)) }

    val viewModels by lazy { viewModelFactory { registerViewModels() } }

    private fun InitializerViewModelFactoryBuilder.registerViewModels() {
        initializer { AppPartsViewModel(nutrition, settings, db.sessionDao()) }
        initializer { OnboardingViewModel(onboarding, programs, profile, settings) }
        initializer { OnboardingGateViewModel(onboarding, install, db.sessionDao(), db.programDao(), db, ::wipe) }
        initializer { AutoBackupViewModel(backupStore, backupRunner, backupScheduler, backup, install, ::releaseFolder) }
        initializer { HealthViewModel(healthSync, healthSettings, profile, healthWorkouts, platform.healthService) }
        initializer { de.gymtracker.ui.settings.WhatsNewViewModel(install, platform.appVersion) }
        initializer { SettingsViewModel(settings, backup, csv, nutrition, foods) }
        initializer { de.gymtracker.ui.settings.TrashViewModel(db) }
        initializer { CustomFoodsViewModel(foods, foodShare, platform.appVersion) }
        initializer { de.gymtracker.ui.settings.SupportViewModel(support) }
        initializer { GymsViewModel(gyms) }
        initializer { GymEditViewModel(createSavedStateHandle(), gyms, exercises, machines) }

        initializer { TrainingViewModel(workouts, programs, gyms, weekdays) }
        initializer { DashboardViewModel(profile, db.bodyMetricDao(), StepsRepository(healthGateway) { healthSettings.stepsGoal.value }, stats) }
        initializer { de.gymtracker.ui.training.StepsGoalViewModel(healthSettings) }
        initializer { de.gymtracker.ui.training.StepsViewModel(StepsRepository(healthGateway) { healthSettings.stepsGoal.value }) }
        initializer { WorkoutViewModel(workouts, haptics, progression, restNotifier, settings, exercises, machines, liveWorkout) }
        initializer { MotionLookupViewModel(machines) }
        initializer { PlateCalcViewModel(gyms) }
        initializer { SessionDetailViewModel(createSavedStateHandle(), workouts, machines, settings) }
        initializer { SessionEditViewModel(createSavedStateHandle(), workouts) }
        initializer { CalendarViewModel(workouts) }

        initializer { ExercisesViewModel(exercises, gyms, machines, createSavedStateHandle(), workouts) }
        initializer { ExerciseBrowserViewModel(exercises, gyms, machines) }
        initializer { ExerciseDetailViewModel(createSavedStateHandle(), exercises, gyms, machines, workouts) }
        initializer { ExerciseEditViewModel(createSavedStateHandle(), exercises) }

        initializer { PlansViewModel(programs, weekdays) }
        initializer { ProgramBuilderViewModel(createSavedStateHandle(), programs, weekdays) }
        initializer { PlanDisplayViewModel(machines, settings) }
        initializer { GeneratorViewModel(programs, gyms) }

        initializer { ProgressViewModel(stats, workouts) }
        initializer { BodyDataViewModel(db.bodyMetricDao(), profile) }
        initializer { de.gymtracker.ui.progress.BodyDataViewModel(db.bodyMetricDao()) }
        initializer { de.gymtracker.ui.body.BodyCompositionViewModel(db.bodyMetricDao(), profile, healthSync) }
        initializer { BodyAnalysisViewModel(db.bodyMetricDao(), db.sessionDao(), bodyAnalysis) }

        initializer { TodayViewModel(nutrition) }
        initializer { CoachViewModel(nutrition) }
        initializer { NutritionSetupViewModel(nutrition) }
        initializer { FoodAddViewModel(createSavedStateHandle(), foods, nutrition, packageSplits) }
        initializer { MealPhotoViewModel(createSavedStateHandle(), checkNotNull(platform.mealPhotos), mealPhotoStore, foods, nutrition, assets) }
    }
}

val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error(tr("AppGraph fehlt", "AppGraph is missing")) }
