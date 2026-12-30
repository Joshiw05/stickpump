package de.gymtracker.ui.body

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.gymtracker.core.health.BodyTrend
import de.gymtracker.core.health.TrendPoint
import de.gymtracker.core.model.WeightUnit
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

/** Zeichnet die Verlaufskarten von „Körperdaten“ mit Beispieldaten nach `app/build/ui-previews/koerperdaten-*.png`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h1500dp-night-xhdpi")
class BodyDataRenderTest {
    private val day = 24L * 3600 * 1000
    private val t0 = 1_800_000_000_000L
    private fun series(base: Double, drift: Double, noise: Double) =
        (0 until 60).map { TrendPoint(t0 + it * (day * 3 / 2), base + drift * it / 60 + noise * sin(it * 1.7)) }

    private val state: BodyDataState = run {
        val w = series(80.0, 2.4, 0.6)
        val f = series(17.0, 1.3, 0.35)
        val mk = series(36.2, 0.4, 0.15)
        val mp = mk.zip(w) { m, g -> TrendPoint(m.timeMs, m.value / g.value * 100) }
        BodyDataState(
            weights = w, weightAverage = BodyTrend.movingAverage(w), weightChange = BodyTrend.change(w),
            bodyFat = f, bodyFatChange = BodyTrend.change(f),
            bodyFatKg = f.zip(w) { p, g -> TrendPoint(p.timeMs, p.value * g.value / 100) },
            muscleKg = mk, musclePercent = mp, muscleKgChange = BodyTrend.change(mk), musclePercentChange = BodyTrend.change(mp),
            loaded = true,
        )
    }

    @Test fun trends() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        bodyTrendItems(state, WeightUnit.KG)
                    }
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val m = activity.resources.displayMetrics
        root.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, m.widthPixels, m.heightPixels)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val colors = (0 until bitmap.height step 7).flatMap { y -> (0 until bitmap.width step 7).map { x -> bitmap.getPixel(x, y) } }.toSet()
        File("build/ui-previews").apply { mkdirs() }.resolve("koerperdaten-verlauf.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(colors.size > 5, "Körperdaten ist leer")
    }
}
