package de.gymtracker.data.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** Öffnet die Datenbank im Ordner "Application Support" der App. Gleiches Schema und gleiche Migrationen wie unter Android. */
@OptIn(ExperimentalForeignApi::class)
fun openGymDatabase(): GymDatabase {
    val dir = checkNotNull(
        NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, create = true, error = null)?.path,
    ) { "Application Support ist nicht verfügbar." }
    return Room.databaseBuilder<GymDatabase>("$dir/${GymDatabase.NAME}")
        .addMigrations(*ALL_MIGRATIONS)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
