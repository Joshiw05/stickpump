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
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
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
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.MetricSource
import de.gymtracker.data.db.entity.TargetSource
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.NutritionSetup
import de.gymtracker.shared.resources.*
import de.gymtracker.ui.common.stringResource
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
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Zeichnet wichtige Ansichten auf Englisch bei deutschem Gerät (Beispieldaten), um abgeschnittene oder noch deutsche Texte zu finden. Bilder: `app/build/ui-previews-en`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "de-w390dp-h844dp-night-xhdpi")
class EnglishRenderTest {
    // Vor allen Feldern: Enum-Texte (z. B. Meal) entstehen beim ersten Zugriff in der dann gültigen Sprache.
    init {
        AppLocale.language = AppLanguage.EN
        // Das Gerät bleibt deutsch (Qualifier "de"): So zeigt sich, wenn Ressourcentexte nicht der App-Sprache folgen.
        java.util.Locale.setDefault(java.util.Locale.GERMAN)
    }

    private val today = LocalDate(2026, 12, 21)
    private val target = CalorieTargetEntity(1, today.toEpochDays(), PhaseType.CUT, today.toEpochDays() - 30, 2230, 176, 242, 62, 2840, TargetSource.SETUP)
    private val oats = Nutrients(348.0, 13.2, 55.0, 6.7)
    private fun entry(id: Long, meal: Meal, name: String, g: Double, n: Nutrients) = FoodEntryEntity(id, today.toEpochDays(), meal, name, g, n)
    private val entries = listOf(
        entry(1, Meal.BREAKFAST, "Hafer Flocken", 60.0, oats),
        entry(2, Meal.LUNCH, "Reis gekocht", 250.0, Nutrients(120.0, 2.5, 26.0, 0.3)),
        entry(3, Meal.SNACK, "Apfel roh", 150.0, Nutrients(58.0, 0.3, 12.0, 0.4)),
    )

    @Before fun english() { AppLocale.language = AppLanguage.EN }
    @After fun german() { AppLocale.language = AppLanguage.DE }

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
        File("build/ui-previews-en").apply { mkdirs() }.resolve("en-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(colors.size > 5, "$name ist leer")
    }

    @Test
    fun today() = render("today") { TodayContent(TodayState(today, today, entries, target), {}, {}, {}) }

    @Test
    fun amountWithQuality() = render("amount") {
        Column {
            listOf(
                Triple("Hafer Flocken", oats, NutrientDetails(0.7, 1.2, 10.0, 0.02)),
                Triple("Nutella", Nutrients(539.0, 6.3, 57.5, 30.9), NutrientDetails(56.3, 10.6, null, 0.11)),
            ).forEach { (name, n, d) -> AmountContent(name, "", n, 60.0, emptyList(), "Add", {}, details = d) }
        }
    }

    @Test
    fun onboardingParts() = render("onboarding-parts") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { PartsPage(AppPart.entries.toSet(), {}) }
    }

    @Test
    fun setupBody() = render("setup-body") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NutritionSetupPage(NutritionStep.BODY, NutritionSetup(heightCm = 181.0, weightKg = 80.0, birthYear = 1996), null, {})
        }
    }

    @Test
    fun setupActivity() = render("setup-activity") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            NutritionSetupPage(NutritionStep.ACTIVITY, NutritionSetup(activity = ActivityLevel.LOW, trainingsPerWeek = 5), null, {})
        }
    }

    @Test
    fun setupTarget() = render("setup-target") {
        Column(Modifier.padding(20.dp)) { NutritionSetupPage(NutritionStep.TARGET, NutritionSetup(), CalorieTarget(2230, 176, 242, 62, 2840), {}, animate = false) }
    }

    @Test
    fun customFoods() = render("custom-foods") {
        val foods = listOf(CustomFoodEntity(1, "Omas Linsensuppe", Nutrients(74.0, 4.8, 9.6, 1.7), portionG = 400.0))
        CustomFoodsContent(CustomFoodsState(foods, setOf(1)), {}, {}, {}, {}, {}, {})
    }

    @Test
    fun coach() = render("coach") {
        val now = currentDay()
        val weights = List(12) { i ->
            val at = now.minusDays(24 - i * 2).atTime(7, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            BodyMetricEntity(i.toLong() + 1, timestampMs = at, weightKg = 82.2 - i * 0.18, source = MetricSource.MANUAL)
        }
        val check = de.gymtracker.core.nutrition.CheckIn(CheckInStatus.CHANGE, "Eat a bit more: 2,400 kcal per day.", listOf("Your weight is trending down."), CalorieTarget(2400, 176, 274, 67, 2840))
        CoachContent(CoachState(target, check, List(14) { now.minusDays(13 - it) to 2100 + it * 23 % 300 }), weights, busy = false, onAnswer = {}, onAddWeight = {}, onEditGoal = {}, animate = false)
    }

    @Test
    fun resourceTextsAndWeekdays() = render("resource-texts") {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Res.string.nav_dashboard, Res.string.nav_more, Res.string.dash_last_30_days, Res.string.workout_finish,
                Res.string.workout_finish_title, Res.string.workout_finish_text, Res.string.set_col_set, Res.string.set_col_reps,
                Res.string.workout_add_set, Res.string.workout_chip_note, Res.string.set_type_working, Res.string.set_type_warmup,
                Res.string.set_type_drop, Res.string.calendar_today, Res.string.calendar_no_training,
            ).forEach { androidx.compose.material3.Text(stringResource(it)) }
            de.gymtracker.ui.training.WeekTiles(List(14) { it % 3 == 0 }, Color.White, Color.DarkGray)
        }
    }

    @Test
    fun more() = render("more") { de.gymtracker.ui.settings.SettingsScreen(de.gymtracker.ui.nutrition.AppPart.WORKOUT, {}, {}, {}, {}, {}, {}, {}) }

    @Test
    fun stepsPermission() = render("steps-permission") {
        Column(Modifier.padding(20.dp)) { de.gymtracker.ui.training.StepsCard(de.gymtracker.data.health.StepsState.NeedsPermission, today, "Health Connect", {}) }
    }
}
