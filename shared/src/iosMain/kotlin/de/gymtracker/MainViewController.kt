package de.gymtracker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleStartEffect
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.nutrition.AppParts
import de.gymtracker.ui.onboarding.OnboardingScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val graph by lazy {
    IosGraph().also { g ->
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Erster Start: Übungen importieren, die Oberfläche beobachtet die Datenbank.
        scope.launch { g.seeder.seedIfNeeded() }
        scope.launch { g.gyms.ensureDefault() }
    }
}

/** Einstieg der iOS-App, aufgerufen aus `iosApp/Sources/StickpumpApp.swift`. */
@Suppress("unused", "FunctionName")
fun MainViewController() = ComposeUIViewController {
    AppRoot(graph) {
        LifecycleStartEffect(Unit) {
            AppState.inForeground = true
            onStopOrDispose { AppState.inForeground = false }
        }
        var ready by remember { mutableStateOf(graph.onboarding.done) }
        if (ready) AppParts() else OnboardingScreen(onFinished = { ready = true })
    }
}
