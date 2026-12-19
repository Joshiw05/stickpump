package de.gymtracker.data.backup

import android.content.Context
import android.content.Intent
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Startet die Start-Activity neu und beendet den alten Prozess, damit die Datenbank frisch geöffnet wird. */
@Singleton
class AndroidProcessRestarter @Inject constructor(@ApplicationContext private val context: Context) : ProcessRestarter {
    override fun restart() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupModule {
    @Binds abstract fun restarter(impl: AndroidProcessRestarter): ProcessRestarter
}
