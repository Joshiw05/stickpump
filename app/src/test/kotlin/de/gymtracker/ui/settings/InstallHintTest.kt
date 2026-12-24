package de.gymtracker.ui.settings

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.gymtracker.ui.AppInstall
import de.gymtracker.ui.InstallWay
import de.gymtracker.ui.theme.GymTrackerTheme
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Der Hinweis erscheint nur in der Web-App, der Bildschirm ist gemeinsam und wird deshalb hier geprüft. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp", application = Application::class)
class InstallHintTest {
    @get:Rule val rule = createEmptyComposeRule()

    private class FakeInstall(way: InstallWay) : AppInstall {
        override val way = MutableStateFlow<InstallWay?>(way)
        override val hintDismissed = MutableStateFlow(false)
        var prompts = 0
        override fun dismissHint() { hintDismissed.value = true }
        override fun install() { prompts++ }
    }

    private fun show(install: AppInstall) =
        Robolectric.buildActivity(ComponentActivity::class.java).setup().get().setContent { GymTrackerTheme { Column { InstallHintCard(install); InstallEntry(install) } } }

    @Test
    fun hintCanBeDismissedAndEntryStaysUntilInstalled() {
        val install = FakeInstall(InstallWay.FIREFOX)
        show(install)
        rule.onNodeWithContentDescription("Hinweis schließen").performClick()
        rule.onNodeWithText("Stickpump als App einrichten").assertDoesNotExist()
        rule.onNodeWithText("Als App installieren").performClick()
        rule.onNodeWithText("Kein Symbol da?", substring = true).assertExists()
        rule.onNodeWithText("Installieren").assertDoesNotExist()
        install.way.value = null
        rule.onNodeWithText("Als App installieren").assertDoesNotExist()
        rule.onNodeWithText("Kein Symbol da?", substring = true).assertDoesNotExist()
    }

    @Test
    fun installButtonAsksTheBrowser() {
        val install = FakeInstall(InstallWay.PROMPT)
        show(install)
        rule.onNodeWithText("Stickpump als App einrichten").performClick()
        rule.onNodeWithText("Installieren").performClick()
        assertEquals(1, install.prompts)
    }
}
