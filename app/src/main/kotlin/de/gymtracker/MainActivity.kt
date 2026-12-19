package de.gymtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dagger.hilt.android.AndroidEntryPoint
import de.gymtracker.data.settings.SettingsStore
import de.gymtracker.ui.common.LocalAppSettings
import de.gymtracker.ui.common.LocalWeightUnit
import javax.inject.Inject
import de.gymtracker.ui.nav.AppNav
import de.gymtracker.ui.theme.GymTrackerTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsStore: SettingsStore

    override fun onStart() {
        super.onStart()
        AppState.inForeground = true
    }

    override fun onStop() {
        AppState.inForeground = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsStore.settings.collectAsState()
            CompositionLocalProvider(LocalAppSettings provides settings, LocalWeightUnit provides settings.unit) {
                GymTrackerTheme {
                    AppNav()
                }
            }
        }
    }
}
