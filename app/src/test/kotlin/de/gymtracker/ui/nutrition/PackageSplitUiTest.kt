package de.gymtracker.ui.nutrition

import org.robolectric.Shadows.shadowOf
import org.junit.rules.ExternalResource
import androidx.test.core.app.ApplicationProvider
import androidx.activity.ComponentActivity
import android.content.Context
import android.content.ComponentName
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.nutrition.SavedSplit
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Portionsrechner nach dem Scan: 200 g in 4 Teilen, gegessen wird zunächst ein Stück. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de-w390dp-h844dp")
class PackageSplitUiTest {
    // Die leere Test-Activity steht nicht im Manifest und wird hier angemeldet, bevor die Compose-Regel sie startet.
    @get:Rule(order = 0) val activity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Context>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1) val rule = createComposeRule()

    @Test
    fun splitsPackageIntoPieces() {
        var logged = 0.0
        var saved: SavedSplit? = null
        rule.setContent { AmountContent("Riegel", "", Nutrients(400.0, 20.0, 40.0, 15.0), 100.0, emptyList(), "Eintragen", { logged = it }, onSplit = { saved = it }) }
        rule.onNodeWithText("Packung aufteilen").performScrollTo().performClick()
        rule.onNodeWithText("Ganze Packung").performScrollTo().performTextInput("200")
        rule.onNodeWithText("Anzahl Teile").performScrollTo().performTextInput("4")
        rule.onNodeWithText("Stück (je 50 g)").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Eintragen").performScrollTo().performClick()
        rule.runOnIdle { assert(logged == 50.0) { "eingetragen: $logged" } }
        rule.runOnIdle { assert(saved == SavedSplit(200.0, 4)) { "gemerkt: $saved" } }
    }

    @Test
    fun savedSplitStartsInPieces() {
        var logged = 0.0
        rule.setContent { AmountContent("Käse", "", Nutrients(400.0, 20.0, 0.0, 30.0), 75.0, emptyList(), "Eintragen", { logged = it }, split = SavedSplit(750.0, 20), onSplit = {}) }
        rule.onNodeWithText("Stück (je 37,5 g)").assertIsDisplayed()
        rule.onNodeWithText("Eintragen").performScrollTo().performClick()
        rule.runOnIdle { assert(logged == 75.0) { "eingetragen: $logged" } }
    }
}
