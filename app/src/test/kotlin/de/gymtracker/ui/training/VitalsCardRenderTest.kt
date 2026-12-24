package de.gymtracker.ui.training

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import kotlin.math.sin
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet die Pulskarte. Das Bild landet in `app/build/ui-previews`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h290dp-night-xhdpi")
class VitalsCardRenderTest {
    private fun render(name: String, vitals: WorkoutVitals) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { GymTrackerTheme { Surface(color = MaterialTheme.colorScheme.background) { VitalsCard(vitals, Modifier.padding(16.dp)) } } }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/ui-previews").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue((0 until bitmap.height step 5).flatMap { y -> (0 until bitmap.width step 5).map { bitmap.getPixel(it, y) } }.toSet().size > 5)
    }

    /** Sätze heben den Puls, Pausen senken ihn, dazwischen eine Messlücke. */
    @Test
    fun workout() = render("puls", WorkoutVitals(5, List(700) { i -> if (i in 300..320) 0 else (112 + 22 * sin(i / 9.0) + i / 40).toInt() }, 412.0))

    @Test
    fun onlyCalories() = render("puls-nur-kalorien", WorkoutVitals(5, emptyList(), 90.0))

    @Test
    fun singleValue() = render("puls-ein-wert", WorkoutVitals(5, listOf(90)))
}
