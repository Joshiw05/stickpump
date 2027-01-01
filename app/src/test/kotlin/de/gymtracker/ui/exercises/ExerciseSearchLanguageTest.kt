package de.gymtracker.ui.exercises

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.data.assetSource
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.machines.MachineCatalog
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import de.gymtracker.data.seed.ExerciseSeeder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Deutsche und englische Begriffe finden dieselben Übungen, in beiden App-Sprachen. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExerciseSearchLanguageTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val before = AppLocale.language

    @After
    fun tearDown() {
        AppLocale.language = before
        Dispatchers.resetMain()
    }

    @Test
    fun germanApp() = check(AppLanguage.DE)

    @Test
    fun englishApp() = check(AppLanguage.EN)

    private fun check(language: AppLanguage) = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        AppLocale.language = language
        val db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).allowMainThreadQueries().build()
        ExerciseSeeder(context, db, MachineCatalog(context)).seed()
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), GymRepository(db), MachineCatalog(context)).also(viewModels::add)
        val gym80 = db.exerciseDao().search("", emptyList()).first().single { it.exercise.externalId?.contains("3025-butterfly-reverse") == true }.exercise.id

        for (query in listOf("reverse butterfly", "butterfly reverse", "reverse pec fly", "reverse butt")) {
            vm.query.value = query
            val found = vm.exercises.first { list -> list.any { it.exercise.id == gym80 } }
            assertTrue(found.size < 40, "$query: ${found.size}")
        }
        for (query in listOf("bankdrücken", "bench press", "kniebeuge", "squat", "beinpresse", "leg press")) {
            vm.query.value = query
            assertTrue(vm.exercises.first { it.isNotEmpty() }.isNotEmpty(), query)
        }
        // Jeder Übungstyp steht genau einmal da, und ein Treffer bringt den ganzen Typ mit.
        vm.query.value = "latzug"
        assertEquals(1, vm.groups.first { l -> l.any { it.key == "lat_pulldown" } }.count { it.key == "lat_pulldown" })
        vm.query.value = "4116"
        val lat = vm.groups.first { l -> l.singleOrNull()?.matched?.size == 1 }.single()
        assertTrue(lat.devices > 5 && "4116" in lat.preselected.first.title, lat.preselected.first.title)
        vm.query.value = ""
        val all = vm.groups.first { it.size > 100 }
        assertEquals(emptyMap(), all.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 })
        viewModels.close()
        db.close()
    }
}
