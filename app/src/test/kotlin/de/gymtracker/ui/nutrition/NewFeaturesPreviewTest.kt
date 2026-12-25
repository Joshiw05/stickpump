package de.gymtracker.ui.nutrition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.MealTemplateEntity
import de.gymtracker.data.db.entity.MealTemplateItemEntity
import de.gymtracker.data.db.entity.MealTemplateWithItems
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.ui.AppUpdate
import de.gymtracker.ui.settings.StorageStatus
import de.gymtracker.ui.settings.UpdateReadyCard
import de.gymtracker.ui.theme.GymTrackerTheme
import de.gymtracker.ui.training.systemTimerHelpText
import java.io.File
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet die neuen Ansichten aus 5.2 mit Beispieldaten für die Vorschau. Bilder landen in `app/build/ui-previews/neu`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h700dp-night-xhdpi")
class NewFeaturesPreviewTest {
    private val today = LocalDate(2026, 12, 21)
    private val target = CalorieTargetEntity(1, today.toEpochDays(), PhaseType.CUT, today.toEpochDays() - 30, 2230, 176, 242, 62, 2840, TargetSource.SETUP)
    private val oats = Nutrients(348.0, 13.2, 55.0, 6.7)
    private fun entry(id: Long, meal: Meal, name: String, g: Double, n: Nutrients, day: Long = today.toEpochDays()) = FoodEntryEntity(id, day, meal, name, g, n)
    private val yesterday = listOf(
        entry(1, Meal.BREAKFAST, "Hafer Flocken", 60.0, oats, today.toEpochDays() - 1),
        entry(2, Meal.BREAKFAST, "Skyr Natur (Arla)", 250.0, Nutrients(60.0, 11.0, 4.0, 0.2), today.toEpochDays() - 1),
        entry(3, Meal.LUNCH, "Reis gekocht", 250.0, Nutrients(120.0, 2.5, 26.0, 0.3), today.toEpochDays() - 1),
        entry(4, Meal.SNACK, "Apfel roh", 150.0, Nutrients(58.0, 0.3, 12.0, 0.4), today.toEpochDays() - 1),
    )
    private val shake = MealTemplateWithItems(
        MealTemplateEntity(1, "Mein Shake"),
        listOf(
            MealTemplateItemEntity(1, 1, "Whey Protein", 40.0, Nutrients(380.0, 78.0, 6.0, 5.0)),
            MealTemplateItemEntity(2, 1, "Vollmilch 3,5 %", 300.0, Nutrients(65.0, 3.3, 4.8, 3.6)),
            MealTemplateItemEntity(3, 1, "Banane", 120.0, Nutrients(88.0, 1.1, 20.0, 0.2)),
        ),
    )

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
        File("build/ui-previews/neu").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(colors.size > 5, "$name ist leer")
    }

    /** Ein Dialog so, wie ihn Material zeigt: abgerundete Fläche mit Titel, Text und Knöpfen. Fenster eines echten Dialogs zeichnet der Test nicht. */
    @Composable
    private fun DialogFrame(title: String, confirm: String, dismiss: String, body: @Composable () -> Unit) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    body()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClick = {}) { Text(dismiss) }
                        TextButton(onClick = {}) { Text(confirm) }
                    }
                }
            }
        }
    }

    @Test
    fun copyFromPreviousDay() = render("1-tag-kopieren") {
        // Mittagessen und Abendessen sind heute schon belegt oder gestern leer: Es erscheinen Knöpfe nur bei den Mahlzeiten mit Gestern-Inhalt.
        TodayContent(
            TodayState(today, today, listOf(entry(9, Meal.DINNER, "Pizza Margherita", 450.0, Nutrients(250.0, 10.0, 30.0, 9.0))), target, yesterday),
            {}, {}, {},
        )
    }

    @Test
    fun portionStepper() = render("2-menge-gramm") {
        AmountContent("Hafer Flocken", "", oats, 100.0, listOf("100 g" to 100.0), "Eintragen", {}, portionG = 50.0)
    }

    @Test
    fun portionStepperByPortion() = render("2b-menge-portion") {
        AmountContent("Hafer Flocken", "", oats, 150.0, listOf("100 g" to 100.0), "Eintragen", {}, portionG = 50.0, startByPortion = true)
    }

    @Test
    fun saveTemplateName() = render("4b-vorlage-speichern") {
        val meal = listOf(
            entry(1, Meal.BREAKFAST, "Hafer Flocken", 60.0, oats), entry(2, Meal.BREAKFAST, "Skyr Natur (Arla)", 250.0, Nutrients(60.0, 11.0, 4.0, 0.2)),
            entry(3, Meal.BREAKFAST, "Kaffee mit Milch", 200.0, Nutrients(12.0, 0.7, 1.0, 0.6)), entry(4, Meal.BREAKFAST, "Banane", 120.0, Nutrients(88.0, 1.1, 20.0, 0.2)),
        )
        DialogFrame("Als Vorlage speichern", "Speichern", "Abbrechen") { TemplateSaveContent(meal, setOf(1L, 2L, 4L), {}, "Mein Frühstück", {}) }
    }

    @Test
    fun templatesInSearch() = render("3-vorlagen-suche") {
        FoodAddContent(
            Meal.BREAKFAST, "",
            FoodAddState(
                recent = listOf("Hafer Flocken" to "", "Skyr Natur" to "Arla").map { FoodChoice(FoodItem(it.first, it.second, oats, 50.0), 60.0) },
                templates = listOf(shake, shake.copy(template = MealTemplateEntity(2, "Haferbrei"), items = shake.items.take(2))),
            ),
            {}, {}, {}, {}, {}, canScan = true,
        )
    }

    @Test
    fun templateDialog() = render("4-vorlage-eintragen") {
        DialogFrame("Mein Shake", "Eintragen", "Abbrechen") { TemplateContent(shake, 1.5, {}, {}) }
    }

    @Test
    fun shareOffer() = render("5-teilen-frage") {
        DialogFrame(tr("Mit Open Food Facts teilen?", "Share with Open Food Facts?"), tr("Teilen ansehen", "Review and share"), tr("Nicht teilen", "Do not share")) { Text(shareOfferText()) }
    }

    @Test
    fun torch() = render("6-taschenlampe") {
        Box(Modifier.fillMaxSize().background(Color(0xFF202020))) {
            ScanFrame()
            Box(Modifier.align(Alignment.BottomCenter)) { de.gymtracker.ui.nutrition.TorchButton(false, {}) }
        }
    }

    @Test
    fun torchOn() = render("6b-taschenlampe-an") {
        Box(Modifier.fillMaxSize().background(Color(0xFF202020))) {
            ScanFrame()
            Box(Modifier.align(Alignment.BottomCenter)) { de.gymtracker.ui.nutrition.TorchButton(true, {}) }
        }
    }

    @Test
    fun updateCard() = render("7-update-hinweis") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            UpdateReadyCard(object : AppUpdate { override val ready = MutableStateFlow(true); override fun apply() {} })
        }
    }

    @Test
    fun storageUnprotected() = render("8a-speicher-nicht-geschuetzt") {
        Column(Modifier.padding(16.dp)) { StorageStatus(false, false) {} }
    }

    @Test
    fun storageProtected() = render("8b-speicher-geschuetzt") {
        Column(Modifier.padding(16.dp)) { StorageStatus(true, false) {} }
    }

    @Test
    fun systemTimer() = render("9-systemtimer") {
        DialogFrame(tr("Systemtimer", "System timer"), tr("Starten", "Start"), tr("Abbrechen", "Cancel")) { Text(systemTimerHelpText()) }
    }
}
