@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker

import androidx.compose.runtime.Composable
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.backup.BackupInterval
import de.gymtracker.data.Haptics
import de.gymtracker.data.LocalStorageStore
import de.gymtracker.data.RestNotifier
import de.gymtracker.data.backup.AutoBackupStore
import de.gymtracker.data.backup.BackupFolder
import de.gymtracker.data.backup.BackupScheduler
import de.gymtracker.data.backup.BackupService
import de.gymtracker.data.backup.NoBackupFolder
import de.gymtracker.data.backup.NoBackupScheduler
import de.gymtracker.data.backup.WebBackup
import de.gymtracker.data.bundledAssets
import de.gymtracker.data.db.openFoodDatabase
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.data.health.ShortcutHealthGateway
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.data.nutrition.HttpReply
import de.gymtracker.data.nutrition.JsonPoster
import de.gymtracker.data.nutrition.NetworkException
import de.gymtracker.data.update.Updater
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.await
import de.gymtracker.ui.AppInstall
import de.gymtracker.ui.AppUpdate
import de.gymtracker.ui.SYSTEM_TIMER_SHORTCUT
import de.gymtracker.ui.InstallWay
import de.gymtracker.ui.PlatformUi
import de.gymtracker.ui.settings.AutoBackupViewModel
import de.gymtracker.ui.settings.HEALTH_SHORTCUT
import de.gymtracker.ui.training.WorkoutBanner
import kotlin.time.Clock
import kotlin.time.Instant

/** Ergänzt [AppGraph] um die Browser-Teile. */
internal class WebGraph : AppGraph() {
    override val db by lazy { openGymDatabase() }
    override val foodDb by lazy { openFoodDatabase() }
    override val assets = bundledAssets()
    override val haptics = Haptics { stickpump.restFinished() }
    override val restNotifier: RestNotifier = WebRestNotifier
    override val backup: BackupService by lazy {
        WebBackup(db, settings, ::prefs, platform.appVersion, onSaved = { backupStore.recordSuccess(Clock.System.now().toEpochMilliseconds()) })
    }
    override val backupScheduler: BackupScheduler = NoBackupScheduler
    override fun backupFolder(uri: String): BackupFolder = NoBackupFolder
    override val backupReminder: AutoBackupStore? by lazy {
        if (stickpump.demo) return@lazy null
        // Jede Sicherung braucht hier einen Handgriff, täglich wäre lästig.
        if (!prefs(AutoBackupStore.PREFS).contains("interval")) backupStore.setInterval(BackupInterval.WEEKLY)
        backupStore
    }
    override val healthGateway by lazy { ShortcutHealthGateway(prefs("health_shortcut")) }
    override fun prefs(name: String) = LocalStorageStore(name)
    override val platform: PlatformUi = WebUi
}

internal object WebUi : PlatformUi {
    override val appVersion = APP_VERSION.substringBefore('-')
    override val healthService get() = "Apple Health"
    override val healthRevokePath = ""
    override val healthMissingHint get() = tr("Apple gibt Web-Apps keinen Zugriff.", "Apple gives web apps no access.")
    override val folderExamples = "iCloud Drive"
    override val hasUpdater get() = false
    override val updater: Updater = NoUpdater
    override val isDemo get() = stickpump.demo
    override val appInstall: AppInstall? = if (stickpump.demo) null else WebInstall
    override val appUpdate: AppUpdate? = if (stickpump.demo) null else WebUpdate
    override val hasSystemTimer get() = stickpump.isIphone()
    override fun startSystemTimer(seconds: Int) = stickpump.runShortcut(SYSTEM_TIMER_SHORTCUT, seconds.toString())
    override suspend fun storageProtected(): Boolean? = runCatching { stickpump.persist().await<JsBoolean>().toBoolean() }.getOrNull()
    override val poster: JsonPoster = WebPoster
    override val canScan get() = !stickpump.demo && stickpump.hasCamera()
    override val hasHealth get() = false
    override val hasHealthShortcut get() = stickpump.isIphone()
    override fun runHealthShortcut() = stickpump.runShortcut(HEALTH_SHORTCUT, "")
    override fun copyText(text: String) = stickpump.copyText(text)
    override fun readClipboard(onText: (String) -> Unit) = stickpump.readClipboard(
        tr("Hier einfügen (lange tippen, „Einsetzen“).", "Paste here (long press, “Paste”)."), tr("Übernehmen", "Apply"), tr("Abbrechen", "Cancel"),
    ) { onText(it) }
    override val hasBackupFolder get() = false

    @Composable override fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) =
        de.gymtracker.ui.nutrition.BarcodeCamera(active, onCode, denied)

    @Composable override fun rememberHealthPermissions(onResult: (Set<String>) -> Unit): (Set<String>) -> Unit = {}
    @Composable override fun rememberDriveConnect(viewModel: AutoBackupViewModel): ((forRestore: Boolean) -> Unit)? = null
}

/**
 * Der Browser hält Timer an, sobald die App in den Hintergrund geht. Ohne Server bleibt nur eine feste Mitteilung für den Sperrbildschirm
 * (Übung und nächster Satz, ein Tipp öffnet die App): kein Countdown, kein Signal am Pausenende.
 */
private object WebRestNotifier : RestNotifier {
    override fun show(banner: WorkoutBanner) = stickpump.workoutNotice(banner.title, banner.text)
    override fun stop() = stickpump.closeWorkoutNotice()
}

private object WebInstall : AppInstall {
    private val prefs = LocalStorageStore("webinstall")
    private fun current() = stickpump.installWay()?.let(InstallWay::valueOf)
    override val way = MutableStateFlow(current())
    override val hintDismissed = MutableStateFlow(prefs.getBoolean("dismissed", false))

    init { stickpump.onInstallChange { way.value = current() } }

    override fun dismissHint() {
        prefs.edit { putBoolean("dismissed", true) }
        hintDismissed.value = true
    }

    override fun install() = stickpump.install()
}

private object WebUpdate : AppUpdate {
    override val ready = MutableStateFlow(stickpump.updateReady())

    init { stickpump.onUpdateReady { ready.value = true } }

    override fun apply() = stickpump.applyUpdate()
}

private object WebPoster : JsonPoster {
    override suspend fun post(url: String, body: String): HttpReply {
        val reply = stickpump.postJson(url, body).await<JsString?>()?.toString() ?: throw NetworkException()
        return HttpReply(code = reply.substringBefore('\n').toInt(), body = reply.substringAfter('\n'))
    }
}

/** Neue Fassungen holt der Service Worker (`resources/sw.js`), `boot.js` wechselt beim nächsten Start um. */
private object NoUpdater : Updater() {
    override val suffix = ""
    override val installLabel = ""
    override val installHint = ""
    override suspend fun get(url: String) = error("Nicht genutzt")
    override suspend fun install(release: RemoteRelease, onProgress: (Float) -> Unit) = error("Nicht genutzt")
}
