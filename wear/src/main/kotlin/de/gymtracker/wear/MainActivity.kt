package de.gymtracker.wear

import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.Manifest.permission.BODY_SENSORS
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.BroadcastReceiver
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var updateResult: BroadcastReceiver
    private val app get() = application as WearApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateResult = app.updater.register(this)
        setContent {
            val client by app.store.client.collectAsState()
            val bpm by app.store.bpm.collectAsState()
            val vitals by app.store.vitals.collectAsState()
            val cardio by app.store.cardio.collectAsState()
            val reps by app.store.reps.collectAsState()
            val countReps by app.store.countReps.collectAsState()
            val counting = if (RepSensor.available(this)) RepCounting(countReps, reps, app.store::setCountReps) else null
            val workout = client.view()?.workout?.startedAtMs
            val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { WorkoutService.start(this) }
            LaunchedEffect(workout) {
                if (workout == null) return@LaunchedEffect
                // Android zeigt den Dialog höchstens zweimal, danach kommt die Antwort sofort. Ohne Erlaubnis fehlt nur der Puls.
                val missing = missingPermissions()
                if (missing.isEmpty()) WorkoutService.start(this@MainActivity) else ask.launch(missing)
            }
            val update by app.updater.status.collectAsState()
            val scope = rememberCoroutineScope()
            val offer = client.snapshot?.appVersion?.let { WatchUpdater.offer(it, app.updater.installed) }?.let { version ->
                UpdateOffer(version, update) { scope.launch { app.updater.install(this@MainActivity, version) } }
            }
            WatchTheme { WatchUi(client, bpm, vitals, cardio, offer, app.store::update, counting) }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(updateResult)
        super.onDestroy()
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
