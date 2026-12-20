package de.gymtracker

import android.content.Intent
import android.os.Bundle
import de.gymtracker.service.RestTimerService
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
import de.gymtracker.ui.onboarding.OnboardingGateViewModel
import de.gymtracker.ui.onboarding.OnboardingScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenWorkout(intent)
    }

    private fun handleOpenWorkout(intent: Intent?) {
        if (intent?.getBooleanExtra(RestTimerService.EXTRA_OPEN_WORKOUT, false) == true) {
            AppState.openWorkoutRequest.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleOpenWorkout(intent)
        enableEdgeToEdge()
        setContent {
            val settings by settingsStore.settings.collectAsState()
            CompositionLocalProvider(LocalAppSettings provides settings, LocalWeightUnit provides settings.unit) {
                GymTrackerTheme {
                    val gate: OnboardingGateViewModel = hiltViewModel()
                    val needed by gate.needed.collectAsState()
                    when (needed) {
                        null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                        true -> OnboardingScreen(onFinished = gate::finished)
                        false -> AppNav()
                    }
                }
            }
        }
    }
}
