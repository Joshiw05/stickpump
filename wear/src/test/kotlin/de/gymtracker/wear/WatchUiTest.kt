package de.gymtracker.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onRoot
import de.gymtracker.core.model.SetType
import de.gymtracker.core.watch.WatchCardio
import de.gymtracker.core.watch.WatchClient
import de.gymtracker.core.watch.WatchDay
import de.gymtracker.core.watch.WatchEvent
import de.gymtracker.core.watch.WatchExercise
import de.gymtracker.core.watch.WatchFinished
import de.gymtracker.core.watch.WatchIds
import de.gymtracker.core.watch.WatchRest
import de.gymtracker.core.watch.WatchSet
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WatchWorkout
import de.gymtracker.core.watch.WorkoutVitals
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bedient die Uhr-Oberfläche in der Größe einer Galaxy Watch 6 (40 mm). Jeder Schritt wird als Bild nach
 * `wear/build/ui-previews` gezeichnet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w203dp-h203dp-small-notlong-round-watch-340dpi")
class WatchUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var client by mutableStateOf(WatchClient())
    private var bpm by mutableStateOf<Int?>(null)
    private var vitals by mutableStateOf<WorkoutVitals?>(null)
    private var cardio by mutableStateOf(CardioLive())
    private var counting by mutableStateOf<RepCounting?>(null)
    private var offer by mutableStateOf<UpdateOffer?>(null)

    private fun exercise(index: Int, name: String, kg: Double, sets: Int, done: Int = 0, preview: Boolean = false) = WatchExercise(
        id = if (preview) WatchIds.exercise(index) else index + 1L, exerciseId = 100L + index, name = name,
        sets = List(sets) { WatchSet(if (preview) WatchIds.set(index, it) else (index + 1) * 10L + it, SetType.WORKING, kg, 8, 2, done = it < done) },
    )

    private fun exercises(preview: Boolean, done: Int = 0) = listOf(
        exercise(0, "Bankdrücken", 82.5, 4, done, preview),
        exercise(1, "Hoist · Brustpresse (RS-2301)", 60.0, 3, 0, preview),
        exercise(2, "Gym80 · Brust-Crossover-Maschine (beidarmig, sitzend) (3014)", 65.0, 3, 0, preview),
    )

    private val idle = WatchState(
        days = listOf(
            WatchDay(1, "Push", "Heute", true, exercises(true)),
            WatchDay(2, "Pull", "Donnerstag", false, exercises(true)),
            WatchDay(3, "Beine", "Samstag", false, exercises(true)),
        ),
    )
    private val now get() = System.currentTimeMillis()
    private fun running(done: Int = 1, rest: WatchRest? = null) =
        WatchState(workout = WatchWorkout(now - 23 * 60_000 - 14_000, "Push", "42", restEnabled = true, rest = rest, exercises = exercises(false, done)))

    /** Die Uhr tickt ständig neu, darum steht die Zeit im Test still und läuft nur auf Kommando. */
    private fun show(state: WatchState?) {
        rule.mainClock.autoAdvance = false
        client = WatchClient(snapshot = state)
        rule.setContent { WatchTheme { WatchUi(client, bpm, vitals, cardio, offer, { change -> client = change(client) }, counting) } }
        settle()
    }

    /** waitForIdle reicht Eingaben an die Oberfläche weiter, die Uhr zeichnet sie dann. */
    private fun settle(ms: Long = 1_500) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
    }

    private fun shoot(name: String) {
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread {
            val canvas = Canvas(bitmap)
            canvas.clipPath(Path().apply { addOval(0f, 0f, view.width.toFloat(), view.height.toFloat(), Path.Direction.CW) })
            view.draw(canvas)
        }
        val file = File("build/ui-previews/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(IntArray(view.width * view.height).also { bitmap.getPixels(it, 0, view.width, 0, 0, view.width, view.height) }.toSet().size > 5, "$name ist leer")
    }

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }
    private fun tapIcon(description: String) { rule.onNodeWithContentDescription(description).performClick(); settle() }
    private fun count(doneSets: Int, reps: Int) { counting = RepCounting(true, RepCount(doneSets, reps)) { }; settle() }

    @Test
    fun countedRepsFillTheSetUntilChangedByHand() {
        show(running(done = 1))
        count(doneSets = 1, reps = 6)
        rule.onNodeWithText("gezählt").assertIsDisplayed()
        shoot("40-gezaehlt")
        tapIcon("Wiederholungen erhöhen")
        count(doneSets = 1, reps = 9)
        rule.onNodeWithText("7").assertIsDisplayed()
        tapIcon("Satz erledigt")
        assertEquals(7, client.outbox.filterIsInstance<WatchEvent.LogSet>().last().reps)
    }

    /** Beim Griff zur Uhr und der Frage nach dem RIR bewegt sich die Hand weiter. */
    @Test
    fun countIsFixedOnceTheSetIsDone() {
        show(running(done = 1).copy(showRir = true))
        count(doneSets = 1, reps = 6)
        tapIcon("Satz erledigt")
        count(doneSets = 1, reps = 7)
        tap("2")
        assertEquals(6, client.outbox.filterIsInstance<WatchEvent.LogSet>().last().reps)
    }

    @Test
    fun aCountOfAnotherSetIsIgnored() {
        show(running(done = 1))
        count(doneSets = 0, reps = 6)
        rule.onNodeWithText("8").assertIsDisplayed()
        rule.onNodeWithText("gezählt").assertDoesNotExist()
    }

    @Test
    fun countingIsSwitchedOnTheControlsPage() {
        var on: Boolean? = null
        counting = RepCounting(false, RepCount(1, 6)) { on = it }
        show(running(done = 1))
        rule.onNodeWithText("8").assertIsDisplayed()
        swipe(); swipe()
        shoot("41-steuerung-zaehlen")
        tap("Wdh. zählen")
        assertEquals(true, on)
    }

    private fun scrollDown() { rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.35f), 300); up() }; settle() }
    private fun swipe() { rule.onRoot().performTouchInput { swipeLeft() }; settle() }

    @Test
    fun startAsksForLockerAndLogsAnAdjustedSet() {
        show(idle)
        shoot("01-start")
        tap("Push")
        shoot("02-spind")
        tap("4"); tap("2")
        shoot("02-spind-eingabe")
        tapIcon("OK")
        assertEquals("42", client.view()?.workout?.locker)
        bpm = 118
        settle()
        shoot("03-satz")
        tapIcon("Gewicht erhöhen")
        tapIcon("Wiederholungen verringern")
        rule.onNodeWithText("83").assertIsDisplayed()
        tapIcon("Satz erledigt")
        val event = client.outbox.last() as WatchEvent.LogSet
        assertEquals(83.0 to 7, event.weightKg to event.reps)
        // Das geänderte Gewicht gilt gleich für den nächsten Satz.
        rule.onNodeWithText("Satz 2/4").assertIsDisplayed()
        rule.onNodeWithText("83").assertIsDisplayed()
    }

    @Test
    fun weightAndRepsCanBeTyped() {
        show(running())
        tap("82,5")
        shoot("15-gewicht-tippen")
        tap("7"); tap("5"); tap(","); tap("9")
        tapIcon("Löschen")
        tap("5")
        shoot("15-gewicht-getippt")
        tapIcon("OK")
        tap("8")
        tap("1"); tap("2")
        shoot("15-wdh-getippt")
        tapIcon("OK")
        tapIcon("Satz erledigt")
        assertEquals(75.5 to 12, (client.outbox.first() as WatchEvent.LogSet).let { it.weightKg to it.reps })
    }

    @Test
    fun setTypeCanBePicked() {
        show(running())
        tap("Satz 2/4")
        shoot("16-satzart")
        tap("Drop-Satz")
        shoot("16-drop")
        tapIcon("Satz erledigt")
        assertEquals(SetType.DROP, client.view()!!.workout!!.exercises[0].sets[1].type)
    }

    /** Der neue Satz hängt hinten an, die Uhr bleibt beim laufenden Satz. */
    @Test
    fun setsAreAddedInTheBackground() {
        show(running(1))
        swipe()
        shoot("17-satz-hinzufuegen")
        tapIcon("Satz hinzufügen: Bankdrücken")
        rule.onNodeWithText("1/5 Sätze").assertIsDisplayed()
        shoot("17-satz-hinzugefuegt")
        rule.onRoot().performTouchInput { swipeRight() }
        settle()
        rule.onNodeWithText("Satz 2/5").assertIsDisplayed()
        assertTrue(client.outbox.isEmpty())
    }

    /** Auch an einer fertigen Übung: Die Uhr springt nicht zurück. Abhaken meldet den Satz dem Handy. */
    @Test
    fun setAddedToAFinishedExerciseDoesNotJumpBack() {
        show(running(4))
        swipe()
        tapIcon("Satz hinzufügen: Bankdrücken")
        rule.onRoot().performTouchInput { swipeRight() }
        settle()
        rule.onNodeWithText("Satz 1/3").assertIsDisplayed()
        swipe()
        tap("Bankdrücken")
        repeat(3) { scrollDown() }
        tap("Weiter")
        rule.onNodeWithText("Satz 5/5").assertIsDisplayed()
        tapIcon("Satz erledigt")
        assertEquals(5, client.view()!!.workout!!.exercises[0].sets.count { it.done })
        assertTrue(client.added.isEmpty())
    }

    @Test
    fun addedSetCanBeRemoved() {
        show(running(4))
        swipe()
        tapIcon("Satz hinzufügen: Bankdrücken")
        tap("Bankdrücken")
        shoot("17-neuer-satz-entfernen")
        repeat(6) { scrollDown() }
        shoot("17-neuer-satz-entfernen-unten")
        tap("Satz entfernen")
        assertEquals(4, client.view()!!.workout!!.exercises[0].sets.size)
        assertTrue(client.outbox.isEmpty())
    }

    @Test
    fun setsAreSentToThePhoneAndCanBeRemovedThere() {
        show(running(1).copy(setEditing = true))
        swipe()
        tapIcon("Satz hinzufügen: Bankdrücken")
        assertTrue(client.outbox.single() is WatchEvent.AddSet)
        swipe()
        shoot("21-satz-entfernen")
        tap("Satz entfernen")
        assertEquals(4, client.view()!!.workout!!.exercises[0].sets.size)
        assertTrue(client.outbox.last() is WatchEvent.RemoveSet)
    }

    @Test
    fun doneSetIsRemovedOnTheSecondTap() {
        show(running(1).copy(setEditing = true))
        swipe()
        tap("Bankdrücken")
        shoot("21-erledigten-satz-entfernen")
        tapIcon("Entfernen: Satz 1/4")
        assertTrue(client.outbox.isEmpty())
        tapIcon("Wirklich entfernen: Satz 1/4")
        assertEquals(3, client.view()!!.workout!!.exercises[0].sets.size)
    }

    @Test
    fun setCanBeAddedWhenAllIsDone() {
        val w = running().workout!!
        show(WatchState(workout = w.copy(exercises = w.exercises.take(1).map { e -> e.copy(sets = e.sets.map { it.copy(done = true) }) })))
        shoot("19-alles-erledigt")
        tap("Satz")
        rule.onNodeWithText("Satz 5/5").assertIsDisplayed()
    }

    @Test
    fun timeAndVitalsAreLeftOfTheSet() {
        bpm = 134
        vitals = WorkoutVitals(5, listOf(98, 121, 152), 187.4)
        show(running())
        rule.onRoot().performTouchInput { swipeRight() }
        settle()
        shoot("18-koerperdaten")
        listOf("134", "124", "152", "187").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        bpm = null
        settle()
        shoot("18-ohne-puls")
    }

    @Test
    fun rirIsAskedAfterTheSet() {
        show(running().copy(showRir = true))
        tapIcon("Satz erledigt")
        assertTrue(client.outbox.isEmpty())
        shoot("04-rir")
        tap("1")
        assertEquals(1, (client.outbox.first() as WatchEvent.LogSet).rir)
    }

    @Test
    fun restCanBeExtendedAndSkipped() {
        bpm = 134
        val end = now + 84_000
        show(running(2, WatchRest(120, end)))
        shoot("05-pause")
        tap("+30")
        assertEquals(WatchRest(150, end + 30_000), client.view()?.workout?.rest)
        tap("Weiter")
        assertNull(client.view()?.workout?.rest)
        rule.onNodeWithText("Satz 3/4").assertIsDisplayed()
    }

    @Test
    fun exercisesAndControls() {
        show(running(4))
        swipe()
        shoot("06-uebungen")
        rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.35f), 300); up() }
        settle()
        shoot("06-uebungen-gescrollt")
        tap("Gym80 · Brust-Crossover-Maschine (beidarmig, sitzend) (3014)")
        rule.onNodeWithText("Satz 1/3").assertIsDisplayed()
        tapIcon("Satz erledigt")
        tap("Weiter")
        swipe(); swipe()
        shoot("07-steuerung")
        tap("Letzten Satz zurücknehmen")
        assertTrue(client.view()!!.workout!!.exercises[2].sets.none { it.done })
    }

    @Test
    fun finishedSetsCanBeEdited() {
        show(running(4, WatchRest(120, now + 90_000)))
        swipe()
        tap("Bankdrücken")
        shoot("12-saetze")
        rule.onNodeWithText("Satz 1/4").performClick()
        settle()
        shoot("13-satz-aendern")
        tapIcon("Gewicht verringern")
        tapIcon("Satz erledigt")
        assertEquals(82.0, client.view()!!.workout!!.exercises[0].sets[0].weightKg)
        assertEquals(90, client.view()!!.workout!!.rest?.let { it.totalSeconds - 30 }, "Die Pause läuft weiter")
        rule.onNodeWithText("82 kg × 8").assertIsDisplayed()
    }

    /** Am Handy gestartet: Dort steht die Frage nach der Spindnummer schon. */
    @Test
    fun phoneStartGoesStraightToTheSet() {
        val w = running(0).workout!!.copy(startedAtMs = now - 1_000, locker = null)
        show(WatchState(workout = w))
        rule.onNodeWithText("Satz 1/4").assertIsDisplayed()
    }

    @Test
    fun updateIsOffered() {
        var installs = 0
        offer = UpdateOffer("4.4.0", UpdateStatus()) { installs++ }
        show(idle)
        shoot("14-update")
        tap("Uhr-App aktualisieren")
        assertEquals(1, installs)
    }

    /** Größte Schrift der Uhr: Nichts darf sich überdecken. */
    @Test
    @Config(fontScale = 1.3f)
    fun largeFont() {
        bpm = 118
        show(idle)
        tap("Push")
        shoot("20-gross-spind")
        listOf("0", "7", "Ohne").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        assertTrue(bottom("9") <= top("0"), "Reihen überdecken sich")
        tap("Ohne")
        shoot("21-gross-satz")
        tap("Satz 1/4")
        shoot("21-gross-satzart")
        tap("Arbeitssatz")
        client = WatchClient(snapshot = running(2, WatchRest(120, now + 84_000)))
        settle()
        shoot("22-gross-pause")
        swipe()
        shoot("23-gross-uebungen")
        client = WatchClient(snapshot = WatchState(finished = WatchFinished(now - 60 * 60_000, now, "Push", 12, 3_560.0, "86")))
        settle()
        shoot("24-gross-ende")
    }

    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top
    private fun bottom(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.bottom

    @Test
    fun finishShowsTheLocker() {
        bpm = 101
        show(running(4))
        swipe(); swipe()
        rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.45f), 300); up() }
        settle()
        tap("Training beenden")
        rule.onNode(hasContentDescription("Confirm") or hasContentDescription("Bestätigen") or hasText("Bestätigen")).performClick()
        settle()
        rule.onNodeWithText("42").assertIsDisplayed()
        shoot("08-spindnummer")
        tap("Fertig")
        assertNull(client.finishedToShow(now))
    }

    @Test
    fun hintsWithoutData() {
        show(null)
        shoot("09-ohne-handy")
        client = WatchClient(snapshot = WatchState())
        settle()
        rule.onNodeWithText("Kein aktiver Plan").assertIsDisplayed()
        client = WatchClient(snapshot = WatchState(finished = WatchFinished(now - 60 * 60_000, now, "Push", 14, 6_420.0, null)))
        settle()
        shoot("10-ohne-spind")
    }

    @Test
    @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi")
    fun smallestWatch() {
        bpm = 118
        show(running())
        shoot("11-klein-satz")
        tap("Satz 2/4")
        shoot("11-klein-satzart")
        tap("Arbeitssatz")
        tap("82,5")
        shoot("11-klein-tippen")
        tapIcon("OK")
        rule.onRoot().performTouchInput { swipeRight() }
        settle()
        shoot("11-klein-koerperdaten")
    }

    @Test
    fun cardioIsMeasuredCorrectedAndSaved() {
        bpm = 128
        val treadmill = WatchExercise(9, 99, "Laufband", cardio = WatchCardio("Laufband", 20))
        val workout = running().workout!!
        show(WatchState(workout = workout.copy(locker = "1", exercises = listOf(treadmill) + workout.exercises)))
        shoot("cardio-1-start")
        tapIcon("Cardio starten")
        client = client.copy(cardio = client.cardio!!.copy(startedAtMs = now - 754_000))
        cardio = CardioLive(1_834.0, 142)
        settle()
        rule.onNodeWithText("1,83").assertIsDisplayed()
        shoot("cardio-2-laeuft")
        tapIcon("Cardio stoppen")
        shoot("cardio-3-frage")
        assertNull(client.cardio!!.stopped)
        rule.onNode(androidx.compose.ui.test.hasClickAction() and hasContentDescription("Bestätigen") or hasContentDescription("Confirm")).performClick()
        settle()
        shoot("cardio-4-pruefen")
        tap("1,83")
        tap("2"); tap(","); tap("1"); tapIcon("OK")
        rule.onNodeWithText("2,10").assertIsDisplayed()
        tapIcon("Cardio speichern")
        val event = client.outbox.last() as WatchEvent.Cardio
        assertEquals(2_100.0, event.log.distanceMeters)
        assertEquals(142, event.log.kcal)
        assertTrue(event.log.durationSeconds in 750..770)
        rule.onNodeWithText("Bankdrücken").assertIsDisplayed() // weiter mit der nächsten Übung
        swipe()
        shoot("cardio-5-uebungen")
    }
}
