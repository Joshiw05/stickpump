package de.gymtracker.data.db

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** Der Ordner "Application Support" der App. */
@OptIn(ExperimentalForeignApi::class)
internal fun supportDirectory(): String = checkNotNull(
    NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, create = true, error = null)?.path,
) { "Application Support ist nicht verfügbar." }

internal fun gymDatabasePath(): String = "${supportDirectory()}/${GymDatabase.NAME}"

/** Öffnet die Datenbank. Gleiches Schema und gleiche Migrationen wie unter Android. */
fun openGymDatabase(path: String = gymDatabasePath()): GymDatabase =
    Room.databaseBuilder<GymDatabase>(path)
        .addMigrations(*ALL_MIGRATIONS)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
