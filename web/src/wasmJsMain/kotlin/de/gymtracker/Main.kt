@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalComposeUiApi::class, DelicateCoroutinesApi::class)

package de.gymtracker

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.isDialogAnimationEnabled
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.compose.LifecycleStartEffect
import de.gymtracker.data.LocalStorageStore
import de.gymtracker.data.WEB_ASSETS
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.common.StickMotion
import de.gymtracker.ui.onboarding.AppContent
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.jetbrains.skiko.loadBytesFromPath
import org.w3c.dom.events.Event

/** Liest und löscht den Merker, den `boot.js` vor dem Neuladen setzt. */
private fun takeResumeFlag(): Boolean = js("(() => { const v = sessionStorage.getItem('stickpump-resume') === '1'; sessionStorage.removeItem('stickpump-resume'); return v; })()")

private fun watchReducedMotion(onChange: (Boolean) -> Unit): Unit =
    js("{ const q = matchMedia('(prefers-reduced-motion: reduce)'); onChange(q.matches); q.addEventListener('change', () => onChange(q.matches)); }")

/** Einstieg der Web-App, geladen von `resources/boot.js`. */
fun main() {
    val language = SettingsStore.applyStartupLanguage(LocalStorageStore(SettingsStore.PREFS), stickpump.language())
    stickpump.setLanguage(language.tag)
    watchReducedMotion {
        StickMotion.reduced = it
        ComposeUiFlags.isDialogAnimationEnabled = !it
    }
    GlobalScope.launch {
        stickpump.loadAssets(WEB_ASSETS.joinToString("\n")).await<JsAny?>()
        val graph = WebGraph()
        // Erst öffnen, dann zeigen: Scheitert der Speicher, erklärt boot.js den Grund, statt einer leeren Oberfläche.
        graph.db.programDao().programCount()
        if (stickpump.demo) graph.fillDemo()
        graph.start(this)
        // Nach dem automatischen Neuladen (boot.js) zurück ins laufende Training statt aufs Dashboard.
        if (takeResumeFlag()) AppState.openWorkoutRequest.value = true
        launch { stickpump.deleteUnusedVideos(graph.db.exerciseDao().videoUris().joinToString("\n")).await<JsAny?>() }
        val fallbackFonts = listOf("symbols", "circled", "emoji").map { FontFamily(Font(it, loadBytesFromPath("fonts/$it.ttf"))) }
        // Compose lädt Schriften für unbekannte Zeichen sonst von Google. Die App bringt ihre eigenen mit.
        ComposeViewport(document.getElementById("app")!!, configure = { fontFallbackUrl = null }) {
            val fonts = LocalFontFamilyResolver.current
            var fontsReady by remember { mutableStateOf(false) }
            LaunchedEffect(fonts) { fallbackFonts.forEach { fonts.preload(it) }; fontsReady = true }
            if (!fontsReady) return@ComposeViewport
            LifecycleStartEffect(graph) {
                AppState.inForeground = true
                graph.refresh(this@launch)
                onStopOrDispose { AppState.inForeground = false }
            }
            AppRoot(graph) { AppContent() }
            // Der Ladebildschirm geht erst weg, wenn die App wirklich gezeichnet hat.
            LaunchedEffect(Unit) {
                repeat(2) { withFrameNanos { } }
                window.dispatchEvent(Event("stickpump-ready"))
            }
        }
    }
}
