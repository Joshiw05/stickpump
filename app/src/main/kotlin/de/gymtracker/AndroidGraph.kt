package de.gymtracker

import de.gymtracker.core.i18n.tr
import android.content.Context
import android.content.Intent
import androidx.health.connect.client.HealthConnectClient
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.health.connect.client.PermissionController
import androidx.room.Room
import de.gymtracker.data.Haptics
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.assetSource
import de.gymtracker.data.backup.AndroidProcessRestarter
import de.gymtracker.data.backup.AutoBackupScheduler
import de.gymtracker.data.backup.AutoBackupWorkerFactory
import de.gymtracker.data.backup.BackupFolder
import de.gymtracker.data.backup.BackupManager
import de.gymtracker.data.backup.DRIVE_TARGET
import de.gymtracker.data.backup.DriveAuth
import de.gymtracker.data.backup.DriveBackupFolder
import de.gymtracker.data.backup.SafBackupFolder
import de.gymtracker.data.backup.StreamBackupFolder
import de.gymtracker.data.db.ALL_MIGRATIONS
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.health.HealthConnectClientGateway
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.open
import de.gymtracker.data.photo.AndroidMealPhotoReader
import de.gymtracker.data.settings.InstallStore
import de.gymtracker.data.update.UpdateManager
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.health.HEALTH_CONNECT
import de.gymtracker.ui.health.HEALTH_CONNECT_REVOKE
import de.gymtracker.ui.settings.AutoBackupViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Ergänzt [AppGraph] um alles, was unter Android anders arbeitet: Health Connect, WorkManager, Ordnerzugriff, Update. */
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
    override val backupScheduler by lazy { AutoBackupScheduler(context, backupStore, AutoBackupWorkerFactory { backupRunner }) }

    override fun backupFolder(uri: String): BackupFolder = StreamBackupFolder(
        if (uri == DRIVE_TARGET) DriveBackupFolder(drive, cacheDir = context.cacheDir) else SafBackupFolder(context, Uri.parse(uri)),
        exporter = { backup.export(it) },
        restorer = { backup.restore(it) },
    )

    override fun releaseFolder(uri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    override val healthGateway by lazy { HealthConnectClientGateway(context) }

    /** Erste Installation = letzte Aktualisierung. */
    override val freshInstall
        get() = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }
        }.getOrDefault(false)

    override suspend fun wipe() = withContext(Dispatchers.IO) {
        db.clearAllTables()
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty().map { it.name.removeSuffix(".xml") }
            .filter { it != InstallStore.PREFS }
            .forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    override val platform = object : PlatformUi {
        override val appVersion by lazy {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty().substringBefore('-')
        }
        override val healthService = HEALTH_CONNECT
        override val healthRevokePath = HEALTH_CONNECT_REVOKE
        override val healthMissingHint = tr("Du kannst es später aus dem Play Store installieren und in den Einstellungen verbinden.", "You can install it from the Play Store later and connect it in Settings.")
        override val folderExamples = tr("Google Drive, Nextcloud, OneDrive oder ein Syncthing-Ordner", "Google Drive, Nextcloud, OneDrive or a Syncthing folder")
        override val updater by lazy { UpdateManager(context) }
        override val poster: de.gymtracker.data.nutrition.JsonPoster = de.gymtracker.data.nutrition.AndroidJsonPoster

        // FEATURE_CAMERA heißt: Es gibt eine Kamera auf der Rückseite.
        override val canScan by lazy { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA) }

        override val mealPhotos by lazy { if (AndroidMealPhotoReader.supported) AndroidMealPhotoReader(context) else null }

        @Composable override fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) =
            de.gymtracker.ui.nutrition.BarcodeCamera(active, onCode, denied)

        override fun openHealthPermissions(): Boolean {
            val manage = Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS")
                .putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            val settings = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
            return listOf(manage, settings).any { i ->
                runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            }
        }

        @Composable
        override fun rememberHealthPermissions(onResult: (Set<String>) -> Unit): (Set<String>) -> Unit {
            val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract(), onResult)
            return remember(launcher) { { launcher.launch(it) } }
        }

        @Composable
        override fun rememberDriveConnect(viewModel: AutoBackupViewModel) = de.gymtracker.ui.settings.rememberDriveConnect(drive, viewModel)
    }
}
