package de.gymtracker.ui.common

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RevealTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val activity by lazy { Robolectric.buildActivity(ComponentActivity::class.java).setup().get() }

    @Test
    fun revealAnimatesInAndOut() {
        var open by mutableStateOf(false)
        activity.setContent { Reveal(open) { Text("Inhalt") } }
        rule.onNodeWithText("Inhalt").assertDoesNotExist()
        open = true
        rule.waitForIdle()
        rule.onNodeWithText("Inhalt").assertIsDisplayed()
        rule.mainClock.autoAdvance = false
        open = false
        rule.mainClock.advanceTimeBy(StickMotion.REVEAL_OUT_MS / 2L)
        // Noch unterwegs, nicht sofort weg.
        rule.onNodeWithText("Inhalt").assertExists()
        rule.mainClock.advanceTimeBy(StickMotion.REVEAL_OUT_MS * 2L)
        rule.onNodeWithText("Inhalt").assertDoesNotExist()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun sheetSlidesOutBeforeTheActionAndRunsItOnce() {
        var shown by mutableStateOf(true)
        var picked = 0
        activity.setContent {
            if (shown) BottomSheet({ shown = false }, Color.White) { close ->
                TextButton(onClick = { close { picked++; shown = false } }) { Text("Wählen") }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Wählen").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("Wählen").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0, picked)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(1, picked)
        rule.onNodeWithText("Wählen").assertDoesNotExist()
    }
}
