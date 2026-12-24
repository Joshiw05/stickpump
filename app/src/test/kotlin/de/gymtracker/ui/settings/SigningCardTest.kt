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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.release.SigningExpiry
import de.gymtracker.core.release.SigningPeriod
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.update.SigningStore
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Die Warnung erscheint nur unter iOS, der Bildschirm ist gemeinsam und wird deshalb auch hier geprüft. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp-night-xhdpi", application = Application::class)
class SigningCardTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test
    fun warnsUntilRenewed() {
        val end = Clock.System.now() + 25.hours
        val planned = mutableListOf<SigningExpiry>()
        val store = SigningStore(ApplicationProvider.getApplicationContext<Application>().keyValueStore(SigningStore.PREFS), SigningPeriod(end - 7.days, end)) { planned += it }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                Surface { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { SigningCard(store); SigningSection(store) } }
            }
        }
        rule.onNodeWithText("sonst startet die App danach nicht mehr", substring = true).assertExists()
        val view = activity.window.decorView
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(shot))
        File("build/ui-previews").apply { mkdirs() }.resolve("signierung.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.onAllNodesWithText("Schon erneuert").onFirst().performClick()
        rule.onNodeWithText("sonst startet die App danach nicht mehr", substring = true).assertDoesNotExist()
        rule.onNodeWithText("noch 6 Tage", substring = true).assertExists()
        assertFalse(planned.single().estimated)
    }

    @Test
    fun textsNameTheDay() {
        val zone = TimeZone.of("Europe/Berlin")
        val end = Instant.parse("2026-12-29T17:00:00Z")
        assertEquals("heute um 18:00 Uhr", expiryText(end, end - 2.hours, zone))
        assertEquals("morgen um 18:00 Uhr", expiryText(end, end - 1.days, zone))
        assertEquals("am Dienstag, 29. Dezember, um 18:00 Uhr", expiryText(end, end - 2.days, zone))
        assertEquals("Gültig bis Dienstag, 29. Dezember, 18:00 Uhr (noch 6 Tage)", validityText(SigningExpiry(end, false), end - 6.days, zone))
        assertEquals("Gültig bis spätestens Dienstag, 29. Dezember, 18:00 Uhr (noch 1 Tag)", validityText(SigningExpiry(end, true), end - 1.days, zone))
    }
}
