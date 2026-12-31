package de.gymtracker.ui.nutrition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import android.content.Intent
import android.net.Uri
import de.gymtracker.GymTrackerApp
import de.gymtracker.MainActivity
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.settings.OnboardingStore
import java.io.File
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Bedient die ganze App: wechseln, abbrechen, einrichten, suchen, eintragen, Coach, zurück. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp-night-xhdpi")
class NutritionFlowTest {
    @get:Rule val rule = createEmptyComposeRule()

    /** Room antwortet auf eigenen Threads, darum warten statt nur auf Leerlauf zu setzen. */
    private fun waitFor(text: String) = try {
        rule.waitUntil(20_000) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)) // lässt auch delay() ablaufen
            rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("\"$text\" erscheint nicht. Zu sehen ist:\n" + rule.onAllNodes(isRoot()).printToString(30), e)
    }
    private fun tap(text: String): SemanticsNodeInteraction = rule.onNodeWithText(text).also { it.performClick() }
    private fun ActivityScenario<MainActivity>.shot(name: String) {
        rule.waitForIdle()
        onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            // Die Kachel-Animation des Dashboards zeichnet nur mit Hardware-Rendering.
            System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
            PixelCopy.request(a.window, b, { }, Handler(Looper.getMainLooper()))
            File("build/ui-previews").apply { mkdirs() }.resolve("app-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun wholeFlow() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("install", 0).edit().putBoolean("known", true).commit()
        OnboardingStore(ctx).markDone()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Dashboard")
            scenario.shot("dashboard")

            // Einrichtung abbrechen führt zurück ins Workout.
            rule.onNodeWithContentDescription(AppPart.NUTRITION.switchLabel).performClick()
            waitFor("Was ist dein Ziel?")
            tap("Abbrechen")
            waitFor("Training starten")

            rule.onNodeWithContentDescription(AppPart.NUTRITION.switchLabel).performClick()
            waitFor("Was ist dein Ziel?")
            tap("Abnehmen")
            scenario.shot("einrichtung-ziel")
            tap("Weiter")
            waitFor("Über dich")
            rule.onNode(hasSetTextAction() and hasText("Größe (cm)")).performTextInput("181")
            rule.onNode(hasSetTextAction() and hasText("Gewicht (kg)")).performTextInput("80")
            rule.onNode(hasSetTextAction() and hasText("Geburtsjahr")).performTextInput("1996")
            tap("Weiter")
            waitFor("Wie aktiv ist dein Alltag?")
            tap("Weiter")
            waitFor("Dein Startziel")
            tap("Los geht's")

            waitFor("Noch übrig")
            rule.onNodeWithContentDescription("Frühstück: Lebensmittel eintragen").performClick()
            waitFor("Suche nach einem Lebensmittel")
            rule.onNode(hasSetTextAction()).performTextInput("Haferfl")
            waitFor("Kölln")
            scenario.shot("suche")
            rule.onAllNodesWithText("Hafer", substring = true)[1].performClick()
            waitFor("Hochwertig")
            waitFor("Alle Nährwerte")
            tap("Alle Nährwerte")
            waitFor("davon Zucker")
            // Das Blatt liegt in einem eigenen Fenster, scenario.shot sieht es nicht.
            val sheet = ShadowDialog.getLatestDialog().window!!.decorView
            val bitmap = Bitmap.createBitmap(sheet.width, sheet.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { sheet.draw(Canvas(bitmap)) }
            File("build/ui-previews/app-menge-alle-naehrwerte.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tap("Eintragen")
            waitFor("Zuletzt gegessen")
            rule.onNodeWithContentDescription("Zurück").performClick()
            waitFor("Noch übrig")
            scenario.shot("heute")

            // Mitten in der Überblende sind beide Teile zu sehen.
            rule.mainClock.autoAdvance = false
            rule.onNodeWithContentDescription(AppPart.WORKOUT.switchLabel).performClick()
            repeat(3) {
                rule.mainClock.advanceTimeBy(160)
                scenario.shot("ueberblende-$it")
            }
            rule.mainClock.autoAdvance = true
            waitFor("Training starten")
            rule.onNodeWithContentDescription(AppPart.NUTRITION.switchLabel).performClick()
            waitFor("Noch übrig")

            rule.onNodeWithContentDescription("Coach").performClick()
            waitFor("Nächster Check-in")
            scenario.shot("coach")

            // Mehr in der Ernährung: Einstellungen mit der Gruppe "Ernährung".
            rule.onNodeWithContentDescription("Mehr").performClick()
            waitFor("Eigene Lebensmittel")
            waitFor("Abnehmen · 181 cm")
            scenario.shot("einstellungen")
            tap("Allgemein und Einheit")
            waitFor("Beim Öffnen zeigen")
            scenario.shot("einstellungen-allgemein")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitFor("Eigene Lebensmittel")

            // Eigene Lebensmittel: eins abwählen, den Rest über das Teilen-Menü weitergeben.
            waitFor("Noch keine angelegt")
            val app = ctx as GymTrackerApp
            runBlocking {
                app.graph.foods.saveCustom(CustomFoodEntity(name = "Proteinriegel", per100 = Nutrients(362.0, 33.0, 31.0, 12.0)))
                app.graph.foods.saveCustom(CustomFoodEntity(name = "Privates Rezept", per100 = Nutrients(74.0, 4.8, 9.6, 1.7)))
            }
            waitFor("2 angelegt, exportieren")
            tap("Eigene Lebensmittel")
            waitFor("2 Lebensmittel exportieren")
            tap("Privates Rezept")
            waitFor("1 Lebensmittel exportieren")
            tap("1 Lebensmittel exportieren")
            var chooser: Intent? = null
            rule.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idle()
                chooser = shadowOf(app).nextStartedActivity ?: chooser
                chooser != null
            }
            val send = chooser!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
            val uri = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            assertTrue("Proteinriegel" in text && "Privates Rezept" !in text, text)
            assertTrue(uri.lastPathSegment!!.startsWith("Stickpump-Lebensmittel-"), uri.toString())

            // Zurück geht erst zu "Heute", dann ins Workout.
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitFor("Eigene Lebensmittel")
            rule.onNodeWithContentDescription("Heute").performClick()
            waitFor("Noch übrig")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitFor("Training starten")
            rule.waitUntil(5_000) { rule.onAllNodesWithText("Noch übrig").fetchSemanticsNodes().isEmpty() }

            // Mehr im Workout: Übungen und die Gruppe "Training", kein Kalender und keine Körperdaten mehr.
            rule.onNodeWithContentDescription("Mehr").performClick()
            waitFor("Training und Timer")
            waitFor("Übungen")
            assertTrue(rule.onAllNodesWithText("Kalender").fetchSemanticsNodes().isEmpty())
            assertTrue(rule.onAllNodesWithText("Körperdaten").fetchSemanticsNodes().isEmpty())
            scenario.shot("einstellungen-workout")
        }
    }
}
