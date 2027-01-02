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
        edit.machines.value.forEach { s -> assertTrue(s.maker != null && s.line.isNotEmpty() && s.machines.all { it.model != null && "(" !in it.title }) }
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
        assertEquals(1, vm.optionRows(cable).single().choices.size)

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
        // "Einarmig" ist eine Option der Kurzhantel, keine eigene Zeile und kein Zusatz unter "Weitere Ausführung".
        // Andere Hanteln sind normale Ausführungen, angelegt werden sie erst bei der Auswahl.
        assertEquals(listOf("Kurzhantel", "Kettlebell"), vm.optionRows(g).map { it.key })
        val row = vm.optionRows(g).first()
        // Beidarmig ist hier schon die normale Ausführung.
        assertEquals(listOf(null, "Einarmig", "Abwechselnd"), row.choices.map { it.limb })
        val done = kotlinx.coroutines.CompletableDeferred<Long>()
        vm.pick(g, row.choices.first { it.limb == "Einarmig" }, de.gymtracker.core.catalog.Grip.NONE) { done.complete(it) }
        val id = done.await()
        val created = repo.get(id)!!
        assertEquals(Equipment.DUMBBELL, created.exercise.equipment)
        val motion = de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>()).motionFor(created.exercise, created.primary)
        assertEquals(de.gymtracker.core.machines.LimbMode.SINGLE, motion.limbMode)
        val after = vm.optionRows(vm.groups.first { gs -> gs.single().options.size == 2 }.single()).first()
        assertEquals(listOf(null, "Einarmig", "Abwechselnd"), after.choices.map { it.limb })
        assertEquals(id, after.choices[1].preview.exercise.id)
        collector.cancel()
    }

    @Test
    fun devicesBelongToTheMachineRowOnly() = runTest {
        val catalog = de.gymtracker.data.machines.MachineCatalog(ApplicationProvider.getApplicationContext<android.content.Context>())
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        de.gymtracker.data.seed.ExerciseSeeder(context, db, catalog).seed()
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), GymRepository(db), catalog).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.groups.collect {} }
        val groups = vm.groups.first { it.isNotEmpty() }
        val press = vm.optionRows(groups.first { it.key == "chest_press" })
        assertEquals(listOf("Gerät" to 8, "Kabelzug" to 0), press.map { it.title to it.devices.size })
        // Der Kabelzug bringt seine eigenen Optionen mit.
        assertEquals(listOf(null, "Einarmig"), press[1].choices.map { it.limb })
        val upright = vm.optionRows(groups.first { it.key == "upright_row" }).first { it.title == "Kabelzug" }
        assertEquals(3, upright.choices.first().axes.handles.size)
        // Bankdrücken: eine Zeile je Hantel, Varianten darunter, nichts doppelt.
        val bench = vm.optionRows(groups.first { it.key == "bench" })
        assertEquals(listOf("Langhantel", "Kurzhantel", "Multipresse", "SZ-Stange", "Kettlebell"), bench.map { it.title })
        assertEquals(listOf("Board Press", "Guillotine", "Ketten", "Pin Press"), bench[0].kinds)
        assertEquals("Langhantel · Ketten", bench[0].withKind("Ketten", bench[0].choices.first())!!.label)
        assertEquals(listOf(de.gymtracker.core.catalog.GripWidth.NARROW), bench[1].choices.first().axes.widths)
        // "Mittel" bleibt beim Wechsel zu "Ketten" gewählt und darf dort keine zweite Übung anlegen.
        val chains = bench[0].withKind("Ketten", bench[0].choices.first())!!
        val picked = kotlinx.coroutines.CompletableDeferred<Long>()
        vm.pick(groups.first { it.key == "bench" }, chains, de.gymtracker.core.catalog.Grip(de.gymtracker.core.catalog.GripWidth.MEDIUM)) { picked.complete(it) }
        assertEquals(chains.members.single().second.exercise.id, picked.await())
        // Die gewählte Armführung bleibt beim Wechsel der Variante, wo es sie gibt.
        val press1 = vm.optionRows(groups.first { it.key == "overhead_press" }).first { it.title == "Kurzhantel" }
        assertEquals("Kurzhantel · Stehend · Einarmig", press1.withKind("Stehend", press1.choices.first { it.limb == "Einarmig" })!!.label)
        // Zusätze, die nur den Normalfall beschreiben, sind keine eigene Variante.
        assertEquals(listOf("Negativ"), vm.optionRows(groups.first { it.key == "oblique_crunch" }).single().kinds)
        assertEquals(listOf("Stehend"), press1.kinds)
        // Der Obergriff ist die normale Haltung: Eine angelegte Obergriff-Übung ist dieselbe Ausführung, ein zweites Mal wird nichts angelegt.
        val cable = groups.first { it.key == "chest_press" }.let { g -> g to g.options.first { it.label == "Kabelzug" } }
        val over = kotlinx.coroutines.CompletableDeferred<Long>()
        vm.pick(cable.first, cable.second, de.gymtracker.core.catalog.Grip(hold = de.gymtracker.core.catalog.GripHold.OVER)) { over.complete(it) }
        assertEquals(cable.second.members.single().second.exercise.id, over.await())
        // Keine Ausführung und kein Gerät geht verloren oder steht doppelt da.
        for (g in groups) {
            assertTrue(vm.optionRows(g).none { r -> listOf("Einarmig", "Beidarmig", "Abwechselnd", "Einbeinig").any { it in r.title } }, g.name)
            val rows = vm.optionRows(g)
            assertEquals(rows.size, rows.map { it.title }.toSet().size, g.name)
            for (r in rows) {
                val chips = r.choices.map { r.kind(it) to it.limb }
                assertEquals(chips.size, chips.toSet().size, "${g.name}, ${r.title}: $chips")
                if (r.kinds.isNotEmpty()) for (c in r.choices) assertTrue(r.kind(c) == null || r.kind(c) in r.kinds, g.name)
            }
            val shown = vm.optionRows(g).flatMap { it.choices + it.devices }.map { it.key }.filterNot { it.startsWith("limb:") }
            assertEquals(g.options.map { it.key }.sorted(), shown.sorted(), g.name)
        }
        collector.cancel()
    }

    @Test
    fun recentPicksShowTheLastTrainedVariationsFirst() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val catalog = de.gymtracker.data.machines.MachineCatalog(context)
        de.gymtracker.data.seed.ExerciseSeeder(context, db, catalog).seed()
        val programs = db.programDao()
        val workouts = de.gymtracker.data.repo.WorkoutRepository(db, db.sessionDao(), programs, de.gymtracker.data.repo.ProgressionService(db))
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), GymRepository(db), catalog, workouts = workouts).also(viewModels::add)
        val collector = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).launch { vm.groups.collect {} }
        val bench = vm.groups.first { it.isNotEmpty() }.first { it.key == "bench" }
        assertEquals(emptyList(), vm.recentPicks(bench))
        suspend fun train(name: String, day: Int, kg: Double, finished: Boolean = true) {
            val start = kotlin.time.Instant.fromEpochSeconds(day * 86_400L)
            val session = db.sessionDao().insertSession(de.gymtracker.data.db.entity.WorkoutSessionEntity(startedAt = start, endedAt = if (finished) start else null))
            val se = db.sessionDao().insertSessionExercise(de.gymtracker.data.db.entity.SessionExerciseEntity(sessionId = session, exerciseId = db.exerciseDao().findByName(name)!!.id, position = 0))
            db.sessionDao().insertSet(de.gymtracker.data.db.entity.LoggedSetEntity(sessionExerciseId = se, position = 0, weightKg = kg, reps = 8))
        }
        train("Bankdrücken mit Langhantel – enger Griff", 1, 80.0)
        train("Bankdrücken mit Ketten", 2, 90.0)
        train("Bankdrücken mit Kurzhanteln", 3, 36.0)
        train("Bankdrücken mit Ketten", 4, 95.0)
        train("Board Press", 5, 100.0, finished = false)
        val recent = vm.recentPicks(bench)
        assertEquals(listOf("Langhantel · Ketten" to 95.0, "Kurzhantel" to 36.0, "Langhantel" to 80.0), recent.map { it.option.label to it.day.topSet!!.weightKg })
        assertEquals(de.gymtracker.core.catalog.GripWidth.NARROW, recent[2].grip.width)
        // Anfang der Auswahl: genau die benutzten Übungen, neueste zuerst, ohne die des laufenden Trainings.
        train("Bankdrücken mit Kurzhanteln", 6, 36.0, finished = false)
        assertEquals(
            listOf("Bankdrücken mit Ketten", "Bankdrücken mit Langhantel – enger Griff"),
            vm.recentExercises.first { it.size == 2 }.map { it.exercise.name },
        )
        collector.cancel()
    }
}
