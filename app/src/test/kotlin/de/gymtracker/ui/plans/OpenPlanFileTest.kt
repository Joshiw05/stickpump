package de.gymtracker.ui.plans

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.GymTrackerApp
import de.gymtracker.MainActivity
import de.gymtracker.core.model.ProgramGoal
import de.gymtracker.data.program.ProgramJson
import de.gymtracker.data.settings.OnboardingStore
import de.gymtracker.data.settings.StartArea
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** "Öffnen mit Stickpump" auf eine geteilte Plandatei, so wie Android sie übergibt. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp-night-xhdpi")
class OpenPlanFileTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<GymTrackerApp>()

    private fun waitFor(text: String) = rule.waitUntil(20_000) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun view(uri: String, type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), type)

    private fun offered(uri: String, type: String) =
        app.packageManager.queryIntentActivities(view(uri, type).addCategory(Intent.CATEGORY_DEFAULT), 0).any { it.activityInfo.packageName == app.packageName }

    @Test
    fun androidOffersStickpumpForPlanFiles() {
        assertTrue(offered(DOWNLOAD, "application/octet-stream"), "Downloads-App ohne Dateiname")
        assertTrue(offered("content://media/external/files/Mein.Plan.stickpump", "application/json"), "Dateimanager mit Pfad")
        assertTrue(!offered("content://media/external/images/1", "image/jpeg"), "Bilder gehen Stickpump nichts an")
        assertTrue(!offered("content://media/external/files/daten.json", "application/json"), "Fremde JSON-Dateien auch nicht")
    }

    @Test
    fun openedFileIsPreviewedAndImportedEvenFromNutrition() = opensAndImports(StartArea.NUTRITION)

    /** Kaltstart direkt ins Workout: die Datei liegt schon bereit, bevor die Navigation steht. */
    @Test
    fun openedFileIsPreviewedAndImportedOnColdStart() = opensAndImports(StartArea.WORKOUT)

    private fun opensAndImports(area: StartArea) {
        app.getSharedPreferences("install", 0).edit().putBoolean("known", true).commit()
        OnboardingStore(app).markDone()
        val programs = app.graph.programs
        app.graph.settings.setStartArea(area)
        val id = runBlocking { programs.createProgram("Geteilter Plan", ProgramGoal.STRENGTH, Clock.System.now()) }
        val json = runBlocking { ProgramJson.toJson(programs.export(id)) }
        shadowOf(app.contentResolver).registerInputStreamSupplier(Uri.parse(DOWNLOAD)) { ByteArrayInputStream(json.toByteArray()) }

        val intent = view(DOWNLOAD, "application/octet-stream").setClass(app, MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitFor("Plan importieren?")
            assertEquals(1, runBlocking { programs.observePrograms(false).first() }.size, "vor der Bestätigung wird nichts gespeichert")
            rule.onNode(hasText("Importieren") and hasAnyAncestor(isDialog())).performClick()
            waitFor("Plan importiert")
            assertEquals(2, runBlocking { programs.observePrograms(false).first() }.size)
        }
    }

    private companion object {
        const val DOWNLOAD = "content://com.android.providers.downloads.documents/document/msf%3A1234"
    }
}
