package de.gymtracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import de.gymtracker.core.machines.MotionLibrary
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.openGymDatabase
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.common.ExerciseDemo
import de.gymtracker.ui.theme.GymTrackerTheme
import kotlinx.coroutines.flow.first

/** Einstieg der iOS-App, aufgerufen aus `iosApp/Sources/StickpumpApp.swift`. */
@Suppress("unused", "FunctionName")
fun MainViewController() = ComposeUIViewController {
    GymTrackerTheme {
        val db = remember { openGymDatabase() }
        IosPreviewScreen(db)
    }
}

private val DEMOS = listOf("Kabelrudern" to "cable_row", "Beinpresse" to "leg_press", "Seitheben" to "lateral_raise", "Butterfly" to "fly")

/** Vorläufiger Startbildschirm: zeigt, dass Theme, Animationen und Datenbank auf iOS laufen. Wird mit Phase I3 durch die echte Navigation ersetzt. */
@Composable
private fun IosPreviewScreen(db: GymDatabase) {
    var plans by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(db) { plans = db.programDao().observeActive().first().let { if (it == null) 0 else 1 } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        LazyColumn(
            contentPadding = PaddingValues(16.dp, insets.calculateTopPadding() + 16.dp, 16.dp, insets.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Stickpump", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (plans == null) "Datenbank wird geöffnet …" else "Technische Vorschau für iOS. Datenbank bereit.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(DEMOS) { (label, id) ->
                AppCard {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    ExerciseDemo(MotionLibrary.all.getValue(id), Modifier.fillMaxWidth().aspectRatio(1.6f), contentDescription = label)
                }
            }
        }
    }
}
