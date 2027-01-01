package de.gymtracker.ui.exercises

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.model.Equipment
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.data.repo.GymRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExercisesViewModelGymFilterTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private lateinit var db: GymDatabase

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<android.content.Context>(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        viewModels.close()
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun gymOnlyHidesExercisesWithoutAvailableEquipment() = runTest {
        val gyms = GymRepository(db)
        val gym = gyms.create("Home")
        gyms.update(gyms.get(gym)!!.profile.copy(equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)))
        db.exerciseDao().insert(ExerciseEntity(name = "Langhantel-Rudern", equipment = Equipment.BARBELL, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Kurzhantel-Rudern", equipment = Equipment.DUMBBELL, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Klimmzug", equipment = Equipment.BODYWEIGHT, isCustom = true))

        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), gyms, de.gymtracker.data.machines.MachineCatalog(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.exercises.collect {} }

        assertEquals(3, vm.exercises.first { it.size == 3 }.size)
        vm.gymOnly.value = true
        val filtered = vm.exercises.first { it.size == 2 }
        assertEquals(setOf("Kurzhantel-Rudern", "Klimmzug"), filtered.map { it.exercise.name }.toSet())
        vm.gymOnly.value = false
        assertEquals(3, vm.exercises.first { it.size == 3 }.size)
        collector.cancel()
    }

    @Test
    fun machinesTheGymDoesNotHaveAreHidden() = runTest {
        val gyms = GymRepository(db)
        val gym = gyms.create("Studio")
        val other = gyms.create("Anderes")
        val catalog = de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>())
        val (a, b) = catalog.seeds.map { it.machine.externalId }.take(2)
        suspend fun add(name: String, id: String?, equipment: Equipment = Equipment.MACHINE, custom: Boolean = false) =
            db.exerciseDao().insert(ExerciseEntity(name = name, externalId = id, equipment = equipment, isCustom = custom))
        for ((name, id) in listOf("Gerät A" to a, "Gerät B" to b)) db.exerciseDao().insertMuscles(
            listOf(de.gymtracker.data.db.entity.ExerciseMuscleEntity(add(name, id), de.gymtracker.core.model.Muscle.CHEST, de.gymtracker.core.model.MuscleRole.PRIMARY)),
        )
        add("Gerät B eng", de.gymtracker.core.catalog.VariantId.of(b, de.gymtracker.core.catalog.Grip(de.gymtracker.core.catalog.GripWidth.NARROW)))
        add("Eigenes Gerät", null, custom = true); add("Rudern", "Row", Equipment.BARBELL)
        val repo = ExerciseRepository(db.exerciseDao())
        val vm = ExercisesViewModel(repo, gyms, catalog).also(viewModels::add)
        val edit = de.gymtracker.ui.settings.GymEditViewModel(androidx.lifecycle.SavedStateHandle(mapOf("id" to gym)), gyms, repo, catalog).also(viewModels::add)
        val scope = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val jobs = listOf(scope.launch { vm.exercises.collect {} }, scope.launch { edit.machines.collect {} })

        // Zur Wahl stehen nur mitgelieferte Geräte, Griffvarianten gehören zum Gerät.
        assertEquals(setOf(a, b), edit.machines.first { it.isNotEmpty() }.flatMap { it.ids }.toSet())
        assertEquals(5, vm.exercises.first { it.size == 5 }.size)
        edit.setMachines(setOf(b), false).join()
        assertEquals(listOf(a), gyms.get(gym)!!.profile.machines)
        // Gilt ohne "Nur mein Gym"; Eigenes und Freies bleibt.
        assertEquals(setOf("Gerät A", "Eigenes Gerät", "Rudern"), vm.exercises.first { it.size == 3 }.map { it.exercise.name }.toSet())
        // Auch die Zahlen der Muskel-Übersicht.
        val browser = ExerciseBrowserViewModel(repo, gyms, catalog).also(viewModels::add)
        assertEquals(1, browser.counts.first { it.isNotEmpty() }[de.gymtracker.core.model.Muscle.CHEST])
        gyms.setDefault(other)
        assertEquals(5, vm.exercises.first { it.size == 5 }.size, "anderes Gym hat alle Geräte")
        edit.setMachines(setOf(b), true).join()
        assertEquals(null, gyms.get(gym)!!.profile.machines, "alle gewählt heißt: auch künftige")
        jobs.forEach { it.cancel() }
    }

    @Test
    fun barTypesAreGroupedAndMissingAttachmentsCanBeAdded() = runTest {
        val gyms = GymRepository(db)
        db.exerciseDao().insert(ExerciseEntity(name = "Bizepscurl mit Langhantel", equipment = Equipment.BARBELL, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Curl mit SZ-Stange", equipment = Equipment.EZ_BAR, isCustom = true))
        db.exerciseDao().insert(ExerciseEntity(name = "Bizepscurl liegend am Kabelzug mit SZ-Stange", equipment = Equipment.CABLE, isCustom = true))
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), gyms, de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>())).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.groups.collect {} }

        val groups = vm.groups.first { it.size == 2 }
        val free = groups.single { it.name == "Bizepscurl" }
        assertEquals(setOf("Langhantel", "SZ-Stange"), free.options.map { it.label }.toSet())
        val cable = groups.single { it.name == "Bizepscurl liegend am Kabelzug" }
        // Ein Eintrag; die Griffe sind Auswahl darunter und keine eigenen Ausführungen.
        val lying = cable.options.single()
        assertEquals(de.gymtracker.core.catalog.GripHandle.entries.filter { it.label in listOf("Gerade Stange", "SZ-Stange", "V-Griff", "Seil", "Einzelgriff") }, lying.axes.handles)
        assertEquals(emptyList(), vm.addableVariants(cable))

        db.exerciseDao().insert(ExerciseEntity(name = "Bizepscurl liegend am Kabelzug", equipment = Equipment.CABLE, externalId = "Lying_Cable_Curl"))
        val both = vm.groups.first { gs -> gs.any { it.key == cable.key && it.options.sumOf { o -> o.members.size } == 2 } }.single { it.key == cable.key }
        assertEquals(listOf(null, de.gymtracker.core.catalog.GripHandle.EZ_BAR), both.options.single().members.map { it.first.handle })
        collector.cancel()
    }

    @Test
    fun limbVariantsCanBeAddedForDumbbellCurl() = runTest {
        val repo = ExerciseRepository(db.exerciseDao())
        repo.save(ExerciseEntity(name = "Bizepscurl mit Kurzhanteln", equipment = Equipment.DUMBBELL), setOf(de.gymtracker.core.model.Muscle.BICEPS), emptySet())
        val vm = ExercisesViewModel(repo, GymRepository(db), de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>())).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.groups.collect {} }
        val g = vm.groups.first { it.isNotEmpty() }.single()
        val addable = vm.addableVariants(g)
        assertTrue(listOf("Einarmig", "Abwechselnd").all { it in addable }, addable.toString())
        // Beidarmig ist hier schon die normale Ausführung.
        assertTrue("Beidarmig" !in addable, addable.toString())
        val done = kotlinx.coroutines.CompletableDeferred<Long>()
        vm.addVariant(g, "Einarmig") { done.complete(it) }
        val id = done.await()
        val created = repo.get(id)!!
        assertEquals(Equipment.DUMBBELL, created.exercise.equipment)
        val motion = de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>()).motionFor(created.exercise, created.primary)
        assertEquals(de.gymtracker.core.machines.LimbMode.SINGLE, motion.limbMode)
        assertTrue("Einarmig" !in vm.addableVariants(vm.groups.first { gs -> gs.single().options.size == 2 }.single()))
        collector.cancel()
    }
}
