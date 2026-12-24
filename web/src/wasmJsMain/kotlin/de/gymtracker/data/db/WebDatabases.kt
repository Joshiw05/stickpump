package de.gymtracker.data.db

import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.stickpump
import kotlinx.coroutines.Dispatchers

/** Kopie einer Sicherung, die gerade geprüft und umgestellt wird (siehe `db-worker.js`). */
internal const val STAGED_DB = "staged.db"

private val driver by lazy { WebWorkerSQLiteDriver(stickpump.worker) }

/** Der Speicher im Browser kennt kein WAL, damit entfällt auch die zweite Verbindung zum Lesen. */
private fun <T : RoomDatabase> RoomDatabase.Builder<T>.forBrowser(): T =
    setDriver(driver).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).setQueryCoroutineContext(Dispatchers.Default).build()

/** Öffnet die Datenbank. Gleiches Schema und gleiche Migrationen wie unter Android und iOS. */
internal fun openGymDatabase(name: String = GymDatabase.NAME): GymDatabase =
    Room.databaseBuilder<GymDatabase>(name).addMigrations(*ALL_MIGRATIONS).forBrowser()

/** Der Worker lädt die Lebensmittel beim ersten Öffnen und behält sie auf dem Gerät. */
internal fun openFoodDatabase(): FoodDatabase =
    Room.databaseBuilder<FoodDatabase>("foods-v${FoodDatabase.VERSION}.db").forBrowser()

actual suspend fun <R> RoomDatabase.withTransaction(block: suspend () -> R): R =
    useWriterConnection { it.immediateTransaction { block() } }
