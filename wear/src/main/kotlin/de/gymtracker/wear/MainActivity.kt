package de.gymtracker.wear

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.Manifest.permission.BODY_SENSORS
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private val app get() = application as WearApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val client by app.store.client.collectAsState()
            val bpm by app.store.bpm.collectAsState()
            val workout = client.view()?.workout?.startedAtMs
            val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { WorkoutService.start(this) }
            LaunchedEffect(workout) {
                if (workout == null) return@LaunchedEffect
                // Android zeigt den Dialog höchstens zweimal, danach kommt die Antwort sofort. Ohne Erlaubnis fehlt nur der Puls.
                val missing = missingPermissions()
                if (missing.isEmpty()) WorkoutService.start(this@MainActivity) else ask.launch(missing)
            }
            WatchTheme { WatchUi(client, bpm, app.store::update) }
        }
    }

    override fun onStart() {
        super.onStart()
        app.store.opened(System.currentTimeMillis())
        app.phone.fetch(app.store::received)
    }

    private fun missingPermissions(): Array<String> =
        listOfNotNull(BODY_SENSORS, ACTIVITY_RECOGNITION, POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 })
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()
}
