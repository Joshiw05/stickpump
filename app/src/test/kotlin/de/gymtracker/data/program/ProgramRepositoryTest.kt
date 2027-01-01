package de.gymtracker.data.program

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.core.model.ProgramSource
import de.gymtracker.core.model.ProgressionRule
import de.gymtracker.core.program.SetScheme
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.repo.FinishResult
import de.gymtracker.data.repo.ImportException
import de.gymtracker.data.repo.ProgramRepository
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgramRepositoryTest {
    private lateinit var db: GymDatabase
    private lateinit var repo: ProgramRepository
    private lateinit var workouts: WorkoutRepository
    private val t0 = Instant.parse("2026-12-19T10:00:00Z")

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = ProgramRepository(db)
        workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun bench() = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(externalId = "bench", name = "Bankdrücken", equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
        listOf(ExerciseMuscleEntity(0, Muscle.CHEST, MuscleRole.PRIMARY), ExerciseMuscleEntity(0, Muscle.TRICEPS, MuscleRole.SECONDARY)),
    )

    private suspend fun curl() = db.exerciseDao().insertWithMuscles(
        ExerciseEntity(externalId = "curl", name = "Curl", equipment = Equipment.DUMBBELL, mechanic = Mechanic.ISOLATION),
        listOf(ExerciseMuscleEntity(0, Muscle.BICEPS, MuscleRole.PRIMARY)),
    )

    @Test
    fun templateSkipsMissingExercisesAndDeloadIsOptional() = runTest {
        val template = de.gymtracker.core.program.ProgramTemplates.byId("strength_531_4")!!
        // Nur zwei Übungen der Vorlage sind vorhanden.
        db.exerciseDao().insert(ExerciseEntity(externalId = "Barbell_Squat", name = "Kniebeuge", equipment = Equipment.BARBELL))
        db.exerciseDao().insert(ExerciseEntity(externalId = "Barbell_Deadlift", name = "Kreuzheben", equipment = Equipment.BARBELL))

        val (id, skipped) = repo.createFromTemplate(template, includeDeload = false, now = t0)
        val full = assertNotNull(repo.getFull(id))
        assertEquals(3, full.weeks.size)
        assertTrue(full.weeks.none { it.week.isDeload })
        assertFalse(full.program.isActive)
        val week1 = full.weeks.minByOrNull { it.week.weekIndex }!!
        assertEquals(4, week1.days.size)
        val squatDay = week1.days.first { it.day.name == "Kniebeuge-Tag" }
        assertEquals(listOf("Kniebeuge"), squatDay.exercises.map { it.exercise.name })
        assertEquals(listOf(0), squatDay.exercises.map { it.plannedExercise.position })
        assertEquals(listOf(5, 5, 5), squatDay.exercises.single().sets.sortedBy { it.position }.map { it.repsMin })
        assertEquals(ProgressionRule.NONE, squatDay.exercises.single().plannedExercise.progressionRule)
        assertTrue("Bankdrücken" in skipped && "Kniebeuge" !in skipped)
        assertEquals(skipped.size, skipped.toSet().size)
        assertTrue(full.program.notes.contains("Nicht gefunden und ausgelassen"))

        val (withDeload, _) = repo.createFromTemplate(template, includeDeload = true, now = t0)
        val weeks = repo.getFull(withDeload)!!.weeks.sortedBy { it.week.weekIndex }
        assertEquals(4, weeks.size)
        assertTrue(weeks.last().week.isDeload)
    }

    @Test
    fun createdProgramHasWeekAndDay() = runTest {
        val id = repo.createProgram("Mein Plan", ProgramGoal.HYPERTROPHY, t0)
        val full = assertNotNull(repo.getFull(id))
        assertEquals(1, full.weeks.size)
        assertEquals(listOf("Tag 1"), full.weeks.single().days.map { it.day.name })
    }

    @Test
    fun addExerciseUsesManualDefaults() = runTest {
        val id = repo.createProgram("P", ProgramGoal.STRENGTH, t0)
        val day = repo.getFull(id)!!.weeks.single().days.single().day.id
        repo.addExercise(day, bench(), ProgramGoal.STRENGTH)
        repo.addExercise(day, curl(), ProgramGoal.STRENGTH)
        val ex = repo.getFull(id)!!.weeks.single().days.single().exercises.sortedBy { it.plannedExercise.position }
        assertEquals(listOf(0, 1), ex.map { it.plannedExercise.position })
        for (e in ex) {
            // 2 Sätze, 8–12 Wdh., RIR 0, Pause 0, doppelte Progression (Wunsch des Nutzers).
            assertEquals(2, e.sets.size)
            assertTrue(e.sets.all { it.repsMin == 8 && it.repsMax == 12 && it.targetRir == 0 })
            assertEquals(0, e.plannedExercise.restSeconds)
            assertEquals(ProgressionRule.DOUBLE_PROGRESSION, e.plannedExercise.progressionRule)
        }
    }

    @Test
    fun applySchemeToAllKeepsSupersetsAndNotes() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        repo.addWeek(id, copyLast = false)
        val weeks = repo.getFull(id)!!.weeks.sortedBy { it.week.weekIndex }
        val d1 = weeks[0].days.single().day.id
        val pe = repo.addExercise(d1, bench(), ProgramGoal.HYPERTROPHY)
        repo.updateScheme(pe, SetScheme(4, 5, 5, 2, 180, ProgressionRule.LINEAR), supersetGroup = 2, notes = "eng")
        val curlId = curl()
        repo.addExercise(d1, curlId, ProgramGoal.HYPERTROPHY)
        val w2Day = repo.getFull(id)!!.weeks.sortedBy { it.week.weekIndex }[1].days.firstOrNull()?.day?.id
        if (w2Day != null) repo.addExercise(w2Day, curlId, ProgramGoal.HYPERTROPHY)
        val scheme = SetScheme(3, 10, 15, 1, 60, ProgressionRule.RIR_AUTOREGULATED)

        // Nur Woche 1.
        assertEquals(2, repo.applySchemeToAll(id, weeks[0].week.id, scheme))
        val all = repo.getFull(id)!!
        val w1 = all.weeks.first { it.week.id == weeks[0].week.id }.days.single().exercises
        assertTrue(w1.all { it.sets.size == 3 && it.plannedExercise.restSeconds == 60 && it.plannedExercise.progressionRule == ProgressionRule.RIR_AUTOREGULATED })
        val b = w1.first { it.plannedExercise.id == pe }
        assertEquals(2, b.plannedExercise.supersetGroup)
        assertEquals("eng", b.plannedExercise.notes)
        if (w2Day != null) {
            val w2 = all.weeks.first { it.week.id == weeks[1].week.id }.days.flatMap { it.exercises }
            assertTrue(w2.all { it.sets.size == 2 })
            // Ganzer Plan.
            assertEquals(3, repo.applySchemeToAll(id, null, scheme))
        }
    }

    @Test
    fun updateSchemeRewritesSets() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val day = repo.getFull(id)!!.weeks.single().days.single().day.id
        val pe = repo.addExercise(day, bench(), ProgramGoal.HYPERTROPHY)
        repo.updateScheme(pe, SetScheme(5, 4, 6, 1, 200, ProgressionRule.LINEAR), supersetGroup = 1, notes = "Pause im Top")
        val e = repo.getFull(id)!!.weeks.single().days.single().exercises.single()
        assertEquals(5, e.sets.size)
        assertTrue(e.sets.all { it.repsMin == 4 && it.repsMax == 6 && it.targetRir == 1 })
        assertEquals(200, e.plannedExercise.restSeconds)
        assertEquals(1, e.plannedExercise.supersetGroup)
        assertEquals("Pause im Top", e.plannedExercise.notes)
    }

    @Test
    fun moveAndDeleteKeepPositionsContiguous() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val day = repo.getFull(id)!!.weeks.single().days.single().day.id
        val a = repo.addExercise(day, bench(), ProgramGoal.HYPERTROPHY)
        val b = repo.addExercise(day, curl(), ProgramGoal.HYPERTROPHY)
        repo.moveExercise(day, b, -1)
        assertEquals(listOf(b, a), orderOf(id))
        repo.moveExercise(day, b, -1) // schon oben: keine Änderung
        assertEquals(listOf(b, a), orderOf(id))
        repo.deleteExercise(day, b)
        val left = repo.getFull(id)!!.weeks.single().days.single().exercises.single()
        assertEquals(a, left.plannedExercise.id)
        assertEquals(0, left.plannedExercise.position)
    }

    private suspend fun orderOf(id: Long) = repo.getFull(id)!!.weeks.single().days.single().exercises
        .sortedBy { it.plannedExercise.position }.map { it.plannedExercise.id }

    @Test
    fun movingADayKeepsItsExercisesAndTheOrderContiguous() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val first = repo.getFull(id)!!.weeks.single().days.single().day
        val pe = repo.addExercise(first.id, bench(), ProgramGoal.HYPERTROPHY)
        repo.addDay(first.weekId, "Tag 2")
        repo.addDay(first.weekId, "Tag 3")
        suspend fun days() = repo.getFull(id)!!.weeks.single().days.sortedBy { it.day.dayIndex }

        repo.moveDay(first.weekId, first.id, 2)
        assertEquals(listOf("Tag 2", "Tag 3", "Tag 1"), days().map { it.day.name })
        assertEquals(listOf(0, 1, 2), days().map { it.day.dayIndex })
        assertEquals(pe, days().last().exercises.single().plannedExercise.id)
        repo.moveDay(first.weekId, first.id, 1) // schon unten: keine Änderung
        assertEquals(listOf("Tag 2", "Tag 3", "Tag 1"), days().map { it.day.name })
    }

    @Test
    fun weeksAndDaysCanBeAddedCopiedAndDeleted() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        val day = repo.getFull(id)!!.weeks.single().days.single().day
        repo.addExercise(day.id, bench(), ProgramGoal.HYPERTROPHY)
        repo.addDay(day.weekId, "Tag 2")

        val w2 = repo.addWeek(id, copyLast = true)
        val full = repo.getFull(id)!!
        assertEquals(listOf(0, 1), full.weeks.map { it.week.weekIndex }.sorted())
        val copied = full.weeks.first { it.week.id == w2 }
        assertEquals(listOf("Tag 1", "Tag 2"), copied.days.sortedBy { it.day.dayIndex }.map { it.day.name })
        assertEquals(1, copied.days.sumOf { it.exercises.size })

        val w3 = repo.addWeek(id, copyLast = false)
        assertEquals(1, repo.getFull(id)!!.weeks.first { it.week.id == w3 }.days.size)

        assertTrue(repo.deleteWeek(id, w2))
        assertEquals(listOf(0, 1), repo.getFull(id)!!.weeks.map { it.week.weekIndex }.sorted())
        val firstWeek = repo.getFull(id)!!.weeks.minBy { it.week.weekIndex }.week
        repo.deleteWeek(id, repo.getFull(id)!!.weeks.maxBy { it.week.weekIndex }.week.id)
        assertFalse(repo.deleteWeek(id, firstWeek.id), "letzte Woche darf nicht gelöscht werden")

        repo.deleteDay(day.weekId, day.id)
        assertEquals(listOf(0), repo.getFull(id)!!.weeks.single().days.map { it.day.dayIndex })
    }

    @Test
    fun exportImportRoundtripPreservesStructure() = runTest {
        val id = repo.createProgram("Upper/Lower", ProgramGoal.POWERBUILDING, t0)
        repo.setFocus(id, setOf(Muscle.CHEST))
        val day = repo.getFull(id)!!.weeks.single().days.single().day.id
        val pe = repo.addExercise(day, bench(), ProgramGoal.POWERBUILDING)
        repo.updateScheme(pe, SetScheme(4, 5, 8, 2, 150, ProgressionRule.RIR_AUTOREGULATED), 2, "n")
        repo.addExercise(day, curl(), ProgramGoal.POWERBUILDING)

        val file = repo.export(id)
        val json = ProgramJson.toJson(file)
        assertEquals(file, ProgramJson.fromJson(json))

        val importedId = repo.import(ProgramJson.fromJson(json), t0.plus(10.seconds))
        val a = repo.getFull(id)!!
        val b = repo.getFull(importedId)!!
        assertEquals(ProgramSource.IMPORTED, b.program.source)
        assertFalse(b.program.isActive)
        assertEquals(listOf(Muscle.CHEST), b.focus.map { it.muscle })
        assertEquals(repo.export(id).copy(), repo.export(importedId))
        assertEquals(a.weeks.single().days.single().exercises.size, b.weeks.single().days.single().exercises.size)
        // Bestehende Übungen wiederverwendet statt dupliziert
        assertEquals(2, db.exerciseDao().count())
    }

    @Test
    fun importCreatesUnknownExercisesAsCustomAndMatchesByName() = runTest {
        val existing = db.exerciseDao().insert(ExerciseEntity(name = "Kniebeuge", equipment = Equipment.BARBELL))
        val json = """
        {"formatVersion":1,"name":"Fremdplan","goal":"STRENGTH","weeks":[{"days":[{"name":"A","exercises":[
          {"exercise":{"name":"kniebeuge","equipment":"BARBELL","primary":["QUADS"],"secondary":[]},"sets":[{"repsMin":5,"repsMax":5}]},
          {"exercise":{"name":"Neue Maschine","equipment":"MACHINE","primary":["LATS","LATS"],"secondary":["LATS","BICEPS"]},"sets":[{"repsMin":8,"repsMax":12,"targetRir":2}]}
        ]}]}]}
        """.trimIndent()
        val id = repo.import(ProgramJson.fromJson(json), t0)
        val ex = repo.getFull(id)!!.weeks.single().days.single().exercises.sortedBy { it.plannedExercise.position }
        assertEquals(existing, ex[0].exercise.id)
        val created = db.exerciseDao().getWithMuscles(ex[1].exercise.id)!!
        assertTrue(created.exercise.isCustom)
        assertEquals(listOf(Muscle.LATS), created.primary)
        assertEquals(listOf(Muscle.BICEPS), created.secondary)
        assertEquals(Equipment.MACHINE, created.exercise.equipment)
    }

    @Test
    fun importRejectsInvalidAndDoesNotWrite() = runTest {
        val bad = ProgramJson.fromJson("""{"formatVersion":1,"name":"X","goal":"STRENGTH","weeks":[{"days":[{"name":"A","exercises":[
            {"exercise":{"name":"E","equipment":"BARBELL","primary":[],"secondary":[]},"sets":[{"repsMin":10,"repsMax":3}]}]}]}]}""")
        val ex = assertFailsWith<ImportException> { repo.import(bad, t0) }
        assertTrue(ex.errors.single().contains("Wiederholungen"))
        assertEquals(0, db.programDao().observePrograms(false).first().size)
        assertFailsWith<ProgramJson.ParseException> { ProgramJson.fromJson("kein json") }
        assertFailsWith<ProgramJson.ParseException> { ProgramJson.fromJson("""{"weeks":"x"}""") }
    }

    /** Dieser Wochentag in der Woche ab Montag, 2. März 2026. */
    private fun on(d: DayOfWeek, week: Int = 0) = LocalDate(2026, 3, 2 + d.ordinal + 7 * week)

    private suspend fun train(dayId: Long, date: LocalDate): Long {
        val start = date.atTime(18, 0).toInstant(TimeZone.currentSystemDefault())
        val s = workouts.startFromDay(dayId, start)
        workouts.getFull(s)!!.exercises.flatMap { it.sets }.forEach { workouts.updateSet(it.copy(weightKg = 60.0, reps = 8, isCompleted = true)) }
        assertEquals(FinishResult.SAVED, workouts.finish(s, start.plus(1800.seconds)))
        return s
    }

    @Test
    fun dayOnTwoWeekdaysStaysInTheWeekUntilTheCalendarWeekEnds() = runTest {
        val id = repo.createProgram("Woche", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val chest = week.days.single().day.id
        val back = repo.addDay(week.week.id, "Rücken")
        val bench = bench()
        for (d in listOf(chest, back)) repo.addExercise(d, bench, ProgramGoal.HYPERTROPHY)
        repo.addWeek(id, copyLast = true)
        repo.setActive(id)
        val own = { _: Long -> mapOf(0 to setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY), 1 to setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)) }
        train(chest, on(DayOfWeek.TUESDAY))
        train(back, on(DayOfWeek.WEDNESDAY))
        val fri = assertNotNull(repo.nextDay(on(DayOfWeek.FRIDAY), own))
        assertEquals(chest, fri.dayId)
        assertEquals(1, fri.weekNumber)
        assertTrue(fri.scheduledToday)
        train(chest, on(DayOfWeek.FRIDAY))
        train(back, on(DayOfWeek.SATURDAY))
        val sun = assertNotNull(repo.nextDay(on(DayOfWeek.SUNDAY), own))
        assertEquals(2, sun.weekNumber)
        assertEquals("Tag 1" to DayOfWeek.TUESDAY, sun.dayName to sun.scheduledOn)
        assertFalse(sun.scheduledToday)
    }

    @Test
    fun daysWithTheSameNameShareTheLastOrder() = runTest {
        val id = repo.createProgram("Woche", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val tue = week.days.single().day
        repo.renameDay(tue, "Di · Brust")
        val fri = repo.addDay(week.week.id, "Fr · Brust")
        val legs = repo.addDay(week.week.id, "So · Beine")
        val bench = bench()
        for (d in listOf(tue.id, fri, legs)) repo.addExercise(d, bench, ProgramGoal.HYPERTROPHY)
        val done = train(tue.id, on(DayOfWeek.TUESDAY))
        val names = workouts.getFull(done)!!.exercises.map { it.exercise.name }
        val again = workouts.startFromDay(fri, on(DayOfWeek.FRIDAY).atTime(18, 0).toInstant(TimeZone.currentSystemDefault()))
        assertEquals(names, workouts.lastOrderOfDay(fri, again))
        workouts.discard(again)
        val other = workouts.startFromDay(legs, on(DayOfWeek.SUNDAY).atTime(18, 0).toInstant(TimeZone.currentSystemDefault()))
        assertEquals(emptyList(), workouts.lastOrderOfDay(legs, other))
    }

    @Test
    fun nextDayFollowsWeekday() = runTest {
        val id = repo.createProgram("OK/UK", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val d1 = week.days.single().day
        val d2 = repo.addDay(week.week.id, "Tag 2")
        repo.setActive(id)
        // Standard bei 2 Tagen: Mo, Do
        val thu = assertNotNull(repo.nextDay(on(DayOfWeek.THURSDAY)))
        assertEquals(d2, thu.dayId)
        assertTrue(thu.scheduledToday)
        val tue = assertNotNull(repo.nextDay(on(DayOfWeek.TUESDAY)))
        assertEquals(d2, tue.dayId, "Ruhetag: nächster geplanter Tag")
        assertTrue(!tue.scheduledToday)
        // Eigene Zuordnung: Tag 1 auf Dienstag
        val custom = assertNotNull(repo.nextDay(on(DayOfWeek.TUESDAY)) { mapOf(0 to setOf(DayOfWeek.TUESDAY)) })
        assertEquals(d1.id, custom.dayId)
        assertEquals(setOf(DayOfWeek.TUESDAY), custom.weekdays[d1.id])
    }

    @Test
    fun weekdayPrefixInDayNameDefinesScheduleAndIsHiddenInNames() = runTest {
        val id = repo.createProgram("Woche", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val d1 = week.days.single().day
        repo.renameDay(d1, "Di · Brust Workout")
        val d2 = repo.addDay(week.week.id, "Sa · Beine Workout")
        repo.setActive(id)
        val tue = assertNotNull(repo.nextDay(on(DayOfWeek.TUESDAY)))
        assertEquals(d1.id, tue.dayId)
        assertEquals("Brust Workout", tue.dayName)
        assertTrue(tue.scheduledToday)
        assertEquals(listOf(d1.id to "Brust Workout", d2 to "Beine Workout"), tue.weekDays)
        // Sonntag: kein Trainingstag, nächster geplanter ist der Dienstag der neuen Woche (Reihenfolge ab Sonntag: Di)
        val sun = assertNotNull(repo.nextDay(on(DayOfWeek.SUNDAY)))
        assertEquals(d1.id, sun.dayId)
        assertTrue(!sun.scheduledToday)
    }

    @Test
    fun scheduledDayAlreadyDoneTodayIsNotShownAsToday() = runTest {
        val id = repo.createProgram("Woche", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val d1 = week.days.single().day
        repo.renameDay(d1, "Di · Brust")
        val d2 = repo.addDay(week.week.id, "So · Beine")
        repo.addExercise(d2, bench(), ProgramGoal.HYPERTROPHY)
        repo.setActive(id)
        val sun = assertNotNull(repo.nextDay(on(DayOfWeek.SUNDAY)))
        assertEquals(d2, sun.dayId)
        assertTrue(sun.scheduledToday)
        val s = workouts.startFromDay(d2, t0)
        workouts.getFull(s)!!.exercises.single().sets.forEach { workouts.updateSet(it.copy(weightKg = 60.0, reps = 8, isCompleted = true)) }
        assertEquals(FinishResult.SAVED, workouts.finish(s, t0.plus(1800.seconds)))
        // Sonntag-Training ist erledigt: Vorschlag ist das nächste der Reihenfolge, aber nicht "heute".
        val after = assertNotNull(repo.nextDay(on(DayOfWeek.SUNDAY)))
        assertEquals(d1.id, after.dayId)
        assertTrue(!after.scheduledToday)
    }

    @Test
    fun nextDayCyclesAndStartFromDayCreatesPlannedSession() = runTest {
        val id = repo.createProgram("PPL", ProgramGoal.HYPERTROPHY, t0)
        val week = repo.getFull(id)!!.weeks.single()
        val d1 = week.days.single().day
        val d2 = repo.addDay(week.week.id, "Tag 2")
        val pe = repo.addExercise(d1.id, bench(), ProgramGoal.HYPERTROPHY)
        repo.addExercise(d2, curl(), ProgramGoal.HYPERTROPHY)
        repo.updateScheme(pe, SetScheme(3, 6, 10, 2, 150, ProgressionRule.DOUBLE_PROGRESSION), null, "")

        assertNull(repo.nextDay(), "ohne aktiven Plan kein nächster Tag")
        repo.setActive(id)
        val next = assertNotNull(repo.nextDay())
        assertEquals(d1.id, next.dayId)
        assertEquals(listOf(d1.id to "Tag 1", d2 to "Tag 2"), next.weekDays)

        val s = workouts.startFromDay(d1.id, t0)
        val full = assertNotNull(workouts.getFull(s))
        assertEquals("Tag 1", full.session.name)
        assertEquals(d1.id, full.session.programDayId)
        val ex = full.exercises.single()
        assertEquals(3, ex.sets.size)
        assertTrue(ex.sets.all { !it.isCompleted && it.reps == 6 && it.rir == 2 })
        assertEquals(pe, ex.sessionExercise.plannedExerciseId)
        // Zweiter Start liefert dieselbe laufende Session
        assertEquals(s, workouts.startFromDay(d2, t0.plus(1.seconds)))

        ex.sets.forEach { workouts.updateSet(it.copy(weightKg = 80.0, reps = 9, isCompleted = true)) }
        assertEquals(FinishResult.SAVED, workouts.finish(s, t0.plus(3000.seconds)))
        assertEquals(d2, repo.nextDay()!!.dayId)

        // Nächstes Training: doppelte Progression, 3×9 bei 6–10 → gleiches Gewicht, eine Wdh. mehr
        val s2 = workouts.startFromDay(d1.id, t0.plus(86_400.seconds))
        val sets2 = workouts.getFull(s2)!!.exercises.single().sets
        assertTrue(sets2.all { it.weightKg == 80.0 && it.reps == 10 }, sets2.toString())
    }

    @Test
    fun repsAreClampedToPlannedRangeWhenPrefilling() = runTest {
        val id = repo.createProgram("P", ProgramGoal.STRENGTH, t0)
        val day = repo.getFull(id)!!.weeks.single().days.single().day.id
        val ex = bench()
        val pe = repo.addExercise(day, ex, ProgramGoal.STRENGTH)
        // Letzte Leistung mit 15 Wdh. (außerhalb des Plans 8-12)
        val s0 = workouts.startSession("old", t0)
        workouts.addExercise(s0, ex)
        val set = workouts.getFull(s0)!!.exercises.single().sets.single()
        workouts.updateSet(set.copy(weightKg = 50.0, reps = 15, isCompleted = true))
        workouts.finish(s0, t0.plus(100.seconds))

        val s = workouts.startFromDay(day, t0.plus(1000.seconds))
        val sets = workouts.getFull(s)!!.exercises.single().sets
        assertTrue(sets.all { it.reps == 12 && it.weightKg == 50.0 })
        assertNotNull(pe)
    }

    @Test
    fun duplicateAndArchiveViaRepository() = runTest {
        val id = repo.createProgram("P", ProgramGoal.HYPERTROPHY, t0)
        repo.setActive(id)
        val copy = repo.duplicate(id, "P Kopie", t0.plus(5.seconds))
        assertFalse(repo.getFull(copy)!!.program.isActive)
        repo.setArchived(id, true)
        assertFalse(repo.getFull(id)!!.program.isActive)
        repo.delete(copy)
        assertNull(repo.getFull(copy))
    }
}
