@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalComposeUiApi::class, DelicateCoroutinesApi::class)

package de.gymtracker

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import androidx.lifecycle.compose.LifecycleStartEffect
import de.gymtracker.data.LocalStorageStore
import de.gymtracker.data.WEB_ASSETS
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.onboarding.AppContent
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch
import org.w3c.dom.events.Event

/** Einstieg der Web-App, geladen von `resources/boot.js`. */
fun main() {
    val language = SettingsStore.applyStartupLanguage(LocalStorageStore(SettingsStore.PREFS), stickpump.language())
    stickpump.setLanguage(language.tag)
    GlobalScope.launch {
        stickpump.loadAssets(WEB_ASSETS.joinToString("\n")).await<JsAny?>()
        val graph = WebGraph()
        // Erst öffnen, dann zeigen: Scheitert der Speicher, erklärt boot.js den Grund, statt einer leeren Oberfläche.
        graph.db.programDao().programCount()
        graph.start(this)
        launch { stickpump.deleteUnusedVideos(graph.db.exerciseDao().videoUris().joinToString("\n")).await<JsAny?>() }
        ComposeViewport(document.getElementById("app")!!) {
            LifecycleStartEffect(graph) {
                AppState.inForeground = true
                graph.refresh(this@launch)
                onStopOrDispose { AppState.inForeground = false }
            }
            AppRoot(graph) { AppContent() }
        }
        window.dispatchEvent(Event("stickpump-ready"))
    }
}
