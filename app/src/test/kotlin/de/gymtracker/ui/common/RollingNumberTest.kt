package de.gymtracker.ui.common

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet auch `app/build/ui-previews/zahl-*.png`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h200dp-xhdpi")
class RollingNumberTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val activity by lazy { Robolectric.buildActivity(ComponentActivity::class.java).setup().get() }

    private var value by mutableStateOf("")
    private var shown by mutableStateOf(true)

    private fun show(first: String, memory: String? = null) {
        value = first
        rule.mainClock.autoAdvance = false
        activity.setContent {
            Column(Modifier.background(Color.White)) {
                Row {
                    if (shown) RollingNumber(value, memory, Modifier.testTag("n").alignByBaseline(), style = MaterialTheme.typography.displaySmall, color = Color.Black)
                    Text("kcal", Modifier.testTag("next").alignByBaseline(), color = Color.Black)
                }
            }
        }
        rule.mainClock.advanceTimeBy(100)
    }

    private fun image(name: String? = null): Bitmap {
        rule.waitForIdle()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        name?.let { File("build/ui-previews").apply { mkdirs() }.resolve("zahl-$it.png").outputStream().use { o -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, o) } }
        return bitmap
    }

    private fun change(to: String) {
        value = to
        rule.waitForIdle() // meldet die Änderung an Compose, die Uhr steht dabei
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
    }

    @Test
    fun endsExactlyWhereAFreshNumberStands() {
        show("999")
        val old = image("alt")
        change("1.000")
        // Screenreader lesen sofort den Endwert.
        rule.onNodeWithText("1.000").assertExists()
        val nextX = rule.onNodeWithTag("next").fetchSemanticsNode().positionInRoot.x
        rule.mainClock.advanceTimeBy(150)
        val rolling = image("rollt")
        // Mitten in der Bewegung neues Ziel, abwärts.
        change("997")
        rule.mainClock.advanceTimeBy(100)
        change("1.000")
        rule.mainClock.advanceTimeBy(1000)
        val end = image("neu")
        assertFalse(rolling.sameAs(old) || rolling.sameAs(end))
        assertEquals(nextX, rule.onNodeWithTag("next").fetchSemanticsNode().positionInRoot.x)
        change("999")
        rule.mainClock.advanceTimeBy(1000)
        assertTrue(image().sameAs(old))
        change("–")
        change("1.000")
        assertTrue(image().sameAs(end)) // von einem Platzhalter aus rollt nichts
    }

    @Test
    fun rollsOnFromTheLastValueWhenItComesBack() {
        show("80,5", memory = "test")
        val first = image()
        shown = false
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(100)
        value = "82,0"
        shown = true
        rule.waitForIdle()
        rule.mainClock.advanceTimeByFrame()
        val back = image()
        rule.mainClock.advanceTimeBy(1000)
        val end = image()
        assertFalse(first.sameAs(end))
        assertFalse(back.sameAs(end))
    }
}
