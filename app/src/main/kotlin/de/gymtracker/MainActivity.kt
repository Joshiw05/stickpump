package de.gymtracker

import android.content.Intent
import android.os.Bundle
import de.gymtracker.service.RestTimerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.onboarding.AppContent

class MainActivity : ComponentActivity() {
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
            AppRoot((application as GymTrackerApp).graph) { AppContent() }
        }
    }
}
