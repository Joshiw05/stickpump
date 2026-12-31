package de.gymtracker.ui.training

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.gymtracker.ui.theme.GymTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h844dp")
class LastOrderCardTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test
    fun namesShowOnlyWhenOpened() {
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent { GymTrackerTheme { LastOrderCard(listOf("Klimmzüge", "Hammercurls"), "Klimmzüge") } }
        rule.onNodeWithText("Hammercurls").assertDoesNotExist()
        rule.onNodeWithText("Reihenfolge letztes Mal").performClick()
        rule.onNodeWithText("Hammercurls").assertExists()
    }
}
