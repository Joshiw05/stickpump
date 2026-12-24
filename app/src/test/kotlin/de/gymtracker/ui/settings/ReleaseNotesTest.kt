package de.gymtracker.ui.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeigt den neuesten Abschnitt des CHANGELOG, aus dem der Release-Text auf GitHub entsteht. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h1100dp-night-xhdpi", application = Application::class)
class ReleaseNotesTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test
    fun showsNoMarkdownCharacters() {
        val section = File("../CHANGELOG.md").readText().substringAfter("\n## ").substringAfter("\n").substringBefore("\n## ")
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme { Surface { Box(Modifier.padding(16.dp)) { ReleaseNotes("### Änderungen\n\n$section\n\n---\n\n- **Kanal:** Beta") } } }
        }
        rule.onNodeWithText("Änderungen").assertExists()
        listOf("**", "`", "](", "###", "Kanal").forEach { rule.onAllNodesWithText(it, substring = true).assertCountEquals(0) }
        val view = activity.window.decorView
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(shot))
        File("build/ui-previews").apply { mkdirs() }.resolve("release-text.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
