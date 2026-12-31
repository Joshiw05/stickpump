package de.gymtracker.core.watch

import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchClientTest {
    private val start = 1_000_000L

    private fun exercises(preview: Boolean) = List(2) { e ->
        WatchExercise(
            id = if (preview) WatchIds.exercise(e) else 10L + e,
            exerciseId = 100L + e,
            name = "Übung $e",
            sets = List(2) { s -> WatchSet(if (preview) WatchIds.set(e, s) else 10L * (e + 1) + s, weightKg = 60.0, reps = 8) },
        )
    }

    private val idle = WatchState(days = listOf(WatchDay(7, "Push", exercises = exercises(preview = true))))
    private val running = WatchState(workout = WatchWorkout(start, "Push", locker = "42", restEnabled = true, exercises = exercises(preview = false)))

    private fun log(id: String, exercise: Long, set: Long, reps: Int = 9, workout: Long = start) =
        WatchEvent.LogSet(id, workout, start + 5_000, exercise, set, 100, SetType.WORKING, 62.5, reps, 2)

    @Test
    fun wholeWorkoutWithoutPhone() {
        val client = WatchClient(snapshot = idle).send(
            WatchEvent.Start("a", start, 7),
            log("b", WatchIds.exercise(1), WatchIds.set(1, 0)),
            WatchEvent.Locker("c", start, "A12"),
        )
        val workout = assertNotNull(client.view()?.workout)
        assertEquals("Push", workout.name)
        assertEquals(WatchSet(WatchIds.set(1, 0), SetType.WORKING, 62.5, 9, 2, done = true), workout.exercises[1].sets[0])
        assertEquals(1, workout.exercises.flatMap { it.sets }.count { it.done })

        val finished = assertNotNull(client.send(WatchEvent.Finish("d", start, start + 60_000)).finishedToShow(start + 61_000))
        assertEquals("A12", finished.locker)
        assertEquals(1, finished.workingSets)
        assertEquals(562.5, finished.tonnageKg)
    }

    /** Das Handy hat den Start verarbeitet und echte IDs vergeben, der Satz ist noch unterwegs und nennt die Platzhalter. */
    @Test
    fun placeholdersStillMatchAfterPhoneAssignedIds() {
        val client = WatchClient(snapshot = idle)
            .send(WatchEvent.Start("a", start, 7), log("b", WatchIds.exercise(1), WatchIds.set(1, 1)))
            .received(running.copy(applied = listOf("a")))
        assertEquals(listOf("b"), client.outbox.map { it.id })
        assertEquals(listOf(false, true), client.view()!!.workout!!.exercises[1].sets.map { it.done })
    }

    @Test
    fun confirmedEventsLeaveTheOutbox() {
        val client = WatchClient(snapshot = running).send(log("a", 10, 10), log("b", 10, 11))
        val confirmed = client.received(running.copy(applied = listOf("x", "a")))
        assertEquals(listOf("b"), confirmed.outbox.map { it.id })
        assertTrue(confirmed.received(running.copy(applied = listOf("a", "b"))).outbox.isEmpty())
    }

    @Test
    fun eventsOfAnotherWorkoutChangeNothing() {
        assertEquals(running, WatchClient(snapshot = running).send(log("a", 10, 10, workout = 5)).view())
    }

    @Test
    fun reopenAndRestSwitch() {
        val client = WatchClient(snapshot = running).send(
            log("a", 10, 10),
            WatchEvent.Rest("b", start, WatchRest(90, start + 90_000)),
            WatchEvent.ReopenSet("c", start, 10, 10),
        )
        assertEquals(0, client.view()!!.workout!!.exercises.flatMap { it.sets }.count { it.done })
        assertNotNull(client.view()!!.workout!!.rest)
        assertNull(client.send(WatchEvent.RestEnabled("d", start, false)).view()!!.workout!!.rest)
    }

    @Test
    fun emptyWorkoutHasNoSummary() {
        val client = WatchClient(snapshot = running).send(WatchEvent.Finish("a", start, start + 1_000))
        assertNull(client.view()!!.workout)
        assertNull(client.finishedToShow(start + 2_000))
    }

    @Test
    fun summaryDisappearsAfterDismissOrAnHour() {
        val done = WatchFinished(start, start + 60_000, "Push", 3, 900.0, "42")
        val client = WatchClient(snapshot = WatchState(finished = done))
        assertEquals(done, client.finishedToShow(start + 61_000))
        assertNull(client.copy(dismissed = start).finishedToShow(start + 61_000))
        assertNull(client.finishedToShow(start + 60_000 + WatchClient.FINISHED_VISIBLE_MS))
    }

    @Test
    fun currentExerciseMovesOnWhenDone() {
        val w = running.workout!!
        assertEquals(10, WatchFlow.current(w, null)?.id)
        assertEquals(11, WatchFlow.current(w, 11)?.id)
        fun finish(id: Long) = w.copy(exercises = w.exercises.map { e -> if (e.id == id) e.copy(sets = e.sets.map { it.copy(done = true) }) else e })
        assertEquals(11, WatchFlow.current(finish(10), 10)?.id)
        // Letzte Übung zuerst erledigt: zurück zur offenen.
        assertEquals(10, WatchFlow.current(finish(11), 11)?.id)
    }

    @Test
    fun restOnlyWhenSwitchedOn() {
        val w = running.workout!!
        val done = w.copy(exercises = w.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = it.id == 10L) }) })
        assertEquals(WatchRest(120, start + 120_000), WatchFlow.afterSet(running, done, 10, start).rest)
        assertNull(WatchFlow.afterSet(running, done.copy(restEnabled = false), 10, start).rest)
    }

    @Test
    fun weightStepsAreHalfAKilo() {
        assertEquals(60.5, WatchFlow.step(60.0, up = true))
        assertEquals(59.5, WatchFlow.step(60.0, up = false))
        assertEquals(61.5, WatchFlow.step(61.25, up = true))
        assertEquals(61.0, WatchFlow.step(61.25, up = false))
        assertEquals(0.0, WatchFlow.step(0.0, up = false))
        val lb = WatchFlow.step(WeightUnit.LB.toKg(135.0), up = true, WeightUnit.LB)
        assertEquals("136", WeightUnit.LB.format(lb))
    }

    @Test
    fun editingAPendingSetKeepsOneEvent() {
        // Ohne Handy gestartet: Der Satz läuft noch unter der Platzhalter-ID.
        var client = WatchClient(snapshot = idle).start(7, start)
        val exercise = client.view()!!.workout!!.exercises[0]
        client = client.log(exercise, exercise.sets[0], 60.0, 8, 2, start + 1_000)
        val done = client.view()!!.workout!!.exercises[0]
        val edited = client.edit(done, done.sets[0], 57.5, 10, 1, start + 9_000)
        assertEquals(client.outbox.size, edited.outbox.size)
        val event = edited.outbox.filterIsInstance<WatchEvent.LogSet>().single()
        assertEquals(start + 1_000, event.atMs)
        assertNotEquals(client.outbox.filterIsInstance<WatchEvent.LogSet>().single().id, event.id)
        assertEquals(WatchSet(done.sets[0].id, SetType.WORKING, 57.5, 10, 1, done = true), edited.view()!!.workout!!.exercises[0].sets[0])
    }

    @Test
    fun editingAConfirmedSetSendsItAgain() {
        val w = running.workout!!
        val exercise = w.exercises[0].copy(sets = w.exercises[0].sets.map { it.copy(done = true) })
        val state = running.copy(workout = w.copy(rest = WatchRest(60, start + 60_000), exercises = listOf(exercise, w.exercises[1])))
        val edited = WatchClient(snapshot = state).edit(exercise, exercise.sets[0], 70.0, 5, null, start)
        assertEquals(1, edited.outbox.size)
        assertEquals(70.0, edited.view()!!.workout!!.exercises[0].sets[0].weightKg)
        assertEquals(state.workout!!.rest, edited.view()!!.workout!!.rest)
    }

    @Test
    fun addedSetIsLoggedEditedAndTakenBack() {
        val at = 1_800_000_000_000L
        val exercise = running.workout!!.exercises[0]
        val extra = WatchFlow.extraSet(exercise, at)
        assertEquals(60.0 to 8, extra.weightKg to extra.reps)
        val logged = WatchClient(snapshot = running).log(exercise, extra, 50.0, 12, 1, at + 9_000)
        assertEquals(at, (logged.outbox.first() as WatchEvent.LogSet).atMs)
        fun WatchClient.sets() = view()!!.workout!!.exercises[0].sets
        assertEquals(3, logged.sets().size)
        assertEquals(50.0, logged.sets().last().weightKg)
        val edited = logged.edit(exercise, logged.sets().last(), 45.0, 12, 1, at + 10_000)
        assertEquals(listOf(60.0, 60.0, 45.0), edited.sets().map { it.weightKg })
        // Das Handy hat den Satz schon, die Bestätigung fehlt noch: nicht doppelt zeigen.
        val withRow = running.workout!!.let { w ->
            w.copy(exercises = listOf(exercise.copy(sets = exercise.sets + WatchSet(99, weightKg = 50.0, reps = 12, done = true, doneAtMs = at)), w.exercises[1]))
        }
        assertEquals(3, logged.received(running.copy(workout = withRow)).sets().size)
        val undo = WatchUndo(start, exercise.id, extra.id)
        assertEquals(2, logged.reopen(undo).sets().size)
        assertEquals(2, WatchClient(snapshot = running.copy(workout = withRow)).reopen(undo).sets().size)
    }

    @Test
    fun setTypeCanBeChanged() {
        val exercise = running.workout!!.exercises[0]
        var client = WatchClient(snapshot = running).log(exercise, exercise.sets[0], 60.0, 8, null, start)
        client = client.log(exercise, exercise.sets[1], 45.0, 10, null, start + 1, SetType.DROP)
        val drop = client.view()!!.workout!!.exercises[0].sets[1]
        assertEquals(SetType.DROP to exercise.sets[0].id, drop.type to drop.parentId)
        client = client.edit(exercise, drop, 45.0, 10, null, start + 2, SetType.WARMUP)
        assertEquals(SetType.WARMUP to null, client.view()!!.workout!!.exercises[0].sets[1].let { it.type to it.parentId })
    }

    @Test
    fun addedSetsWaitAtTheEnd() {
        val exercise = running.workout!!.exercises[0]
        val at = 1_700_000_000_000L // wie auf der Uhr: ein echter Zeitpunkt, daran erkennt man neue Sätze
        var client = WatchClient(snapshot = running).addSet(exercise, at)
        fun sets() = client.view()!!.workout!!.exercises[0].sets
        assertEquals(exercise.sets.size + 1, sets().size)
        assertEquals(exercise.sets[0], WatchFlow.nextSet(client.view()!!.workout!!.exercises[0]))
        assertTrue(client.outbox.isEmpty())
        assertEquals(client, WatchCodec.client(WatchCodec.encode(client)))
        assertEquals(exercise.sets.size, client.removeSet(client.view()!!.workout!!.exercises[0], sets().last()).view()!!.workout!!.exercises[0].sets.size)
        client = client.log(exercise, sets().last(), 60.0, 8, null, at + 1)
        assertTrue(client.added.isEmpty())
        assertEquals(exercise.sets.size + 1, sets().size)
        assertTrue(sets().last().done)
    }

    @Test
    fun setsAreAddedAndRemovedOnThePhone() {
        val at = 1_700_000_000_000L
        val exercise = running.workout!!.exercises[0]
        var client = WatchClient(snapshot = running.copy(setEditing = true)).addSet(exercise, at)
        fun first() = client.view()!!.workout!!.exercises[0]
        assertEquals(at, (client.outbox.single() as WatchEvent.AddSet).atMs)
        assertEquals(exercise.sets.size + 1, first().sets.size)
        assertEquals(client, WatchCodec.client(WatchCodec.encode(client)))
        client = client.removeSet(first(), exercise.sets[0])
        assertEquals(exercise.sets[0].id, (client.outbox.last() as WatchEvent.RemoveSet).set)
        assertEquals(exercise.sets.size, first().sets.size)
        // Der letzte Satz bleibt.
        val single = first().copy(sets = first().sets.take(1))
        assertEquals(client, client.removeSet(single, single.sets[0]))
        // Ältere Handy-App: geplante Sätze lassen sich nicht löschen.
        val old = WatchClient(snapshot = running)
        assertEquals(old, old.removeSet(exercise, exercise.sets[0]))
    }

    @Test
    fun keypadText() {
        fun type(keys: String, decimal: Boolean = true) = keys.fold("") { text, key -> WatchFlow.typed(text, key, decimal) }
        assertEquals("82,5", type("82,5"))
        assertEquals("100,25", type("100,259"))
        assertEquals("0,5", type(",5"))
        assertEquals("5", type("05"))
        assertEquals("123", type("1234"))
        assertEquals("12", type("1,2", decimal = false))
        assertEquals("8,5", type("8,,5"))
        assertEquals(82.5, WeightUnit.KG.parse("82,5"))
        assertEquals(8.0, WeightUnit.KG.parse("8,"))
    }

    @Test
    fun actionsRunAWorkout() {
        var client = WatchClient(snapshot = running)
        fun first() = client.view()!!.workout!!.exercises[0].let { it to WatchFlow.nextSet(it)!! }
        val (exercise, set) = first()
        client = client.log(exercise, set, 62.5, 9, 1, start)
        assertEquals(WatchRest(120, start + 120_000), client.view()!!.workout!!.rest)
        client = client.extendRest(30, start + 1_000)
        assertEquals(WatchRest(150, start + 150_000), client.view()!!.workout!!.rest)
        client = client.reopen(WatchUndo(start, exercise.id, set.id))
        assertEquals(set.id, first().second.id)
        assertNull(client.view()!!.workout!!.rest)
        // Zurücknehmen in einem anderen Training ändert nichts.
        assertEquals(client, client.reopen(WatchUndo(5, exercise.id, set.id)))
        client = client.setLocker(" 7 ").log(exercise, set, 62.5, 9, 1, start).finish(start + 9_000)
        assertEquals("7", client.finishedToShow(start + 9_000)?.locker)
        assertEquals(client, WatchCodec.client(WatchCodec.encode(client)))
        // Nach dem Ende laufen Eingaben ins Leere.
        assertEquals(client, client.endRest().setRestEnabled(true).finish(start + 9_500))
    }

    @Test
    fun startNeedsAnOfferedDayAndNoRunningWorkout() {
        val client = WatchClient(snapshot = idle)
        assertEquals(client, client.start(99, start))
        val started = client.start(7, start)
        assertEquals(start, started.view()?.workout?.startedAtMs)
        assertEquals(started, started.start(7, start + 1))
    }

    @Test
    fun codecKeepsEverythingAndIgnoresUnknownFields() {
        val outbox = WatchOutbox(
            3,
            listOf(
                WatchEvent.Start("a", start, 7), log("b", 1, 2), WatchEvent.ReopenSet("c", start, 1, 2),
                WatchEvent.Rest("d", start, null), WatchEvent.RestEnabled("e", start, true), WatchEvent.Locker("f", start, null),
                WatchEvent.Finish("g", start, start + 1), WatchEvent.Vitals("h", start, WorkoutVitals(5, listOf(90, 0, 120), 55.5)),
            ),
        )
        assertEquals(outbox, WatchCodec.outbox(WatchCodec.encode(outbox)))
        assertEquals(running, WatchCodec.state(WatchCodec.encode(running)))
        assertEquals(WatchState(showRir = true), WatchCodec.state("""{"showRir":true,"later":{"x":1}}"""))
        assertNull(WatchCodec.outbox("""{"events":[{"event":"unknown","id":"x"}]}"""))
        assertNull(WatchCodec.state("kaputt"))
    }
}

class WorkoutVitalsTest {
    @Test
    fun averagesPerStepAndKeepsGaps() {
        val r = VitalsRecorder(startedAtMs = 0)
        r.heartRate(1_000, 100.0)
        r.heartRate(4_000, 110.0)
        r.heartRate(16_000, 130.0)
        r.heartRate(17_000, 0.0) // Messfehler
        r.calories(12.0)
        val v = r.snapshot()
        assertEquals(listOf(105, 0, 0, 130), v.bpm)
        assertEquals(118, v.averageBpm)
        assertEquals(130, v.maxBpm)
        assertEquals(12.0, v.kcal)
    }

    @Test
    fun lookingInBetweenDoesNotChangeTheAverage() {
        val r = VitalsRecorder(startedAtMs = 0)
        r.heartRate(1_000, 100.0)
        assertEquals(listOf(100), r.snapshot().bpm)
        r.heartRate(2_000, 120.0)
        assertEquals(listOf(110), r.snapshot().bpm)
    }

    @Test
    fun continuesAfterRestartOfTheWatchApp() {
        val r = VitalsRecorder(0, WorkoutVitals(5, listOf(100), 10.0))
        assertEquals(10.0, r.snapshot().kcal)
        r.heartRate(6_000, 120.0)
        r.calories(5.0)
        assertEquals(WorkoutVitals(5, listOf(100, 120), 15.0), r.snapshot())
    }

    @Test
    fun stopsAtTheLimit() {
        val r = VitalsRecorder(0)
        r.heartRate(5 * 3600 * 1000L, 100.0)
        assertTrue(r.snapshot().isEmpty)
    }
}
