package de.gymtracker.core.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchCardioTest {
    private val start = 1_000_000L
    private val cardioWorkout = WatchState(
        workout = WatchWorkout(
            start, "Push", rest = WatchRest(60, start + 60_000),
            exercises = listOf(
                WatchExercise(9, 99, "Laufband", cardio = WatchCardio("Laufband", 20)),
                WatchExercise(10, 100, "Bankdrücken", sets = listOf(WatchSet(11, weightKg = 60.0, reps = 8))),
            ),
        ),
    )

    @Test
    fun cardioIsTimedCorrectedAndSaved() {
        val client = WatchClient(snapshot = cardioWorkout)
        val treadmill = WatchFlow.current(client.view()!!.workout!!, null)!!
        assertEquals("Laufband", treadmill.name)
        val stopped = client.startCardio(treadmill, start + 1_000).stopCardio(1_234.0, 0, start + 601_000)
        assertNull(stopped.view()!!.workout!!.rest)
        assertEquals(WatchCardioLog(start + 601_000, 600, 1_234.0), stopped.cardio!!.stopped)
        val saved = stopped.changeCardio { it.copy(distanceMeters = 1_500.0) }.saveCardio()
        assertNull(saved.cardio)
        val workout = saved.view()!!.workout!!
        assertEquals(1_500.0, workout.exercise(9)!!.cardio!!.logs.single().distanceMeters)
        assertEquals(10, WatchFlow.current(workout, 9)!!.id) // erledigt, weiter mit der nächsten Übung
        assertNotNull(saved.finish(start + 700_000).finishedToShow(start + 700_000)) // zählt auch ohne Satz als Training
    }

    @Test
    fun discardedCardioLeavesNothing() {
        val client = WatchClient(snapshot = cardioWorkout)
        val after = client.startCardio(client.view()!!.workout!!.exercises[0], start).stopCardio(null, null, start + 5_000).discardCardio()
        assertNull(after.cardio)
        assertTrue(after.outbox.none { it is WatchEvent.Cardio })
    }

    @Test
    fun runningCardioIsKeptWhenThePhoneEndsTheWorkout() {
        val client = WatchClient(snapshot = cardioWorkout).let { it.startCardio(it.view()!!.workout!!.exercises[0], start) }
        assertEquals(client, client.keepCardio(10.0, null, start + 60_000))
        val event = client.received(WatchState()).keepCardio(800.0, 50, start + 300_000).outbox.last() as WatchEvent.Cardio
        assertEquals(WatchCardioLog(start + 300_000, 300, 800.0, 50), event.log)
        assertEquals(start, event.workout)
    }

    @Test
    fun cardioSurvivesARestartAndTheTransfer() {
        val client = WatchClient(snapshot = cardioWorkout).let { it.startCardio(it.view()!!.workout!!.exercises[0], start) }
        assertEquals(client, WatchCodec.client(WatchCodec.encode(client)))
        val outbox = WatchOutbox(1, client.stopCardio(null, null, start + 9_000).saveCardio().outbox, cardio = true)
        assertEquals(outbox, WatchCodec.outbox(WatchCodec.encode(outbox)))
    }
}
