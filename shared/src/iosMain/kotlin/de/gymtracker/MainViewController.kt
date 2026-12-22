package de.gymtracker

import androidx.compose.runtime.CompositionLocalProvider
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
import de.gymtracker.ui.nutrition.AppParts
import de.gymtracker.ui.onboarding.OnboardingScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun newGraph(): IosGraph = IosGraph(onRestart = { graph = newGraph() }).also { g ->
    // Erster Start: Übungen importieren, die Oberfläche beobachtet die Datenbank.
    scope.launch { g.seeder.seedIfNeeded() }
    scope.launch { g.gyms.ensureDefault() }
}

/** Nach einer Wiederherstellung ersetzt ein neuer Graph den alten, weil iOS keinen Neustart der App erlaubt. */
private var graph by mutableStateOf(newGraph())

/** Einstieg der iOS-App, aufgerufen aus `iosApp/Sources/StickpumpApp.swift`. */
@Suppress("unused", "FunctionName")
fun MainViewController() = ComposeUIViewController {
    LifecycleStartEffect(Unit) {
        AppState.inForeground = true
        onStopOrDispose { AppState.inForeground = false }
    }
    val current = graph
    key(current) {
        // Eigene ViewModels je Graph, sonst hielten sie nach einer Wiederherstellung die geschlossene Datenbank.
        val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
            AppRoot(current) {
                var ready by remember { mutableStateOf(current.onboarding.done) }
                if (ready) AppParts() else OnboardingScreen(onFinished = { ready = true })
            }
        }
    }
}
