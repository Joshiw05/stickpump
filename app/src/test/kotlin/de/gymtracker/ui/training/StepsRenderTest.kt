package de.gymtracker.ui.training

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import de.gymtracker.data.health.StepsHistory
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet die Schritte-Seite mit Beispieldaten. Das Bild landet in `app/build/ui-previews`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h844dp-night-xhdpi")
class StepsRenderTest {
    private val sample = List(90) { i -> 3_000L + (i * 7919L) % 9_500L }

    private fun render(name: String, history: StepsHistory?) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    StepsContent(history, true, LocalDate(2026, 12, 24), "Health Connect", onBack = {}, onUnlock = {})
                }
            }
        }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/ui-previews").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue((0 until bitmap.height step 5).flatMap { y -> (0 until bitmap.width step 5).map { bitmap.getPixel(it, y) } }.toSet().size > 5)
    }

    @Test fun week() = render("schritte", StepsHistory(sample, goal = 10_000))

    @Test fun withoutHistoryPermission() = render("schritte-freigabe", StepsHistory(sample.takeLast(30), unlockPermission = "H", goal = 10_000))

    @Test fun nothingAvailable() = render("schritte-leer", null)
}
