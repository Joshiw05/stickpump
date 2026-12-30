package de.gymtracker.ui.nutrition

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.MainActivity
import de.gymtracker.data.settings.OnboardingStore
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Öffnet jede Einstellungsseite des Workout-Bereichs und legt ein Bild nach `build/ui-previews/settings-*.png`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp-night-xhdpi")
class SettingsPagesRenderTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun waitFor(text: String) = try {
        rule.waitUntil(20_000) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
            rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("\"$text\" erscheint nicht. Zu sehen ist:\n" + rule.onAllNodes(isRoot()).printToString(30), e)
    }

    private fun ActivityScenario<MainActivity>.shot(name: String) {
        rule.waitForIdle()
        onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
            PixelCopy.request(a.window, b, { }, Handler(Looper.getMainLooper()))
            File("build/ui-previews").apply { mkdirs() }.resolve("settings-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun ActivityScenario<MainActivity>.back() = onActivity { it.onBackPressedDispatcher.onBackPressed() }

    private fun ActivityScenario<MainActivity>.open(entry: String, name: String, expect: String) {
        // Kein Fingertipp: performScrollTo kann den Eintrag unter der schwebenden Leiste stehen lassen.
        rule.onAllNodesWithText(entry, substring = true)[0].performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitFor(expect)
        shot(name)
        back()
        waitFor("Gym-Profile")
    }

    private fun shot_(name: String, s: ActivityScenario<MainActivity>) = s.shot(name)

    @Test
    fun workoutPages() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("install", 0).edit().putBoolean("known", true).commit()
        OnboardingStore(ctx).markDone()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Dashboard")
            rule.onNodeWithContentDescription("Mehr").performClick()
            waitFor("Gym-Profile")
            scenario.shot("hub")
            scenario.open("Gym-Profile", "gyms", "Gym")
            scenario.open("Training und Timer", "training", "Standardpause")
            rule.onNodeWithText("Volumen").performScrollTo().performClick()
            waitFor("Nebenmuskeln")
            shot_("volume", scenario)
            rule.onNodeWithText("Volumen-Richtwerte").performScrollTo().performClick()
            waitFor("Gewichtete Sätze")
            shot_("landmarks", scenario)
            scenario.back(); waitFor("Nebenmuskeln"); scenario.back(); waitFor("Gym-Profile")
            scenario.open("Allgemein und Einheit", "general", "Beim Öffnen zeigen")
            scenario.open("Daten und Sicherung", "data", "Verlauf als CSV")
            scenario.open("Health Connect", "health", "Letzter Sync")
            scenario.open("Entwickler unterstützen", "support", "kostenlos")
            scenario.open("Lizenzen und Quellen", "licenses", "Lizenz")
            scenario.open("Versionsübersicht", "version", "Patchnotes")
        }
    }
}
