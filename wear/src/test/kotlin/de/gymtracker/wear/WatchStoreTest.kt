package de.gymtracker.wear

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.watch.WatchDay
import de.gymtracker.core.watch.WatchEvent
import de.gymtracker.core.watch.WatchExercise
import de.gymtracker.core.watch.WatchIds
import de.gymtracker.core.watch.WatchOutbox
import de.gymtracker.core.watch.WatchSet
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WatchWorkout
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.core.watch.setLocker
import de.gymtracker.core.watch.start
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WatchStoreTest {
    private val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("t", Context.MODE_PRIVATE)
    private val sent = mutableListOf<WatchOutbox>()
    private fun store() = WatchStore(prefs) { sent += it }

    private val start = 1_000_000L
    private val idle = WatchState(days = listOf(WatchDay(7, "Push", exercises = listOf(WatchExercise(WatchIds.exercise(0), 1, "Bank", sets = listOf(WatchSet(WatchIds.set(0, 0), weightKg = 60.0, reps = 8)))))))

    @Test
    fun inputSurvivesARestartUntilThePhoneConfirms() {
        store().apply {
            received(idle)
            update { it.start(7, start) }
            update { it.setLocker("9") }
        }
        val again = store()
        assertEquals("9", again.client.value.view()?.workout?.locker)
        assertEquals(2, sent.last().events.size)
        again.opened(5)
        assertEquals(WatchOutbox(5, again.client.value.outbox, cardio = true), sent.last())
        again.received(WatchState(applied = again.client.value.outbox.map { it.id }))
        assertTrue(sent.last().events.isEmpty())
    }

    @Test
    fun countingIsOffUntilChosenAndRemembered() {
        assertEquals(false, store().countReps.value)
        store().setCountReps(true)
        assertEquals(true, store().countReps.value)
    }

    @Test
    fun pulseIsSentOnceWhenThePhoneEndsTheWorkout() {
        val running = WatchState(workout = WatchWorkout(start, "Push"))
        store().apply {
            received(running)
            record(start, sameMeasurement = false).apply { heartRate(start + 1_000, 100.0); calories(10.0) }
            saveRecording()
        }
        // Uhr-App neu gestartet, dieselbe Messung läuft weiter: Kalorien nicht doppelt zählen.
        val store = store()
        store.record(start, sameMeasurement = true).apply { heartRate(start + 6_000, 120.0); calories(25.0) }
        store.received(running.copy(showRir = true))
        assertTrue(store.client.value.outbox.isEmpty())
        store.received(WatchState())
        val event = store.client.value.outbox.single() as WatchEvent.Vitals
        assertEquals(start, event.workout)
        assertEquals(WorkoutVitals(5, listOf(100, 120), 25.0), event.vitals)
        store.opened(9)
        assertEquals(1, store.client.value.outbox.size)
    }

    @Test
    fun recordingLeftOverFromACrashIsDeliveredOnTheNextOpen() {
        store().apply {
            received(WatchState(workout = WatchWorkout(start, "Push")))
            record(start, false).heartRate(start, 90.0)
            saveRecording()
        }
        prefs.edit().remove("client").commit()
        val store = store()
        store.opened(1)
        assertNotNull(store.client.value.outbox.singleOrNull() as? WatchEvent.Vitals)
    }

    /** Vor und nach Cardio beginnt die Messung der Uhr neu, ihre Kalorien starten wieder bei null. */
    @Test
    fun caloriesAddUpAcrossMeasurements() {
        val store = store()
        store.received(WatchState(workout = WatchWorkout(start, "Push")))
        store.record(start, sameMeasurement = false).calories(100.0)
        store.record(start, sameMeasurement = false).calories(40.0)
        store.received(WatchState())
        assertEquals(140.0, (store.client.value.outbox.single() as WatchEvent.Vitals).vitals.kcal)
    }
}
