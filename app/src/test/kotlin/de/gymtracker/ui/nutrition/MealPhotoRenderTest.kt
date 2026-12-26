package de.gymtracker.ui.nutrition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.ui.settings.MealPhotoSettingsContent
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet die Foto-Erkennung mit Beispieldaten nach `app/build/ui-previews/foto-*.png`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h844dp-night-xhdpi")
class MealPhotoRenderTest {
    /** Rendert [content] und prüft, dass wirklich etwas gezeichnet wurde. */
    private fun render(name: String, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            GymTrackerTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
        }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val metrics = activity.resources.displayMetrics
        root.measure(View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val colors = (0 until bitmap.height step 7).flatMap { y -> (0 until bitmap.width step 7).map { x -> bitmap.getPixel(x, y) } }.toSet()
        File("build/ui-previews").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(colors.size > 5, "$name ist leer")
    }

    /** Gezeichneter Teller statt eines echten Fotos. */
    private val photo: ByteArray by lazy {
        val b = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        fun dot(color: Long, x: Float, y: Float, r: Float) = c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() })
        c.drawColor(0xFF4A382E.toInt())
        dot(0xFFE4E3DE, 400f, 300f, 270f); dot(0xFFF6F4EF, 400f, 300f, 205f); dot(0xFF6B3A1C, 380f, 320f, 150f)
        dot(0xFFE9CE8C, 330f, 190f, 55f); dot(0xFFE9CE8C, 445f, 180f, 55f); dot(0xFFE9CE8C, 520f, 260f, 55f); dot(0xFF6A2A5C, 480f, 390f, 65f)
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }
    private val hint = "Sauerbraten mit Rotkohl und 3 Klößen"
    private fun food(name: String, kcal: Double, p: Double, c: Double, f: Double) = FoodItem(name, "", Nutrients(kcal, p, c, f), null, foodId = 1)
    private val rows = listOf(
        PhotoRow(0, "Sauerbraten", food("Rinderbraten ohne Sauce", 228.0, 28.0, 0.0, 13.0), 250.0, substitute = true),
        PhotoRow(1, "Rotkohl", food("Rotkohl mit Apfel gedünstet", 62.0, 1.3, 7.0, 2.6), 150.0),
        PhotoRow(2, "Klöße", food("Kartoffelklöße halb und halb", 105.0, 3.8, 19.3, 1.0), 270.0, note = "3 Stück aus deinem Hinweis, je 90 g"),
        PhotoRow(3, "Soße", food("Grundsauce dunkel/braun", 76.0, 1.5, 6.0, 5.0), 100.0),
    )
    /** Mit gemerkter Auswahl und einem nicht gefundenen Lebensmittel. */
    private val special = rows.take(1) + rows[1].copy(remembered = true) + rows[2] + PhotoRow(4, "Dunkles Etwas", null, 40.0)

    private fun show(name: String, state: MealPhotoState) = render(name) { MealPhotoContent(state, Meal.DINNER, animate = false) }

    @Test fun entry() = render("foto-1-einstieg") { FoodAddContent(Meal.DINNER, "", FoodAddState(), {}, {}, {}, {}, {}, canScan = true, onPhoto = {}) }
    @Test fun describe() = show("foto-2-beschreibung", MealPhotoState(PhotoStep.DESCRIBE, photo, hint))
    @Test fun describeEmpty() = show("foto-2b-leer", MealPhotoState(PhotoStep.DESCRIBE, photo, problem = "Auf dem Foto wurde nichts erkannt. Mit einer Beschreibung klappt es oft."))
    @Test fun waiting() = show("foto-3-warten", MealPhotoState(PhotoStep.WAIT, photo, hint))
    @Test fun result() = show("foto-4-ergebnis", MealPhotoState(PhotoStep.RESULT, photo, hint, rows))

    @Test
    @Config(qualifiers = "de-w390dp-h844dp-notnight-xhdpi")
    fun resultLight() = show("foto-4b-ergebnis-hell", MealPhotoState(PhotoStep.RESULT, photo, hint, special))

    @Test
    @Config(qualifiers = "de-w320dp-h568dp-night-xhdpi")
    fun resultSmall() = show("foto-4c-ergebnis-klein", MealPhotoState(PhotoStep.RESULT, photo, hint, special))

    @Test
    fun amount() = render("foto-5-menge") {
        AmountContent("Kartoffelklöße halb und halb", "", rows[2].food!!.per100, 270.0, emptyList(), "Übernehmen", {}, onDelete = {}, deleteLabel = "Entfernen", onOther = {}, onForget = {})
    }

    private fun settings(name: String, enabled: Boolean, model: PhotoModel, memory: Boolean = true) = render(name) { MealPhotoSettingsContent(enabled, model, memory, {}, {}, {}, {}, {}) }

    @Test fun settingsOff() = settings("foto-6-aus", false, PhotoModel.Missing())
    @Test fun settingsMissing() = settings("foto-7-laden", true, PhotoModel.Missing(true, "Die Verbindung ist zu oft abgebrochen. Du kannst den Download fortsetzen."), memory = false)
    @Test fun settingsLoading() = settings("foto-8-laedt", true, PhotoModel.Loading(1240, 3486))
    @Test fun settingsReady() = settings("foto-9-geladen", true, PhotoModel.Ready)
}
