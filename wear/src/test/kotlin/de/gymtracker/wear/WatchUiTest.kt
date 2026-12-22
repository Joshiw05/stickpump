package de.gymtracker.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onRoot
import de.gymtracker.core.model.SetType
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
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w216dp-h216dp-small-notlong-round-watch-xhdpi")
class WatchUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var client by mutableStateOf(WatchClient())
    private var bpm by mutableStateOf<Int?>(null)

    private val weights = List(20) { 60.0 + it * 2.5 }
    private fun exercise(index: Int, name: String, kg: Double, sets: Int, done: Int = 0, preview: Boolean = false) = WatchExercise(
        id = if (preview) WatchIds.exercise(index) else index + 1L, exerciseId = 100L + index, name = name, weights = weights,
        sets = List(sets) { WatchSet(if (preview) WatchIds.set(index, it) else (index + 1) * 10L + it, SetType.WORKING, kg, 8, 2, done = it < done) },
    )

    private fun exercises(preview: Boolean, done: Int = 0) = listOf(
        exercise(0, "Bankdrücken", 82.5, 4, done, preview),
        exercise(1, "Schrägbankdrücken mit Kurzhanteln", 60.0, 3, 0, preview),
        exercise(2, "Trizepsdrücken am Kabel", 65.0, 3, 0, preview),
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
        rule.setContent { WatchTheme { WatchUi(client, bpm) { change -> client = change(client) } } }
        settle()
    }

    private fun settle(ms: Long = 1_500) = rule.mainClock.advanceTimeBy(ms)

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
        assertTrue(IntArray(view.width).also { bitmap.getPixels(it, 0, view.width, 0, view.height / 2, view.width, 1) }.toSet().size > 1, "$name ist leer")
    }

    private fun tap(text: String) { rule.onNodeWithText(text).performClick(); settle() }
    private fun tapIcon(description: String) { rule.onNodeWithContentDescription(description).performClick(); settle() }
    private fun swipe() { rule.onRoot().performTouchInput { swipeLeft() }; settle() }

    @Test
    fun startAsksForLockerAndLogsAnAdjustedSet() {
        show(idle)
        shoot("01-start")
        tap("Push")
        shoot("02-spind")
        tap("4"); tap("2")
        tap("OK")
        assertEquals("42", client.view()?.workout?.locker)
        bpm = 118
        settle()
        shoot("03-satz")
        tapIcon("Gewicht erhöhen")
        tapIcon("Wiederholungen verringern")
        rule.onNodeWithText("85").assertIsDisplayed()
        tapIcon("Satz erledigt")
        val event = client.outbox.last() as WatchEvent.LogSet
        assertEquals(85.0 to 7, event.weightKg to event.reps)
        // Das geänderte Gewicht gilt gleich für den nächsten Satz.
        rule.onNodeWithText("Satz 2/4").assertIsDisplayed()
        rule.onNodeWithText("85").assertIsDisplayed()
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
        tap("Trizepsdrücken am Kabel")
        rule.onNodeWithText("Satz 1/3").assertIsDisplayed()
        tapIcon("Satz erledigt")
        tap("Weiter")
        swipe(); swipe()
        shoot("07-steuerung")
        tap("Letzten Satz zurücknehmen")
        assertTrue(client.view()!!.workout!!.exercises[2].sets.none { it.done })
    }

    @Test
    fun finishShowsTheLocker() {
        bpm = 101
        show(running(4))
        swipe(); swipe()
        rule.onRoot().performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -height * 0.45f), 300); up() }
        settle()
        tap("Training beenden")
        shoot("08-beenden")
        rule.onNode(hasContentDescription("Confirm") or hasContentDescription("Bestätigen") or hasText("Bestätigen")).performClick()
        settle()
        rule.onNodeWithText("42").assertIsDisplayed()
        shoot("09-spindnummer")
        tap("Fertig")
        assertNull(client.finishedToShow(now))
    }

    @Test
    fun hintsWithoutData() {
        show(null)
        shoot("10-ohne-handy")
        client = WatchClient(snapshot = WatchState())
        settle()
        rule.onNodeWithText("Kein aktiver Plan").assertIsDisplayed()
        client = WatchClient(snapshot = WatchState(finished = WatchFinished(now - 60 * 60_000, now, "Push", 14, 6_420.0, null)))
        settle()
        shoot("11-ohne-spind")
    }

    @Test
    @Config(qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi")
    fun smallestWatch() {
        bpm = 118
        show(running())
        shoot("12-klein-satz")
    }
}
