package de.gymtracker.data.nutrition

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.gymtracker.data.bundledPath
import de.gymtracker.data.db.supportDirectory
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey

/**
 * Kopiert die mitgelieferte Datenbank beim ersten Start aus dem App-Paket, weil Room eine beschreibbare Datei braucht.
 * Der Dateiname enthält die Version, alte Kopien werden gelöscht. Die Kopie gehört nicht in die iCloud-Sicherung.
 */
@OptIn(ExperimentalForeignApi::class)
fun openFoodDatabase(source: String = bundledPath("foods.db"), directory: String = supportDirectory()): FoodDatabase {
    val files = NSFileManager.defaultManager
    val file = "foods-v${FoodDatabase.VERSION}.db"
    val path = "$directory/$file"
    if (!files.fileExistsAtPath(path)) {
        files.contentsOfDirectoryAtPath(directory, null).orEmpty().filterIsInstance<String>().filter { it.startsWith("foods-v") }
            .forEach { files.removeItemAtPath("$directory/$it", null) }
        // Erst kopieren, dann umbenennen: Ein Abbruch hinterlässt so keine halbe Datenbank.
        val partial = "$directory/foods-v.part"
        check(files.copyItemAtPath(source, partial, null) && files.moveItemAtPath(partial, path, null)) {
            "Die Lebensmitteldatenbank konnte nicht angelegt werden."
        }
        NSURL.fileURLWithPath(path).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    }
    return Room.databaseBuilder<FoodDatabase>(path)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
