package de.gymtracker.data.repo

import kotlinx.coroutines.flow.first
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.model.SetType
import de.gymtracker.core.program.SetScheme
import de.gymtracker.core.workout.CardioEntry
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.db.entity.LoggedSetEntity
import de.gymtracker.ui.training.isExerciseDone
import de.gymtracker.ui.training.loose
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionToolsRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: WorkoutRepository
    private lateinit var programs: ProgramRepository
    private val t0 = Instant.parse("2026-12-19T10:00:00Z")

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        programs = ProgramRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun exercise(name: String, eq: Equipment, mech: Mechanic, muscle: Muscle) = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(name = name, equipment = eq, mechanic = mech),
        listOf(ExerciseMuscleEntity(0, muscle, MuscleRole.PRIMARY)),
    )

    /** Session mit einer Übung; erster Satz mit Gewicht/Wdh. */
    private suspend fun sessionWith(ex: Long, weight: Double, reps: Int = 5): Pair<Long, Long> {
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, ex)
        val set = db.sessionDao().setsOf(se).single()
        repo.updateSet(set.copy(weightKg = weight, reps = reps))
        return s to se
    }

    private suspend fun sets(se: Long) = db.sessionDao().setsOf(se)

    @Test
    fun newSetCopiesLastWorkingSetNotWarmupOrDrop() = runTest {
        val (_, se) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0, 8)
        assertNotNull(repo.addDropSet(sets(se).single().id, se))
        repo.addSet(se)
        assertEquals(80.0, sets(se).last().weightKg)
        repo.addEditableSet(se, t0)
        assertEquals(80.0, sets(se).last().weightKg)
    }

    @Test
    fun warmupAddedLaterIsShownFirst() = runTest {
        val (s, se) = sessionWith(exercise("Brustpresse", Equipment.MACHINE, Mechanic.COMPOUND, Muscle.CHEST), 80.0, 8)
        repeat(2) { repo.addSet(se) }
        val (first, second, third) = sets(se)
        repo.updateSet(third.copy(setType = SetType.WARMUP, weightKg = 40.0))
        suspend fun shown() = repo.getFull(s)!!.exercises.single().orderedSets()
        assertEquals(listOf(third.id, first.id, second.id), shown().map { it.id })
        // Ein weiterer Satz im Nachhinein kopiert den letzten Arbeitssatz, nicht den zuletzt angelegten Aufwärmsatz.
        repo.addEditableSet(se, t0)
        assertEquals(SetType.WORKING to 80.0, shown().last().let { it.setType to it.weightKg })
        assertEquals(4, sets(se).map { it.position }.distinct().size)
    }

    @Test
    fun dropTurnedIntoWorkingSetSurvivesDeletingItsFormerRoot() = runTest {
        val (_, se) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0, 8)
        val root = sets(se).single()
        val drop = assertNotNull(repo.addDropSet(root.id, se))
        repo.updateSet(sets(se).first { it.id == drop }.copy(setType = SetType.WORKING))
        repo.deleteSet(root)
        assertEquals(listOf(drop), sets(se).map { it.id })
        repo.addSet(se)
        repo.updateSet(sets(se).last().copy(setType = SetType.DROP))
        assertEquals(drop, sets(se).last().parentSetId)
    }

    @Test
    fun finishKeepsCompletedDropOfAnOpenSet() = runTest {
        val (s, se) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0, 8)
        val drop = assertNotNull(repo.addDropSet(sets(se).single().id, se))
        repo.updateSet(sets(se).first { it.id == drop }.copy(isCompleted = true))
        assertEquals(FinishResult.SAVED, repo.finish(s, t0.plus(600.seconds)))
        assertEquals(listOf(drop), sets(se).map { it.id })
    }

    @Test
    fun transferMovesSetsToNewExerciseKeepingValues() = runTest {
        val wrong = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val right = exercise("Schrägbank", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val (s, se) = sessionWith(wrong, 80.0, 8)
        assertNotNull(repo.transferSets(se, right))
        val exs = db.sessionDao().exercisesOf(s)
        assertEquals(listOf(right), exs.map { it.exerciseId })
        assertEquals(80.0, sets(exs.single().id).single().weightKg)
    }

    @Test
    fun transferAppendsToExistingTargetAndRemovesSource() = runTest {
        val wrong = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val right = exercise("Schrägbank", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val (s, se) = sessionWith(wrong, 80.0, 8)
        val target = repo.addExercise(s, right)
        repo.updateSet(sets(target).single().copy(weightKg = 60.0, reps = 10))
        val r = repo.transferSets(se, right)!!
        val exs = db.sessionDao().exercisesOf(s)
        assertEquals(listOf(right), exs.map { it.exerciseId })
        assertEquals(listOf(60.0, 80.0), sets(target).map { it.weightKg })
        assertEquals(listOf(0, 1), sets(target).map { it.position })
    }

    @Test
    fun undoTransferRestoresBothCases() = runTest {
        val wrong = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val right = exercise("Schrägbank", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val (s, se) = sessionWith(wrong, 80.0, 8)
        repo.undoTransfer(repo.transferSets(se, right)!!)
        assertEquals(listOf(wrong), db.sessionDao().exercisesOf(s).map { it.exerciseId })

        val target = repo.addExercise(s, right)
        repo.undoTransfer(repo.transferSets(se, right)!!)
        assertEquals(setOf(wrong, right), db.sessionDao().exercisesOf(s).map { it.exerciseId }.toSet())
        assertEquals(1, sets(se).size)
        assertEquals(1, sets(target).size)
    }

    @Test
    fun transferToSameExerciseDoesNothing() = runTest {
        val ex = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val (_, se) = sessionWith(ex, 80.0, 8)
        assertNull(repo.transferSets(se, ex))
        assertEquals(1, sets(se).size)
    }

    @Test
    fun warmupsAreInsertedBeforeWorkingSetsWithContiguousPositions() = runTest {
        val bench = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val (_, se) = sessionWith(bench, 100.0)
        repo.addSet(se) // zweiter Arbeitssatz
        assertEquals(4, repo.addWarmups(se))
        val all = sets(se)
        assertEquals(listOf(SetType.WARMUP, SetType.WARMUP, SetType.WARMUP, SetType.WARMUP, SetType.WORKING, SetType.WORKING), all.map { it.setType })
        assertEquals((0..5).toList(), all.map { it.position })
        assertEquals(listOf(40.0, 60.0, 75.0, 90.0), all.take(4).map { it.weightKg })
        assertTrue(all.take(4).none { it.isCompleted })
        assertEquals(100.0, all[4].weightKg)
        assertEquals(0, repo.addWarmups(se), "zweiter Aufruf fügt nichts hinzu")
    }

    @Test
    fun warmupsNeedWorkingWeightAndSkipBodyweight() = runTest {
        val squat = exercise("Kniebeuge", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.QUADS)
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, squat)
        assertEquals(0, repo.addWarmups(se), "ohne Gewicht keine Rampe")
        val pull = exercise("Klimmzug", Equipment.BODYWEIGHT, Mechanic.COMPOUND, Muscle.LATS)
        val se2 = repo.addExercise(s, pull)
        repo.updateSet(sets(se2).single().copy(weightKg = 10.0))
        assertEquals(0, repo.addWarmups(se2))
    }

    @Test
    fun smartWarmupIsShorterWhenMuscleAlreadyTrained() = runTest {
        val bench = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val incline = exercise("Schrägbank", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val squat = exercise("Kniebeuge", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.QUADS)
        val s = repo.startSession("T", t0)
        val ids = listOf(bench to 100.0, incline to 80.0, squat to 120.0).map { (ex, w) ->
            repo.addExercise(s, ex).also { se -> repo.updateSet(sets(se).single().copy(weightKg = w, reps = 5)) }
        }
        val total = repo.addWarmupsForAll(s)
        assertEquals(4, sets(ids[0]).count { it.setType == SetType.WARMUP })
        val inclineWarm = sets(ids[1]).filter { it.setType == SetType.WARMUP }
        assertEquals(listOf(52.5), inclineWarm.map { it.weightKg }, "65 % von 80 = 52 → 52,5")
        assertEquals(4, sets(ids[2]).count { it.setType == SetType.WARMUP }, "anderer Muskel: volle Rampe")
        assertEquals(9, total)
    }

    @Test
    fun dropSetsChainAfterParentAndRespectGrid() = runTest {
        val press = exercise("Schulterdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.FRONT_DELTS)
        val (_, se) = sessionWith(press, 100.0, 8)
        repo.addSet(se)
        val parent = sets(se).first()
        val d1 = assertNotNull(repo.addDropSet(parent.id, se))
        val afterFirst = sets(se)
        assertEquals(listOf(SetType.WORKING, SetType.DROP, SetType.WORKING), afterFirst.map { it.setType })
        assertEquals((0..2).toList(), afterFirst.map { it.position })
        val drop = afterFirst[1]
        assertEquals(d1, drop.id)
        assertEquals(80.0, drop.weightKg)
        assertEquals(8, drop.reps)
        assertEquals(0, drop.rir)
        assertEquals(parent.id, drop.parentSetId)
        assertFalse(drop.isCompleted)

        // Auf dem Drop-Satz erneut: Kette wird fortgesetzt, Elternsatz bleibt der Ausgangssatz
        val d2 = assertNotNull(repo.addDropSet(drop.id, se))
        val chain = sets(se)
        assertEquals(listOf(SetType.WORKING, SetType.DROP, SetType.DROP, SetType.WORKING), chain.map { it.setType })
        assertEquals(listOf(100.0, 80.0, 62.5), chain.take(3).map { it.weightKg })
        assertEquals(parent.id, chain[2].parentSetId)
        assertEquals(d2, chain[2].id)

        // Elternsatz löschen entfernt die Drops mit
        repo.deleteSet(parent)
        assertEquals(listOf(SetType.WORKING), sets(se).map { it.setType })
    }

    @Test
    fun dropSetNotPossibleAtLowestLoad() = runTest {
        val curl = exercise("Curl", Equipment.BARBELL, Mechanic.ISOLATION, Muscle.BICEPS)
        val (_, se) = sessionWith(curl, 20.0, 10)
        assertNull(repo.addDropSet(sets(se).single().id, se), "unter der leeren Stange gibt es kein Gewicht")
        assertEquals(1, sets(se).size)
    }

    @Test
    fun applySuggestionFillsOpenSetsAndAddsMissing() = runTest {
        val row = exercise("Rudern", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.UPPER_BACK)
        val (_, se) = sessionWith(row, 50.0, 8)
        repo.addSet(se)
        val first = sets(se).first()
        repo.updateSet(first.copy(isCompleted = true, weightKg = 50.0, reps = 8))
        val suggestion = de.gymtracker.core.progression.Suggestion(
            de.gymtracker.core.progression.ProgressionAction.INCREASE_WEIGHT, 55.0, listOf(8, 9, 10, 10), 2, "x",
        )
        repo.applySuggestion(se, suggestion)
        val all = sets(se)
        assertEquals(4, all.size, "ein erledigter + drei offene bis zur vorgeschlagenen Anzahl")
        assertEquals(50.0, all[0].weightKg, "abgehakter Satz bleibt unverändert")
        assertTrue(all.drop(1).all { it.weightKg == 55.0 && it.rir == 2 && !it.isCompleted })
        assertEquals(listOf(9, 10, 10), all.drop(1).map { it.reps })
        assertEquals((0..3).toList(), all.map { it.position })
    }

    @Test
    fun swapWithoutCompletedSetsReplacesInPlaceAndPrefillsFromHistory() = runTest {
        val barbell = exercise("Langhantel-Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val dumbbell = exercise("Kurzhantel-Bankdrücken", Equipment.DUMBBELL, Mechanic.COMPOUND, Muscle.CHEST)
        // Historie der Ersatzübung
        val (hs, hse) = sessionWith(dumbbell, 30.0, 10)
        repo.updateSet(sets(hse).single().copy(isCompleted = true, weightKg = 30.0, reps = 10))
        repo.finish(hs, t0.plus(100.seconds))

        val s = repo.startSession("T2", t0.plus(1000.seconds))
        val se = repo.addExercise(s, barbell)
        repo.updateSet(sets(se).single().copy(weightKg = 100.0, reps = 5))
        repo.addWarmups(se)
        assertTrue(sets(se).any { it.setType == SetType.WARMUP })

        val target = repo.swapExercise(se, dumbbell)
        assertEquals(se, target)
        val swapped = db.sessionDao().getSessionExercise(se)!!
        assertEquals(dumbbell, swapped.exerciseId)
        assertEquals(barbell, swapped.replacedExerciseId)
        val after = sets(se)
        assertTrue(after.none { it.setType == SetType.WARMUP }, "alte Aufwärmsätze entfallen")
        assertEquals(30.0, after.single().weightKg)
        assertEquals(10, after.single().reps)

        // Zurücktauschen löscht die Markierung
        repo.swapExercise(se, barbell)
        assertNull(db.sessionDao().getSessionExercise(se)!!.replacedExerciseId)
    }

    @Test
    fun swapAfterCompletedSetsKeepsThemOnOriginalExercise() = runTest {
        val machine = exercise("Brustpresse", Equipment.MACHINE, Mechanic.COMPOUND, Muscle.CHEST)
        val dumbbell = exercise("Kurzhantel-Bankdrücken", Equipment.DUMBBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val next = exercise("Seitheben", Equipment.DUMBBELL, Mechanic.ISOLATION, Muscle.SIDE_DELTS)
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, machine)
        val seNext = repo.addExercise(s, next)
        repo.addSet(se); repo.addSet(se)
        val three = sets(se)
        repo.updateSet(three[0].copy(isCompleted = true, weightKg = 60.0, reps = 10))
        repo.updateSet(three[1].copy(weightKg = 60.0, reps = 10))
        repo.updateSet(three[2].copy(weightKg = 60.0, reps = 10))
        repo.linkSuperset(se)

        val target = repo.swapExercise(se, dumbbell)
        assertNotEquals(se, target)
        val list = db.sessionDao().exercisesOf(s)
        assertEquals(listOf(se, target, seNext), list.map { it.id }, "Ersatzübung direkt hinter dem Original, Rest rückt nach")
        assertEquals((0..2).toList(), list.map { it.position })
        assertEquals(1, sets(se).size)
        assertTrue(sets(se).single().isCompleted)
        assertEquals(2, sets(target).size)
        assertTrue(sets(target).none { it.isCompleted })
        val moved = db.sessionDao().getSessionExercise(target)!!
        assertEquals(dumbbell, moved.exerciseId)
        assertEquals(machine, moved.replacedExerciseId)
        assertEquals(db.sessionDao().getSessionExercise(se)!!.supersetGroup, moved.supersetGroup, "Supersatz-Gruppe bleibt erhalten")
    }

    @Test
    fun swapUsesPlanRuleWithSubstituteHistory() = runTest {
        val barbell = exercise("Langhantel-Rudern", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.UPPER_BACK)
        val dumbbell = exercise("Kurzhantel-Rudern", Equipment.DUMBBELL, Mechanic.COMPOUND, Muscle.UPPER_BACK)
        val id = programs.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val day = programs.getFull(id)!!.weeks.single().days.single().day.id
        val pe = programs.addExercise(day, barbell, ProgramGoal.HYPERTROPHY)
        programs.updateScheme(pe, SetScheme(3, 8, 12, 2, 120, ProgressionRule.DOUBLE_PROGRESSION), null, "")
        // Historie der Ersatzübung: 3×12 mit 24 kg → Vorschlag 26 kg × 8
        val (hs, hse) = sessionWith(dumbbell, 24.0, 12)
        repo.addSet(hse); repo.addSet(hse)
        sets(hse).forEach { repo.updateSet(it.copy(isCompleted = true, weightKg = 24.0, reps = 12, rir = 2)) }
        repo.finish(hs, t0.plus(100.seconds))

        val s = repo.startFromDay(day, t0.plus(86_400.seconds))
        val se = db.sessionDao().exercisesOf(s).single().id
        val target = repo.swapExercise(se, dumbbell)
        val working = sets(target)
        assertEquals(3, working.size)
        assertTrue(working.all { it.weightKg == 26.0 && it.reps == 8 && it.rir == 2 }, working.toString())
    }

    @Test
    fun supersetLinkMergesGroupsAndUnlinkDissolvesLonelyGroup() = runTest {
        val a = exercise("A", Equipment.CABLE, Mechanic.ISOLATION, Muscle.BICEPS)
        val b = exercise("B", Equipment.CABLE, Mechanic.ISOLATION, Muscle.TRICEPS)
        val c = exercise("C", Equipment.CABLE, Mechanic.ISOLATION, Muscle.CALVES)
        val d = exercise("D", Equipment.CABLE, Mechanic.ISOLATION, Muscle.ABS)
        val s = repo.startSession("T", t0)
        val ids = listOf(a, b, c, d).map { repo.addExercise(s, it) }
        suspend fun groups() = db.sessionDao().exercisesOf(s).map { it.supersetGroup }

        assertTrue(repo.linkSuperset(ids[0]))
        assertEquals(listOf(1, 1, null, null), groups())
        assertTrue(repo.linkSuperset(ids[2]))
        assertEquals(listOf(1, 1, 2, 2), groups())
        // B mit C verbinden verschmilzt beide Gruppen
        assertTrue(repo.linkSuperset(ids[1]))
        assertEquals(1, groups().distinct().size)
        assertNotNull(groups().first())
        assertFalse(repo.linkSuperset(ids[3]), "letzte Übung hat keinen Nachfolger")

        repo.unlinkSuperset(ids[3])
        repo.unlinkSuperset(ids[0])
        repo.unlinkSuperset(ids[1])
        assertEquals(listOf(null, null, null, null), groups(), "übrig gebliebene Einzelübung verlässt die Gruppe")
    }

    @Test
    fun cardioOnlySessionIsSavedAndEmptyOneDiscarded() = runTest {
        val s = repo.startSession("Lauf", t0)
        repo.addCardio(s, CardioEntry("Laufen", 1800, 5200.0), t0)
        assertEquals(FinishResult.SAVED, repo.finish(s, t0.plus(1900.seconds)))
        val full = repo.getFull(s)!!
        assertEquals(1, full.cardio.size)
        assertEquals(5200.0, full.cardio.single().distanceMeters)
        assertTrue(full.exercises.isEmpty())

        val empty = repo.startSession("Leer", t0.plus(5000.seconds))
        assertEquals(FinishResult.DISCARDED_EMPTY, repo.finish(empty, t0.plus(5100.seconds)))

        val s2 = repo.startSession("Mix", t0.plus(9000.seconds))
        val log = repo.addCardio(s2, CardioEntry("Rudern", 600), t0)
        repo.deleteCardio(repo.getFull(s2)!!.cardio.single { it.id == log })
        assertEquals(FinishResult.DISCARDED_EMPTY, repo.finish(s2, t0.plus(9100.seconds)))
        assertFailsWithIllegal { repo.addCardio(s2, CardioEntry("Laufen", 0), t0) }
        assertFailsWithIllegal { repo.addCardio(s2, CardioEntry("Laufen", 60, -1.0), t0) }
        assertFailsWithIllegal { repo.addCardio(s2, CardioEntry("Laufband", 60, inclinePercent = 41.0), t0) }
        assertFailsWithIllegal { repo.addCardio(s2, CardioEntry("Laufband", 60, kcal = 0), t0) }
    }

    private suspend fun cardio(name: String) = db.exerciseDao().insert(
        ExerciseEntity(name = name, equipment = Equipment.MACHINE, category = ExerciseCategory.CARDIO),
    )

    @Test
    fun cardioExerciseHasNoSetsAndLogSurvivesFinish() = runTest {
        val run = cardio("Laufband")
        val s = repo.startSession("T", t0)
        val se = repo.addExercise(s, run)
        assertTrue(sets(se).isEmpty(), "Cardio hat keine Sätze")
        assertEquals(false, isExerciseDone(repo.getFull(s)!!.exercises.single(), repo.getFull(s)!!.cardio))
        repo.addCardio(s, CardioEntry("Laufband", 1200, 3000.0, 2.5, 210, run), t0)
        val running = repo.getFull(s)!!
        assertTrue(isExerciseDone(running.exercises.single(), running.cardio))
        assertTrue(running.cardio.loose(running.exercises).isEmpty(), "steht schon bei der Übung")
        repo.updateSessionExercise(running.exercises.single().sessionExercise.copy(notes = "Intervalle"))
        assertEquals(FinishResult.SAVED, repo.finish(s, t0.plus(1300.seconds)))
        val log = repo.getFull(s)!!.cardio.single()
        assertEquals(listOf<Any?>(run, 2.5, 210, "Intervalle"), listOf(log.exerciseId, log.inclinePercent, log.kcal, log.notes))
        assertEquals(1, repo.getFull(s)!!.cardio.loose(repo.getFull(s)!!.exercises).size)
    }

    @Test
    fun swappingBetweenStrengthAndCardioAdjustsSets() = runTest {
        val bench = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val run = cardio("Laufband")
        val row = cardio("Rudergerät")
        val (s, se) = sessionWith(bench, 80.0)
        assertNull(repo.transferSets(se, run), "Sätze passen nicht zu Cardio")
        assertEquals(se, repo.swapExercise(se, run))
        assertTrue(sets(se).isEmpty())
        assertEquals(listOf(row), repo.alternatives(se).map { it.id })
        assertEquals(se, repo.swapExercise(se, bench))
        assertEquals(1, sets(se).size, "zurück zur Kraftübung gibt es wieder einen Satz")

        repo.addExercise(s, run)
        assertFalse(repo.linkSuperset(se), "kein Supersatz mit Cardio")

        // Erledigte Sätze bleiben bei der Kraftübung, Cardio kommt dahinter.
        db.sessionDao().updateSet(sets(se).single().copy(isCompleted = true))
        val target = repo.swapExercise(se, row)
        assertNotEquals(se, target)
        assertEquals(1, sets(se).size)
        assertTrue(sets(target).isEmpty())
    }

    @Test
    fun plannedCardioKeepsMinutesThroughCopyExportAndStart() = runTest {
        val run = cardio("Laufband")
        val bench = exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val program = programs.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val day = programs.getFull(program)!!.weeks.single().days.single().day
        val pe = programs.addExercise(day.id, run, ProgramGoal.HYPERTROPHY)
        programs.addExercise(day.id, bench, ProgramGoal.HYPERTROPHY)
        programs.updateCardio(pe, 35, "locker")
        assertEquals(1, programs.applySchemeToAll(program, null, SetScheme(4, 5, 5, 1, 60, ProgressionRule.LINEAR)), "nur die Kraftübung")
        programs.addWeek(program, copyLast = true)

        val json = de.gymtracker.data.program.ProgramJson.toJson(programs.export(program))
        val copy = programs.getFull(programs.import(de.gymtracker.data.program.ProgramJson.fromJson(json), t0))!!
        val planned = copy.weeks.flatMap { w -> w.days.flatMap { it.exercises } }.filter { it.exercise.id == run }
        assertEquals(listOf<Int?>(35, 35), planned.map { it.plannedExercise.cardioMinutes })
        assertTrue(planned.all { it.sets.isEmpty() })

        val session = repo.startFromDay(day.id, t0)
        val se = repo.getFull(session)!!.exercises.single { it.exercise.id == run }
        assertTrue(se.sets.isEmpty())
        assertEquals(35, repo.cardioTarget(se.sessionExercise.plannedExerciseId!!))
    }

    private suspend fun assertFailsWithIllegal(block: suspend () -> Unit) {
        try { block(); error("expected IllegalArgumentException") } catch (_: IllegalArgumentException) {}
    }

    @Test
    fun deletedSetComesBackWithItsDrops() = runTest {
        val (_, se) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0, 8)
        assertNotNull(repo.addDropSet(sets(se).single().id, se))
        val before = sets(se)
        val gone = repo.deleteSet(before.first())
        assertEquals(emptyList(), sets(se))
        repo.undoDelete(gone)
        assertEquals(before, sets(se))
    }

    @Test
    fun undoAfterTheWorkoutIsGoneDoesNothing() = runTest {
        val (s, se) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0)
        val gone = repo.deleteSessionExercise(db.sessionDao().getSessionExercise(se)!!)
        repo.discard(s)
        repo.undoDelete(gone)
        assertNull(db.sessionDao().getSessionExercise(se))
    }

    private suspend fun discardedWithOneDoneSet(start: Instant): Long {
        val s = repo.startSession("T", start)
        val se = repo.addExercise(s, exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST))
        repo.addSet(se)
        repo.updateSet(sets(se).first().copy(weightKg = 80.0, reps = 5, isCompleted = true, completedAt = start.plus(600.seconds)))
        repo.discard(s)
        assertNull(repo.getFull(s))
        return s
    }

    @Test
    fun discardedWorkoutContinuesAfterRestore() = runTest {
        val s = discardedWithOneDoneSet(t0)
        db.restoreFromTrash(db.trashDao().observe().first().single().id, t0.plus(900.seconds))
        assertEquals(s, repo.runningSessionId())
        assertEquals(2, repo.getFull(s)!!.exercises.single().sets.size)
    }

    @Test
    fun discardedWorkoutComesBackFinishedWhenAnotherOneRuns() = runTest {
        val s = discardedWithOneDoneSet(t0)
        val running = repo.startSession("Neu", t0.plus(700.seconds))
        db.restoreFromTrash(db.trashDao().observe().first().single().id, t0.plus(900.seconds))
        assertEquals(running, repo.runningSessionId())
        val full = repo.getFull(s)!!
        assertEquals(t0.plus(600.seconds), full.session.endedAt)
        assertEquals(1, full.exercises.single().sets.size)
    }

    @Test
    fun discardingAnEmptyWorkoutLeavesNothingInTheTrash() = runTest {
        val (s, _) = sessionWith(exercise("Bankdrücken", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST), 80.0)
        repo.discard(s)
        assertEquals(emptyList(), db.trashDao().observe().first())
    }

    @Test
    fun finishTextNamesOpenSets() {
        assertTrue("2 Sätze" in de.gymtracker.ui.training.finishText(2, anyDone = true))
        assertFalse("Papierkorb" in de.gymtracker.ui.training.finishText(2, anyDone = false))
    }
}
