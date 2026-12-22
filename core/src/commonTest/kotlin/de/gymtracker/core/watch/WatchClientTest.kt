package de.gymtracker.core.watch

import de.gymtracker.core.model.SetType
import kotlin.test.Test
import kotlin.test.assertEquals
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
            weights = listOf(57.5, 60.0, 62.5),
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
    fun weightStepsFollowTheGym() {
        val weights = listOf(57.5, 60.0, 65.0)
        assertEquals(65.0, WatchFlow.step(weights, 60.0, up = true))
        assertEquals(57.5, WatchFlow.step(weights, 60.0, up = false))
        assertEquals(60.0, WatchFlow.step(weights, 58.0, up = true))
        assertEquals(65.0, WatchFlow.step(weights, 65.0, up = true))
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
