package de.gymtracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import de.gymtracker.AppGraph
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.LocalAppSettings
import de.gymtracker.ui.common.LocalWeightUnit
import de.gymtracker.ui.theme.GymTrackerTheme

/** Hülle um die ganze App: Klassen, Einstellungen und Aussehen. */
@Composable
fun AppRoot(graph: AppGraph, content: @Composable () -> Unit) {
    val settings by graph.settings.settings.collectAsState()
    CompositionLocalProvider(LocalAppGraph provides graph, LocalAppSettings provides settings, LocalWeightUnit provides settings.unit) {
        GymTrackerTheme(content = content)
    }
}
