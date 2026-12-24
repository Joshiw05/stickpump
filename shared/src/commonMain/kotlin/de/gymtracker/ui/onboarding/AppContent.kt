package de.gymtracker.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.appViewModel
import de.gymtracker.ui.nutrition.AppParts

/** Alles, was die App zeigt: beim ersten Start die Einrichtung, sonst Workout und Ernährung. */
@Composable
fun AppContent() {
    val gate: OnboardingGateViewModel = appViewModel()
    val backup = LocalAppGraph.current.backup
    val platform = LocalAppGraph.current.platform
    val needed by gate.needed.collectAsState()
    val restored by gate.restored.collectAsState()
    val healthNeeded by gate.healthNeeded.collectAsState()
    restored?.let { r ->
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        RestoreDialog(r, onKeep = gate::keepRestored, onFresh = { gate.startFresh(backup::restartApp) })
    }
    if (restored == null) when (needed) {
        null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        true -> OnboardingScreen(onFinished = gate::finished)
        false -> if (healthNeeded && platform.hasHealth) HealthConsentScreen(onDone = gate::healthDone) else AppParts()
    }
}
