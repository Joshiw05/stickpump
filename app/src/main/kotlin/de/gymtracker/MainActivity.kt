package de.gymtracker

import android.content.Intent
import android.os.Bundle
import de.gymtracker.service.RestTimerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.gymtracker.data.settings.withAppLanguage
import de.gymtracker.ui.AppRoot
import de.gymtracker.ui.common.pickedFileOf
import de.gymtracker.ui.onboarding.AppContent

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(newBase.withAppLanguage())
    }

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
        handleOpenPlan(intent)
    }

    /** "Öffnen mit Stickpump" auf einer .stickpump-Datei: die Oberfläche zeigt die Import-Vorschau. */
    private fun handleOpenPlan(intent: Intent?) {
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        AppState.incomingPlan.value = pickedFileOf(uri, contentResolver)
    }

    private fun handleOpenWorkout(intent: Intent?) {
        if (intent?.getBooleanExtra(RestTimerService.EXTRA_OPEN_WORKOUT, false) == true) {
            AppState.openWorkoutRequest.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == Intent.ACTION_VIEW && !isTaskRoot) {
            // Die Dateien-App startet uns in ihrem eigenen Fenster. Die Datei an das eigentliche Stickpump weitergeben,
            // sonst liefe die App doppelt.
            startActivity(
                Intent(intent).setClass(this, MainActivity::class.java).setFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                ),
            )
            finish()
            return
        }
        if (savedInstanceState == null) {
            handleOpenWorkout(intent)
            handleOpenPlan(intent)
        }
        enableEdgeToEdge()
        setContent {
            AppRoot((application as GymTrackerApp).graph) { AppContent() }
        }
    }
}
