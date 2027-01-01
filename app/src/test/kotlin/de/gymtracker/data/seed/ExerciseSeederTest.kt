package de.gymtracker.data.seed

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.data.assetSource
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.seed.SeedMapping
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.CardioLogEntity
import de.gymtracker.data.db.entity.PlannedExerciseEntity
import de.gymtracker.data.db.entity.ProgramDayEntity
import de.gymtracker.data.db.entity.ProgramEntity
import de.gymtracker.data.db.entity.ProgramWeekEntity
import de.gymtracker.data.db.entity.SessionExerciseEntity
import de.gymtracker.data.db.entity.WorkoutSessionEntity
import de.gymtracker.core.model.ProgramGoal
import kotlin.time.Clock
import de.gymtracker.data.repo.ExerciseRepository
import de.gymtracker.ui.exercises.ExercisesViewModel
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExerciseSeederTest {

    private lateinit var context: Context
    private lateinit var db: GymDatabase
    private lateinit var seeder: ExerciseSeeder

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).allowMainThreadQueries().build()
        seeder = ExerciseSeeder(context, db, de.gymtracker.data.machines.MachineCatalog(context))
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test
    fun parsesAllSeedExercises() {
        val seeds = ExerciseSeeder.parse(context.assets.open("exercises.json").bufferedReader().readText())
        assertEquals(632, seeds.size)
        assertEquals(seeds.size, seeds.map { it.id }.toSet().size)
    }

    @Test
    fun seedImportsEverythingAndIsIdempotent() = runTest {
        assertEquals(TOTAL, seeder.seed())
        assertEquals(TOTAL, db.exerciseDao().count())
        assertEquals(0, seeder.seed())
        assertEquals(TOTAL, db.exerciseDao().count())
    }

    @Test
    fun everyImportedExerciseHasPrimaryMuscleAndAStickFigureAnimation() = runTest {
        seeder.seed()
        val all = db.exerciseDao().search("", emptyList()).first()
        assertEquals(TOTAL, all.size)
        // Cardio hat keine Muskelgruppe, alles andere braucht eine.
        assertTrue(all.all { it.primary.isEmpty() == (it.exercise.category == ExerciseCategory.CARDIO) }, "Kraftübung ohne oder Cardio mit Muskel")
        assertTrue(all.none { e -> e.primary.any { it in e.secondary } })
        // Fotos gibt es nicht mehr: jede Übung nutzt die eigene 2D-Animation.
        assertTrue(all.all { it.exercise.imagePaths.isEmpty() }, "Seed-Übung verweist noch auf Bilder")
        val catalog = de.gymtracker.data.machines.MachineCatalog(context)
        val known = de.gymtracker.core.machines.MotionLibrary.all.keys
        assertTrue(all.all { catalog.motionFor(it.exercise, it.primary).id in known })
    }

    @Test
    fun limbVariantsOfOneExerciseHaveTheirOwnMotion() = runTest {
        seeder.seed()
        val base = db.exerciseDao().getByExternalId("Decline_Dumbbell_Flyes")!!
        val catalog = de.gymtracker.data.machines.MachineCatalog(context)
        fun mode(label: String) = catalog.motionFor(base.copy(id = 0, externalId = null, name = "Fliegende negativ – $label")).limbMode
        assertEquals(de.gymtracker.core.machines.LimbMode.SINGLE, mode("Einarmig"))
        assertEquals(de.gymtracker.core.machines.LimbMode.ALTERNATING, mode("Abwechselnd"))
    }

    @Test
    fun knownExercisesAreMappedSensibly() = runTest {
        seeder.seed()
        val dao = db.exerciseDao()
        val bench = dao.getByExternalId("Barbell_Bench_Press_-_Medium_Grip")
        assertNotNull(bench)
        assertEquals(Equipment.BARBELL, bench.equipment)
        val benchFull = assertNotNull(dao.getWithMuscles(bench.id))
        assertEquals(listOf(Muscle.CHEST), benchFull.primary)
        assertTrue(Muscle.TRICEPS in benchFull.secondary)

        val facePull = assertNotNull(dao.search("face pull", emptyList()).first().firstOrNull())
        assertTrue(Muscle.REAR_DELTS in facePull.primary)
    }

    @Test
    fun everySeedExerciseHasGermanNameAndIsFoundInBothLanguages() = runTest {
        seeder.seed()
        val dao = db.exerciseDao()
        val all = dao.search("", emptyList()).first()
        assertTrue(all.all { it.exercise.nameEn.isNotBlank() && it.exercise.name.isNotBlank() })
        val bench = assertNotNull(dao.getByExternalId("Barbell_Bench_Press_-_Medium_Grip"))
        assertEquals("Barbell Bench Press - Medium Grip", bench.nameEn)
        assertTrue("Bankdrücken" in bench.name, bench.name)
        assertTrue(dao.search("bankdrücken", emptyList()).first().any { it.exercise.id == bench.id })
        assertTrue(dao.search("bench press", emptyList()).first().any { it.exercise.id == bench.id })
        // Mindestens 90 % der Übungen sind tatsächlich übersetzt (Eigennamen wie "Burpees" dürfen gleich bleiben).
        val translated = all.count { it.exercise.name != it.exercise.nameEn }
        assertTrue(translated >= all.size * 0.9, "nur $translated von ${all.size} übersetzt")
        // Leerzeichen und Bindestriche sind egal: "skull crusher" findet "EZ-Bar Skullcrusher".
        val skull = dao.search("skull crushers liegend", emptyList()).first()
        assertTrue(skull.any { it.exercise.externalId == "EZ-Bar_Skullcrusher" && it.exercise.name.startsWith("Skull Crushers liegend") })
        assertTrue(dao.search("skull crusher", emptyList()).first().any { it.exercise.externalId == "EZ-Bar_Skullcrusher" })
        // Geräte bleiben über Marke und Modell auffindbar.
        assertTrue(dao.search("RS-1103", emptyList()).first().isNotEmpty())
        assertTrue(dao.search("Triceps Extension", emptyList()).first().any { it.exercise.nameEn.startsWith("Hoist") && it.exercise.name.startsWith("Hoist") })
    }

    @Test
    fun cleanupRemovesOnlyUntouchedDroppedSeedExercises() = runTest {
        val dao = db.exerciseDao()
        suspend fun add(id: String, name: String = id, block: (ExerciseEntity) -> ExerciseEntity = { it }) =
            dao.insert(block(ExerciseEntity(externalId = id, name = name, equipment = Equipment.OTHER)))
        val unused = add("Old_Unused")
        val inSession = add("Old_In_Session")
        val inPlan = add("Old_In_Plan")
        val replaced = add("Old_Replaced")
        val inCardio = add("Old_In_Cardio")
        val withNotes = add("Old_Notes") { it.copy(notes = "meine Notiz") }
        val withVideo = add("Old_Video") { it.copy(videoUri = "https://example.org/v") }
        val archived = add("Old_Archived") { it.copy(isArchived = true) }
        val custom = add("Old_Custom") { it.copy(isCustom = true) }
        val neutral = add("pattern:biceps")
        val now = Clock.System.now()
        val session = db.sessionDao().insertSession(WorkoutSessionEntity(startedAt = now))
        db.sessionDao().insertSessionExercise(SessionExerciseEntity(sessionId = session, exerciseId = inSession, replacedExerciseId = replaced, position = 0))
        db.sessionDao().insertCardio(CardioLogEntity(sessionId = session, exerciseId = inCardio, activity = "Rad", durationSeconds = 600, performedAt = now))
        val program = db.programDao().insertProgram(ProgramEntity(name = "P", goal = ProgramGoal.HYPERTROPHY, createdAt = now))
        val week = db.programDao().insertWeek(ProgramWeekEntity(programId = program, weekIndex = 0))
        val day = db.programDao().insertDay(ProgramDayEntity(weekId = week, dayIndex = 0, name = "T"))
        db.programDao().insertPlannedExercise(PlannedExerciseEntity(dayId = day, exerciseId = inPlan, position = 0))

        seeder.seed()

        assertEquals(null, dao.getByExternalId("Old_Unused"), "unberührte, entfernte Übung muss weg")
        for ((ext, id) in listOf("Old_In_Session" to inSession, "Old_In_Plan" to inPlan, "Old_Replaced" to replaced, "Old_In_Cardio" to inCardio,
            "Old_Notes" to withNotes, "Old_Video" to withVideo, "Old_Archived" to archived, "Old_Custom" to custom, "pattern:biceps" to neutral)) {
            assertNotNull(dao.getByExternalId(ext), "$ext muss bleiben")
        }
        assertNotNull(dao.getByExternalId("Barbell_Bench_Press_-_Medium_Grip"), "aktuelle Seed-Übungen bleiben")
        assertTrue(unused > 0)
        // Zweiter Lauf ändert nichts mehr.
        val count = dao.count()
        seeder.seed()
        assertEquals(count, dao.count())
    }

    @Test
    fun upgradeTranslatesOriginalNamesButKeepsUserRenames() = runTest {
        val dao = db.exerciseDao()
        // Stand vor dem Update: englische Namen, kein nameEn.
        dao.insert(ExerciseEntity(externalId = "Barbell_Bench_Press_-_Medium_Grip", name = "Barbell Bench Press - Medium Grip", equipment = Equipment.BARBELL))
        dao.insert(ExerciseEntity(externalId = "Barbell_Squat", name = "Meine Kniebeuge", equipment = Equipment.BARBELL))
        seeder.seed()
        val bench = assertNotNull(dao.getByExternalId("Barbell_Bench_Press_-_Medium_Grip"))
        assertTrue("Bankdrücken" in bench.name, bench.name)
        assertEquals("Barbell Bench Press - Medium Grip", bench.nameEn)
        val squat = assertNotNull(dao.getByExternalId("Barbell_Squat"))
        assertEquals("Meine Kniebeuge", squat.name)
        assertEquals("Barbell Squat", squat.nameEn)
    }

    @Test
    fun germanInstructionsCoverEverySeedExerciseWithSteps() {
        val seeds = ExerciseSeeder.parse(context.assets.open("exercises.json").bufferedReader().readText())
        val de = GermanInstructions.load(context.assetSource())
        for (s in seeds.filter { e -> e.instructions.any { it.isNotBlank() } }) {
            val steps = de[s.id]
            assertNotNull(steps, "keine deutsche Anleitung für ${s.id}")
            assertTrue(steps.isNotEmpty() && steps.all { it.isNotBlank() }, "leerer Schritt bei ${s.id}")
            // Anzahl der Schritte entspricht dem Original (leere Original-Schritte entfallen).
            assertEquals(s.instructions.count { it.isNotBlank() }, steps.size, s.id)
        }
        // Übungen ohne Original-Text haben eigene deutsche Anleitungen.
        for (id in listOf("Iron_Cross", "Side_Jackknife").filter { id -> seeds.any { it.id == id } }) assertTrue(de[id].orEmpty().isNotEmpty(), id)
    }

    @Test
    fun freshInstallShowsGermanInstructions() = runTest {
        seeder.seed()
        val bench = assertNotNull(db.exerciseDao().getByExternalId("Barbell_Bench_Press_-_Medium_Grip"))
        assertTrue(bench.instructions.contains("Bank"), bench.instructions)
        assertTrue(!bench.instructions.contains("Lie back on"), bench.instructions)
    }

    @Test
    fun upgradeReplacesEnglishOriginalInstructionsButKeepsUserText() = runTest {
        val dao = db.exerciseDao()
        val seeds = ExerciseSeeder.parse(context.assets.open("exercises.json").bufferedReader().readText())
        val benchSeed = seeds.first { it.id == "Barbell_Bench_Press_-_Medium_Grip" }
        val englishText = benchSeed.instructions.joinToString("\n")
        dao.insert(ExerciseEntity(externalId = benchSeed.id, name = "Barbell Bench Press - Medium Grip", equipment = Equipment.BARBELL, instructions = englishText))
        dao.insert(ExerciseEntity(externalId = "Barbell_Squat", name = "Barbell Squat", equipment = Equipment.BARBELL, instructions = "Mein eigener Hinweis"))
        seeder.seed()
        val bench = assertNotNull(dao.getByExternalId(benchSeed.id))
        assertTrue(bench.instructions != englishText)
        assertTrue(!bench.instructions.contains("Lie back on"), bench.instructions)
        assertEquals("Mein eigener Hinweis", dao.getByExternalId("Barbell_Squat")?.instructions)
    }

    @Test
    fun seedKeepsUserChanges() = runTest {
        seeder.seed()
        val dao = db.exerciseDao()
        val e = assertNotNull(dao.getByExternalId("Barbell_Bench_Press_-_Medium_Grip"))
        dao.update(e.copy(notes = "mein Hinweis"))
        // Erneuter Import (z. B. nach Seed-Update) darf Notizen nicht überschreiben.
        seeder.seed()
        assertEquals("mein Hinweis", dao.getByExternalId(e.externalId!!)?.notes)
    }

    @Test
    fun refreshMusclesFixesUntouchedOldSeedAndKeepsUserEdits() = runTest {
        seeder.seed()
        val dao = db.exerciseDao()
        val all = ExerciseSeeder.parse(context.assets.open("exercises.json").bufferedReader().readText()).associateBy { it.id }
        fun idOf(name: String) = all.values.first { it.name == name }.id
        val hammer = assertNotNull(dao.getByExternalId(idOf("Incline Hammer Curls")))
        val butterfly = assertNotNull(dao.getByExternalId(idOf("Butterfly")))
        // Alter Stand: so war die Zuordnung vor der Korrektur.
        val oldHammer = SeedMapping.fromSource(all.getValue(idOf("Incline Hammer Curls")), corrected = false)
        dao.updateWithMuscles(hammer, oldHammer.primary.map { de.gymtracker.data.db.entity.ExerciseMuscleEntity(0, it, de.gymtracker.core.model.MuscleRole.PRIMARY) } +
            oldHammer.secondary.map { de.gymtracker.data.db.entity.ExerciseMuscleEntity(0, it, de.gymtracker.core.model.MuscleRole.SECONDARY) })
        // Butterfly hat der Nutzer selbst angepasst (Trizeps als Nebenmuskel).
        dao.updateWithMuscles(butterfly, listOf(
            de.gymtracker.data.db.entity.ExerciseMuscleEntity(0, Muscle.CHEST, de.gymtracker.core.model.MuscleRole.PRIMARY),
            de.gymtracker.data.db.entity.ExerciseMuscleEntity(0, Muscle.TRICEPS, de.gymtracker.core.model.MuscleRole.SECONDARY),
        ))
        assertTrue(Muscle.FOREARMS !in assertNotNull(dao.getWithMuscles(hammer.id)).secondary)

        seeder.refreshMuscles()

        assertTrue(Muscle.FOREARMS in assertNotNull(dao.getWithMuscles(hammer.id)).secondary)
        assertEquals(listOf(Muscle.TRICEPS), assertNotNull(dao.getWithMuscles(butterfly.id)).secondary)
        // Zweiter Lauf ändert nichts mehr.
        seeder.refreshMuscles()
        assertEquals(listOf(Muscle.TRICEPS), assertNotNull(dao.getWithMuscles(butterfly.id)).secondary)
    }

    @Test
    fun refreshMusclesUpdatesMachinesAndCopies() = runTest {
        seeder.seed()
        val dao = db.exerciseDao()
        val repo = ExerciseRepository(dao)
        val crossover = assertNotNull(dao.getByExternalId("machine:gym80-sygnum-3014-chest-crossover-machine"))
        repo.save(crossover, setOf(Muscle.CHEST), setOf(Muscle.BICEPS, Muscle.TRICEPS))
        val oldPress = setOf(Muscle.QUADS) to setOf(Muscle.GLUTES, Muscle.HAMSTRINGS)
        val neutral = repo.save(ExerciseEntity(externalId = "pattern:leg_press", name = "Beinpresse", equipment = Equipment.MACHINE, isCustom = true), oldPress.first, oldPress.second)
        val grip = repo.save(
            ExerciseEntity(externalId = "variant:Wide-Grip_Lat_Pulldown#WIDE,,", name = "Latzug weit", equipment = Equipment.CABLE, isCustom = true),
            setOf(Muscle.LATS), setOf(Muscle.BICEPS, Muscle.SIDE_DELTS, Muscle.UPPER_BACK),
        )
        // Stand von 6.2.1 bis 6.3.1, so steht es auf aktuellen Geräten.
        val recent = repo.save(
            ExerciseEntity(externalId = "variant:Wide-Grip_Lat_Pulldown#NEUTRAL,,", name = "Latzug neutral", equipment = Equipment.CABLE, isCustom = true),
            setOf(Muscle.LATS), setOf(Muscle.BICEPS, Muscle.UPPER_BACK),
        )
        val edited = repo.save(ExerciseEntity(externalId = "variant:Wide-Grip_Lat_Pulldown#NARROW,,", name = "Latzug eng", equipment = Equipment.CABLE, isCustom = true), setOf(Muscle.LATS), setOf(Muscle.ABS))

        seeder.refreshMuscles()

        suspend fun secondary(id: Long) = assertNotNull(dao.getWithMuscles(id)).secondary.toSet()
        assertEquals(setOf(Muscle.FRONT_DELTS), secondary(crossover.id))
        assertEquals(setOf(Muscle.GLUTES, Muscle.ADDUCTORS), secondary(neutral))
        val pulldown = setOf(Muscle.BICEPS, Muscle.UPPER_BACK, Muscle.TRAPS, Muscle.FOREARMS)
        assertEquals(pulldown, secondary(grip))
        assertEquals(pulldown, secondary(recent))
        assertEquals(setOf(Muscle.ABS), secondary(edited))
    }

    @Test
    fun repositorySavesCustomExerciseAndUpdates() = runTest {
        val repo = ExerciseRepository(db.exerciseDao())
        val id = repo.save(
            ExerciseEntity(name = "Meine Maschine", equipment = Equipment.MACHINE, videoUri = "https://example.com/v"),
            primary = setOf(Muscle.LATS),
            secondary = setOf(Muscle.LATS, Muscle.BICEPS),
        )
        val saved = assertNotNull(repo.get(id))
        assertTrue(saved.exercise.isCustom)
        assertEquals(listOf(Muscle.LATS), saved.primary)
        assertEquals(listOf(Muscle.BICEPS), saved.secondary)

        repo.save(saved.exercise.copy(name = "Meine Maschine 2"), setOf(Muscle.CHEST), emptySet())
        val updated = assertNotNull(repo.get(id))
        assertEquals("Meine Maschine 2", updated.exercise.name)
        assertEquals(listOf(Muscle.CHEST), updated.primary)
        assertTrue(updated.secondary.isEmpty())
    }

    @Test
    fun viewModelFiltersByEquipmentMuscleAndCategory() = runTest {
        seeder.seed()
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), de.gymtracker.data.repo.GymRepository(db), de.gymtracker.data.machines.MachineCatalog(context))
        val job = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).also {
            it.launch { vm.exercises.collect {} }
        }

        vm.selectMuscle(Muscle.CHEST)
        vm.toggleEquipment(Equipment.BARBELL)
        // Room-Flows laufen asynchron, daher auf das gefilterte Ergebnis warten.
        val chestBarbell = vm.exercises.first { l -> l.isNotEmpty() && l.all { it.exercise.equipment == Equipment.BARBELL && Muscle.CHEST in it.primary } }
        assertTrue(chestBarbell.isNotEmpty())
        assertTrue(chestBarbell.all { Muscle.CHEST in it.primary && it.exercise.equipment == Equipment.BARBELL })
        assertTrue(chestBarbell.all { it.exercise.category == ExerciseCategory.STRENGTH })

        vm.query.value = "zzzzqqq"
        vm.exercises.first { it.isEmpty() }
        job.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    @Test
    fun machineGroupsMergeSameMotionAndOfferBrandsOptionally() = runTest {
        seeder.seed()
        val vm = ExercisesViewModel(ExerciseRepository(db.exerciseDao()), de.gymtracker.data.repo.GymRepository(db), de.gymtracker.data.machines.MachineCatalog(context))
        val job = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher(testScheduler)).also {
            it.launch { vm.groups.collect {} }
        }
        val groups = vm.groups.first { it.isNotEmpty() }
        // Antippen darf bei keinem Typ abstürzen.
        groups.forEach { vm.directPick(it); it.preselected }
        // Jeder Typ steht genau einmal da.
        assertEquals(emptyMap(), groups.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 })
        fun fly(l: List<de.gymtracker.ui.exercises.ExerciseGroup>) = l.single { it.key == "butterfly" }
        assertEquals(null, vm.directPick(fly(groups)), "mehrere Ausführungen: Auswahlblatt")
        assertEquals(null, vm.directPick(groups.single { it.key == "machine:ab_swing" }), "nur Herstellergerät: Auswahlblatt mit neutraler Ausführung")
        assertEquals(5, fly(groups).devices)
        val bent = fly(groups).options.single { it.label == "Arme angewinkelt, mit Polstern" }
        assertTrue(bent.create != null)
        // Neutrale Ausführung wird einmal angelegt und danach wiederverwendet.
        suspend fun pick(g: de.gymtracker.ui.exercises.ExerciseGroup, o: de.gymtracker.ui.exercises.ExerciseOption, grip: de.gymtracker.core.catalog.Grip) =
            kotlinx.coroutines.CompletableDeferred<Long>().also { d -> vm.pick(g, o, grip) { d.complete(it) } }.await()
        val none = de.gymtracker.core.catalog.Grip.NONE
        val created = pick(fly(groups), bent, none)
        val merged = fly(vm.groups.first { l -> fly(l).options.none { it.label == bent.label && it.create != null } })
        assertEquals(created, merged.options.single { it.label == bent.label }.preview.exercise.id)
        assertEquals("fly", de.gymtracker.data.machines.MachineCatalog(context).motionFor(merged.options.single { it.label == bent.label }.preview.exercise).id)
        assertEquals(created, pick(fly(groups), bent, none))

        // Griff an einem Gerät: neue Übung unter demselben Gerät, beim zweiten Mal dieselbe.
        val lat = groups.single { it.key == "lat_pulldown" }
        val station = lat.options.single { "4116" in it.title }
        val grip = de.gymtracker.core.catalog.Grip(de.gymtracker.core.catalog.GripWidth.WIDE, null, de.gymtracker.core.catalog.GripHandle.MAG)
        val mag = pick(lat, station, grip)
        assertEquals(mag, pick(lat, station, grip))
        val after = vm.groups.first { l -> l.single { it.key == "lat_pulldown" }.options.single { it.key == station.key }.members.size == 2 }.single { it.key == "lat_pulldown" }
        assertEquals(lat.options.size, after.options.size)
        assertEquals(grip, after.options.single { it.key == station.key }.members.single { it.second.exercise.id == mag }.first)
        // Brustpresse: "Liegend" und "Einarmig" werden nicht mehr angeboten, das Gerät IL-HBP bleibt.
        val press = groups.single { it.key == "chest_press" }
        assertTrue(press.options.none { !it.isDevice && it.label == "Liegend" })
        assertTrue(press.options.any { "IL-HBP" in it.title })
        assertTrue("Einarmig" !in vm.addableVariants(press))
        // Beinpresse: keine Griffauswahl.
        assertTrue(groups.single { it.key == "machine:leg_press" }.options.all { it.axes.isEmpty })
        job.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private val TOTAL get() = 632 + de.gymtracker.data.machines.MachineCatalog(context).seeds.size
}
