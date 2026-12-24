package de.gymtracker

import androidx.compose.runtime.CompositionLocalProvider
import platform.Foundation.NSLocale
import platform.Foundation.preferredLanguages
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.common.Videos
import de.gymtracker.ui.onboarding.AppContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private var scope = newScope()

private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Sprache für diesen Start: die gewählte, sonst die des Geräts. Gibt sie auch an iOS weiter, damit Ressourcen sie nutzen. */
private fun applyLanguage() {
    val prefs = de.gymtracker.data.keyValueStore(de.gymtracker.data.settings.SettingsStore.PREFS)
    val defaults = platform.Foundation.NSUserDefaults.standardUserDefaults
    // Ohne eigene Wahl folgt die App dem Gerät: den Eintrag entfernen, damit die Gerätesprache wieder gilt.
    defaults.removeObjectForKey("AppleLanguages")
    val device = NSLocale.preferredLanguages.firstOrNull() as? String
    val chosen = de.gymtracker.data.settings.SettingsStore.storedLanguage(prefs)
    val language = de.gymtracker.data.settings.SettingsStore.applyStartupLanguage(prefs, device)
    if (chosen != null) defaults.setObject(listOf(language.tag), "AppleLanguages")
}

private fun newGraph(): IosGraph = IosGraph(scope, onRestart = {
    // Der alte Graph hat keine Datenbank mehr, seine Arbeit endet hier.
    scope.cancel()
    scope = newScope()
    // Die Sprache bleibt bis zum nächsten echten Start gleich: Texte, die einmal pro Prozess entstehen, ließen sich nicht umstellen.
    graph = newGraph()
}).also { g ->
    g.start(scope)
    scope.launch { Videos.deleteUnused(g.db.exerciseDao().videoUris()) }
}

/** Nach einer Wiederherstellung ersetzt ein neuer Graph den alten, weil iOS keinen Neustart der App erlaubt. */
private var graph by mutableStateOf(run { applyLanguage(); newGraph() })

/** Aufgerufen aus Swift, wenn iOS eine .stickpump-Datei an Stickpump übergibt ("Öffnen mit", Teilen-Blatt, Dateien). */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Suppress("unused")
fun handleOpenedFile(url: platform.Foundation.NSURL) {
    // Die Datei gehört dem Absender; Zugriff nur solange wir ihn anfordern und sofort in den eigenen Speicher kopieren.
    val scoped = url.startAccessingSecurityScopedResource()
    try {
        val copy = platform.Foundation.NSURL.fileURLWithPath(
            platform.Foundation.NSTemporaryDirectory() + "incoming-" + (url.lastPathComponent ?: "plan.stickpump"),
        )
        platform.Foundation.NSFileManager.defaultManager.removeItemAtURL(copy, null)
        platform.Foundation.NSFileManager.defaultManager.copyItemAtURL(url, copy, null)
        AppState.incomingPlan.value = de.gymtracker.ui.common.ImportFile(copy)
    } finally {
        if (scoped) url.stopAccessingSecurityScopedResource()
    }
}

/** Einstieg der iOS-App, aufgerufen aus `iosApp/Sources/StickpumpApp.swift`. */
@Suppress("unused", "FunctionName")
fun MainViewController() = ComposeUIViewController {
    val current = graph
    LifecycleStartEffect(current) {
        AppState.inForeground = true
        current.refresh(scope)
        onStopOrDispose { AppState.inForeground = false }
    }
    key(current) {
        // Eigene ViewModels je Graph, sonst hielten sie nach einer Wiederherstellung die geschlossene Datenbank.
        val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
            AppRoot(current) { AppContent() }
        }
    }
}
