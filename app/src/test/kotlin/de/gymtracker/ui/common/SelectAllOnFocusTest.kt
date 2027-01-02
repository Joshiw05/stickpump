package de.gymtracker.ui.common

import org.robolectric.Shadows.shadowOf
import org.junit.rules.ExternalResource
import androidx.test.core.app.ApplicationProvider
import androidx.activity.ComponentActivity
import android.content.Context
import android.content.ComponentName
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Antippen markiert den alten Wert, die erste Ziffer ersetzt ihn, die nächste hängt an. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp")
class SelectAllOnFocusTest {
    // Die leere Test-Activity steht nicht im Manifest und wird hier angemeldet, bevor die Compose-Regel sie startet.
    @get:Rule(order = 0) val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1) val rule = createComposeRule()

    @Test
    fun typingReplacesTheOldValue() {
        var value by mutableStateOf("87,5")
        rule.setContent {
            SelectAllOnFocus(value, { value = it }) { text, onText, focus -> BasicTextField(text, onText, focus.testTag("field")) }
        }
        rule.onNodeWithTag("field").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("field").performTextInput("9")
        rule.onNodeWithTag("field").performTextInput("0")
        rule.runOnIdle { assertEquals("90", value) }
        // Werte von außen, etwa "vom letzten Mal übernehmen", erscheinen auch bei aktivem Feld.
        rule.runOnIdle { value = "100" }
        rule.onNodeWithTag("field").assertTextEquals("100")
    }
}
