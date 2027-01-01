package de.gymtracker.ui.training

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.gymtracker.data.stats.BodyMapData
import de.gymtracker.data.stats.BodyMapSide
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Die Überblick-Kacheln dürfen durch lange Werte oder große Schrift nicht höher werden. Bilder in `app/build/ui-previews`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w360dp-h844dp-night-xhdpi")
class OverviewTilesRenderTest {
    private val emptyMap = BodyMapSide(listOf(0f, 0f, 100f, 200f), emptyList()).let { BodyMapData(it, it) }

    private fun height(name: String, weight: String, unit: String, fat: Double?, fontScale: Float): Float {
        var bounds = Rect.Zero
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.padding(16.dp)) {
                            Box(Modifier.onGloballyPositioned { bounds = it.boundsInRoot() }) {
                                OverviewTiles(
                                    habitDays = List(35) { it % 3 == 0 }, daysThisWeek = 2, bodyWeightText = weight, weightUnit = unit,
                                    bodyFatPercent = fat, weightTrend = listOf(83.0, 82.6, 82.22), bodyMap = emptyMap, weekMuscles = emptyMap(),
                                    weekSets = 42, weeklyTonnage = listOf(9.0, 12.0, 13.97), tonnageText = "13,97 t",
                                    onOpenCalendar = {}, onOpenBody = {}, onOpenProgress = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/ui-previews").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bounds.height
    }

    @Test
    fun longWeightKeepsTileHeight() = assertEquals(height("kacheln-kurz", "80", "kg", null, 1f), height("kacheln-lang", "102,22", "kg", 19.0, 1f))

    @Test
    fun longWeightKeepsTileHeightWithLargeFont() =
        assertEquals(height("kacheln-gross-kurz", "80", "kg", null, 1.3f), height("kacheln-gross-lang", "225,25", "lb", 19.0, 1.3f))
}
