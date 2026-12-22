package de.gymtracker

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.InitializerViewModelFactoryBuilder
import androidx.lifecycle.viewmodel.initializer
import androidx.room.Room
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.assetSource
import de.gymtracker.data.backup.AndroidProcessRestarter
import de.gymtracker.data.backup.AutoBackupRunner
import de.gymtracker.data.backup.AutoBackupScheduler
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.data.backup.AutoBackupWorkerFactory
import de.gymtracker.data.backup.BackupManager
import de.gymtracker.data.backup.DriveAuth
import de.gymtracker.data.db.ALL_MIGRATIONS
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.health.HealthConnectClientGateway
import de.gymtracker.data.health.HealthSettings
import de.gymtracker.data.health.HealthSyncRepository
import de.gymtracker.data.health.HealthWorkoutExporter
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.open
import de.gymtracker.data.settings.InstallStore
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.onboarding.BackupPage
import de.gymtracker.ui.onboarding.HealthPage
import de.gymtracker.ui.onboarding.OnboardingGateViewModel
import de.gymtracker.ui.onboarding.OnboardingPage
import de.gymtracker.ui.onboarding.OnboardingViewModel
import de.gymtracker.ui.onboarding.RestorePage
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.settings.HealthConnectSection
import de.gymtracker.ui.settings.HealthConnectViewModel

/** Ergänzt [AppGraph] um alles, was es nur unter Android gibt: Health Connect, automatische Sicherung, Update. */
class AndroidGraph(private val context: Context) : AppGraph() {
    override val db by lazy {
        Room.databaseBuilder(context, GymDatabase::class.java, GymDatabase.NAME).addMigrations(*ALL_MIGRATIONS).build()
    }
    override val foodDb by lazy { FoodDatabase.open(context) }
    override val assets = context.assetSource()
    override val haptics = Haptics(context)
    override val restNotifier = RestNotifier(context)
    override fun prefs(name: String) = context.keyValueStore(name)

    override val backup by lazy { BackupManager(context, db, settings, AndroidProcessRestarter(context)) }
    private val drive by lazy { DriveAuth(context) }
    private val backupStore by lazy { AutoBackupStore(context) }
    private val backupRunner by lazy { AutoBackupRunner(backupStore, backup, drive, context) }
    val backupScheduler by lazy { AutoBackupScheduler(context, backupStore, AutoBackupWorkerFactory { backupRunner }) }

    private val healthGateway by lazy { HealthConnectClientGateway(context) }
    private val healthSettings by lazy { HealthSettings(context) }
    val healthSync by lazy { HealthSyncRepository(healthGateway, db.bodyMetricDao(), healthSettings, profile) }
    val healthWorkouts by lazy { HealthWorkoutExporter(healthGateway, db.sessionDao(), healthSettings) }

    private val install by lazy { InstallStore(context) }

    override fun InitializerViewModelFactoryBuilder.registerPlatformViewModels() {
        initializer { OnboardingGateViewModel(onboarding, install, db.sessionDao(), db.programDao(), db, context) }
        initializer { AutoBackupViewModel(backupStore, backupRunner, backupScheduler, backup, drive, install, context) }
        initializer { HealthConnectViewModel(healthSync, healthSettings, profile, healthWorkouts) }
    }

    override val platform = object : PlatformUi {
        override val appVersion by lazy {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty().substringBefore('-')
        }
        override val healthService = "Health Connect"
        override val hasAutoBackup = true

        // FEATURE_CAMERA heißt: Es gibt eine Kamera auf der Rückseite.
        override val canScan by lazy { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA) }
        override val hiddenOnboardingPages = emptySet<OnboardingPage>()

        @Composable override fun HealthSection() = HealthConnectSection()
        @Composable override fun AutoBackupSection() = de.gymtracker.ui.settings.AutoBackupSection()
        @Composable override fun UpdateSection() = de.gymtracker.ui.settings.UpdateSection(appVersion)
        @Composable override fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) =
            de.gymtracker.ui.nutrition.BarcodeCamera(active, onCode, denied)

        @Composable
        override fun OnboardingStep(page: OnboardingPage, viewModel: OnboardingViewModel) = when (page) {
            OnboardingPage.RESTORE -> RestorePage()
            OnboardingPage.HEALTH -> HealthPage(viewModel)
            OnboardingPage.BACKUP -> BackupPage()
            else -> Unit
        }
    }
}
