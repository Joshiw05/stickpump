package de.gymtracker.ui.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.settings.SupportStore
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Hinweis und Seite von "Entwickler unterstützen". Schreibt Bilder nach build/ui-previews. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp-night-xhdpi", application = Application::class)
class SupportScreenTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun shot(activity: ComponentActivity, name: String) {
        val view = activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/ui-previews").apply { mkdirs() }.resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun viewModel() = SupportViewModel(
        SupportStore(ApplicationProvider.getApplicationContext<Application>().keyValueStore(SupportStore.PREFS)),
    )

    @Test
    fun hintAppearsFromFiveWorkoutsAndCrossHidesIt() {
        val vm = viewModel()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                Surface { Column(Modifier.padding(16.dp)) { SupportHintCard(finishedWorkouts = 15, workoutRunning = false, onOpen = {}, viewModel = vm) } }
            }
        }
        rule.onNodeWithText("Gefällt dir Stickpump?").assertExists()
        shot(activity, "support-hinweis")
        rule.onNodeWithContentDescription("Hinweis schließen").performClick()
        rule.onNodeWithText("Gefällt dir Stickpump?").assertDoesNotExist()
    }

    @Test
    fun hintStaysHiddenWithFewerWorkoutsOrDuringATraining() {
        val vm = viewModel()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                Surface {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SupportHintCard(finishedWorkouts = 4, workoutRunning = false, onOpen = {}, viewModel = vm)
                        SupportHintCard(finishedWorkouts = 20, workoutRunning = true, onOpen = {}, viewModel = vm)
                    }
                }
            }
        }
        rule.onNodeWithText("Gefällt dir Stickpump?").assertDoesNotExist()
    }

    @Test
    fun pageOffersTheLinkAndSaysNothingIsUnlocked() {
        val vm = viewModel()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { GymTrackerTheme { Surface { SupportScreen(onBack = {}, viewModel = vm) } } }
        rule.onNodeWithText("Freiwillig unterstützen").assertExists()
        rule.onNodeWithText("Dafür gibt es nichts extra", substring = true).assertExists()
        shot(activity, "support-seite")
    }

    @Test
    fun developerOptionsCanBeHiddenAgain() {
        val vm = viewModel()
        vm.setDeveloperOptions(true)
        var closed = false
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { GymTrackerTheme { Surface { DeveloperOptionsScreen(onBack = { closed = true }, viewModel = vm) } } }
        rule.onNodeWithText("Mitwirkenden-Schlüssel").assertExists()
        shot(activity, "entwickleroptionen")
        rule.onNodeWithText("Entwickleroptionen ausblenden").performClick()
        rule.waitForIdle()
        kotlin.test.assertTrue(closed)
        kotlin.test.assertFalse(vm.developerOptions.value)
    }
}
