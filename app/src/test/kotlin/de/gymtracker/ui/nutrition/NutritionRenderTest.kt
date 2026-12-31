package de.gymtracker.ui.nutrition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.dp
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.nutrition.ActivityLevel
import de.gymtracker.core.nutrition.CalorieTarget
import de.gymtracker.core.nutrition.CheckIn
import de.gymtracker.core.nutrition.CheckInStatus
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.NutrientDetails
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.time.minusDays
import de.gymtracker.core.time.today as currentDay
import de.gymtracker.data.db.entity.BodyMetricEntity
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.ShareStatus
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.NutritionSetup
import de.gymtracker.ui.onboarding.PartsPage
import de.gymtracker.ui.settings.CustomFoodsContent
import de.gymtracker.ui.settings.CustomFoodsState
import de.gymtracker.ui.theme.GymTrackerTheme
import java.io.File
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet die Ansichten der Ernährung mit Beispieldaten. Bilder landen in `app/build/ui-previews`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h844dp-night-xhdpi")
class NutritionRenderTest {
    private val today = LocalDate(2026, 12, 21)
    private val target = CalorieTargetEntity(1, today.toEpochDays(), PhaseType.CUT, today.toEpochDays() - 30, 2230, 176, 242, 62, 2840, TargetSource.SETUP)
    private val oats = Nutrients(348.0, 13.2, 55.0, 6.7)
    private fun entry(id: Long, meal: Meal, name: String, g: Double, n: Nutrients) = FoodEntryEntity(id, today.toEpochDays(), meal, name, g, n)
    private val entries = listOf(
        entry(1, Meal.BREAKFAST, "Hafer Flocken", 60.0, oats),
        entry(2, Meal.BREAKFAST, "Skyr Natur (Arla)", 250.0, Nutrients(60.0, 11.0, 4.0, 0.2)),
        entry(3, Meal.LUNCH, "Reis gekocht", 250.0, Nutrients(120.0, 2.5, 26.0, 0.3)),
        entry(4, Meal.LUNCH, "Hähnchenbrustfilet", 200.0, Nutrients(110.0, 23.0, 0.0, 1.5)),
        entry(5, Meal.SNACK, "Apfel roh", 150.0, Nutrients(58.0, 0.3, 12.0, 0.4)),
    )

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

    @Test
    fun today() = render("heute") { TodayContent(TodayState(today, today, entries, target), {}, {}, {}) }

    @Test
    @Config(qualifiers = "w390dp-h844dp-notnight-xhdpi")
    fun todayLightAndOverTarget() = render("heute-hell") {
        TodayContent(TodayState(today.minusDays(1), today, entries + entry(6, Meal.DINNER, "Pizza Margherita", 450.0, Nutrients(250.0, 10.0, 30.0, 9.0)), target), {}, {}, {})
    }

    @Test
    fun addFood() = render("eintragen") {
        FoodAddContent(
            Meal.BREAKFAST, "Haferfl",
            FoodAddState(results = listOf("Hafer Flocken" to "", "Köllnflocken Blütenzart" to "Kölln", "Zarte Haferflocken" to "Golden Bridge").map { FoodChoice(FoodItem(it.first, it.second, oats, 50.0)) }),
            {}, {}, {}, {}, {}, canScan = true,
        )
    }

    @Test
    fun amount() = render("menge") { AmountContent("Hafer Flocken", "", oats, 60.0, listOf("1 Portion" to 50.0, "100 g" to 100.0, "Zuletzt" to 60.0), "Eintragen", {}) }

    @Test
    fun amountWithQuality() = render("menge-ampel") {
        Column {
            listOf(
                Triple("Hafer Flocken", oats, NutrientDetails(0.7, 1.2, 10.0, 0.02)),
                Triple("Hühnerei roh", Nutrients(135.0, 13.2, 0.3, 9.0), NutrientDetails(0.3, 2.4, 0.0, 0.36)),
                Triple("Nutella", Nutrients(539.0, 6.3, 57.5, 30.9), NutrientDetails(56.3, 10.6, null, 0.11)),
            ).forEach { (name, n, d) -> AmountContent(name, "", n, 60.0, emptyList(), "Eintragen", {}, details = d) }
        }
    }

    private fun coach(status: CheckInStatus, headline: String, reasons: List<String>, proposal: CalorieTarget?) = @Composable {
        val now = currentDay()
        val weights = List(12) { i ->
            val at = now.minusDays(24 - i * 2).atTime(7, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            BodyMetricEntity(i.toLong() + 1, timestampMs = at, weightKg = 82.2 - i * 0.18 + (i % 3) * 0.2, source = MetricSource.MANUAL)
        }
        CoachContent(
            CoachState(target, CheckIn(status, headline, reasons, proposal), List(14) { now.minusDays(13 - it) to if (it == 5) 0 else 2100 + it * 23 % 300 }),
            weights, busy = false, onAnswer = {}, onAddWeight = {}, onEditGoal = {}, animate = false,
        )
    }

    @Test
    fun coachChange() = render(
        "coach-vorschlag",
        coach(
            CheckInStatus.CHANGE, "Iss etwas mehr: 2.400 kcal pro Tag.",
            listOf(
                "Du isst im Schnitt 2.230 kcal pro Tag, dein Gewicht sinkt im Trend um 0,56 kg (0,7 %) pro Woche. Daraus ergibt sich ein Bedarf von etwa 2.840 kcal.",
                "Deine Kraft ist um 6,0 % gefallen. Ich nehme Tempo raus (0,5 % pro Woche), um Muskeln zu schützen.",
            ),
            CalorieTarget(2400, 176, 274, 67, 2840),
        ),
    )

    @Test
    fun onboardingParts() = render("onboarding-teile") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { PartsPage(AppPart.entries.toSet(), {}) }
    }

    @Test
    fun setupBody() = render("einrichtung-angaben") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NutritionSetupPage(NutritionStep.BODY, NutritionSetup(heightCm = 181.0, weightKg = 80.0, birthYear = 1996), null, {})
        }
    }

    @Test
    fun setupActivity() = render("einrichtung-alltag") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NutritionSetupPage(NutritionStep.ACTIVITY, NutritionSetup(activity = ActivityLevel.LOW, trainingsPerWeek = 5), null, {})
        }
    }

    @Test
    fun scanFrame() = render("scan-rahmen") { Box(Modifier.background(Color(0xFF8A7F72))) { ScanFrame() } }

    @Test
    fun customFoods() = render("eigene-lebensmittel") {
        val foods = listOf(
            CustomFoodEntity(1, "Erdnussmus grob", Nutrients(618.0, 27.0, 12.0, 50.0), barcode = "96385074"),
            CustomFoodEntity(2, "Omas Linsensuppe", Nutrients(74.0, 4.8, 9.6, 1.7), portionG = 400.0),
            CustomFoodEntity(3, "Proteinriegel Kakao", Nutrients(362.0, 33.0, 31.0, 12.0), barcode = "4001724819806"),
            CustomFoodEntity(4, "Rühls Bestes Hähnchen", Nutrients(371.0, 74.0, 6.6, 6.2), barcode = "4255773600087", brand = "Rühl", shareStatus = ShareStatus.CREATED, sharedDay = 20_446),
            CustomFoodEntity(5, "Skyr Natur", Nutrients(63.0, 11.0, 4.0, 0.2), barcode = "4006381333931", brand = "Ehrmann", shareStatus = ShareStatus.EXISTS, sharedDay = 20_446),
            CustomFoodEntity(6, "Wiegeware", Nutrients(120.0, 5.0, 20.0, 2.0), barcode = "0484144626812"),
        )
        CustomFoodsContent(CustomFoodsState(foods, setOf(2)), {}, {}, {}, {}, {}, {})
    }

    @Test
    fun setupTarget() = render("einrichtung-startziel") {
        Column(Modifier.padding(20.dp)) { NutritionSetupPage(NutritionStep.TARGET, NutritionSetup(), CalorieTarget(2230, 176, 242, 62, 2840), {}, animate = false) }
    }

    @Test
    fun waveStartsEmptyAndCoversTheWholeScreen() {
        val size = Size(780f, 1688f)
        val corner = Offset(700f, 80f)
        assertTrue(RevealWave(0f, corner, 2f).path(size).isEmpty)
        val end = android.graphics.Region().apply {
            setPath(RevealWave(1f, corner, 2f).path(size).asAndroidPath(), android.graphics.Region(0, 0, 780, 1688))
        }
        listOf(0 to 0, 779 to 0, 0 to 1687, 779 to 1687).forEach { (x, y) -> assertTrue(end.contains(x, y), "$x/$y") }
    }

    @Test
    fun coachWaiting() = render("coach-wartet", coach(CheckInStatus.NOT_DUE, "Nächster Check-in in 5 Tagen.", emptyList(), null))

    @Test
    fun coachNeedsData() = render(
        "coach-daten",
        coach(CheckInStatus.NEEDS_DATA, "Ich brauche noch etwas mehr Daten. Dein Ziel bleibt so lange gleich.", listOf("Wägungen zählen erst ab dem 29.12., eine Woche nach dem Start deines Ziels. Die 13 davor gehören zu deinem früheren Essen und würden den Bedarf verfälschen.", "Bisher zählen 1 von 6 nötigen Wiegetagen, verteilt über mindestens 14 Tage. Auswerten kann ich frühestens in 13 Tagen."), null),
    )
}
