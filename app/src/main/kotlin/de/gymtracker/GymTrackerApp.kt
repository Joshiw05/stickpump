package de.gymtracker

import android.app.Application
import androidx.work.Configuration
import de.gymtracker.data.settings.applyStartupLanguage
import de.gymtracker.data.watch.openOnWear
import de.gymtracker.data.watch.sendToWear
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GymTrackerApp : Application(), Configuration.Provider {

    val graph by lazy { AndroidGraph(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = graph.backupScheduler.workManagerConfiguration()

    override fun onCreate() {
        super.onCreate()
        applyStartupLanguage(this)
        graph.start(appScope)
        appScope.launch { runCatching { de.gymtracker.ui.common.VideoFiles.deleteUnused(this@GymTrackerApp, graph.db.exerciseDao().videoUris()) } }
        graph.refresh(appScope)
        appScope.launch { graph.watch.sendToWear(this@GymTrackerApp) }
        appScope.launch { graph.watch.openOnWear(this@GymTrackerApp) }
    }
}
