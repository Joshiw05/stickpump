package de.gymtracker.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.gymtracker.data.health.HcAvailability
import de.gymtracker.data.health.HealthSettings
import de.gymtracker.data.health.HealthSyncRepository
import de.gymtracker.data.health.SyncResult
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.ui.health.HEALTH_PRIVACY_TEXT
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class HealthUi(
    val availability: HcAvailability = HcAvailability.UNAVAILABLE,
    val permitted: Boolean = false,
    val historyMissing: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class HealthConnectViewModel @Inject constructor(
    private val repo: HealthSyncRepository,
    private val settings: HealthSettings,
    private val profile: ProfileStore,
) : ViewModel() {
    private val _ui = MutableStateFlow(HealthUi())
    val ui: StateFlow<HealthUi> = _ui
    val syncing: StateFlow<Boolean> = repo.syncing
    val adoptWeight: StateFlow<Boolean> = settings.adoptWeight
    val lastSync: StateFlow<Long?> = settings.lastSyncMs
    val permissions: Set<String> get() = repo.requiredPermissions

    fun weightSourceText(): String? =
        if (profile.weightAtMs > 0L) {
            (if (profile.weightFromHealth) "Health Connect" else "manuell eingegeben") + ", " + format(profile.weightAtMs)
        } else null

    fun refresh() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(availability = repo.availability(), permitted = repo.hasAnyPermission(), historyMissing = repo.historyMissing())
        }
    }

    fun onPermissionsResult(granted: Set<String>) {
        refresh()
        if (granted.any { it in repo.requiredPermissions }) sync()
        else _ui.value = _ui.value.copy(message = "Keine Berechtigung erteilt. Du kannst sie später hier oder in Health Connect freigeben.")
    }

    fun sync() {
        viewModelScope.launch {
            val msg = when (val r = repo.sync()) {
                is SyncResult.Success -> "${r.imported} Messungen gelesen" + if (r.adoptedWeight) ", Körpergewicht übernommen." else "."
                SyncResult.NoPermission -> "Keine Berechtigung. Bitte zuerst verbinden."
                is SyncResult.NotAvailable -> "Health Connect ist nicht verfügbar."
                is SyncResult.Failed -> "Sync fehlgeschlagen: ${r.message}"
            }
            _ui.value = _ui.value.copy(message = msg, permitted = repo.hasAnyPermission())
        }
    }

    fun setAdopt(on: Boolean) = settings.setAdoptWeight(on)

    fun clearImported() {
        viewModelScope.launch {
            repo.clearImported()
            _ui.value = _ui.value.copy(message = "Importierte Health-Connect-Werte gelöscht.")
        }
    }

    fun dismissMessage() { _ui.value = _ui.value.copy(message = null) }

    fun format(ms: Long): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))
}

/** Abschnitt "Health Connect" in den Einstellungen: Status, Verbinden, Sync, Gewicht übernehmen. */
@Composable
fun HealthConnectSection(vm: HealthConnectViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val adopt by vm.adoptWeight.collectAsState()
    val lastSync by vm.lastSync.collectAsState()
    val context = LocalContext.current
    var showPrivacy by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        vm.onPermissionsResult(granted)
    }
    LaunchedEffect(Unit) { vm.refresh() }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val status = when (ui.availability) {
            HcAvailability.UNAVAILABLE -> "Health Connect ist auf diesem Gerät nicht verfügbar."
            HcAvailability.UPDATE_REQUIRED -> "Health Connect muss aktualisiert oder installiert werden."
            HcAvailability.AVAILABLE -> if (ui.permitted) "Verbunden: Gewicht und Körperfett werden gelesen." else "Nicht verbunden."
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (ui.availability == HcAvailability.AVAILABLE && ui.permitted && ui.historyMissing) {
            Text(
                "Ohne Verlaufs-Freigabe gibt Health Connect nur die letzten 30 Tage heraus. Mit \"Gesamten Verlauf freigeben\" werden alle älteren Messungen einmalig nachgeladen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "Letzter Sync: " + (lastSync?.let(vm::format) ?: "noch nie"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        vm.weightSourceText()?.let {
            Text("Gespeichertes Körpergewicht: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when (ui.availability) {
                HcAvailability.AVAILABLE -> {
                    if (!ui.permitted) {
                        OutlinedButton(onClick = { launcher.launch(vm.permissions) }) { Text("Verbinden") }
                    } else {
                        OutlinedButton(enabled = !syncing, onClick = vm::sync) { Text("Jetzt synchronisieren") }
                        if (ui.historyMissing) {
                            OutlinedButton(onClick = { launcher.launch(vm.permissions) }) { Text("Gesamten Verlauf freigeben") }
                        }
                    }
                }
                HcAvailability.UPDATE_REQUIRED -> OutlinedButton(onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE&url=healthconnect%3A%2F%2Fonboarding"))
                            .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Im Play Store öffnen") }
                HcAvailability.UNAVAILABLE -> Unit
            }
            if (syncing) CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = "Läuft" })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Körpergewicht aus Health Connect übernehmen", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Setzt das Gewicht für die Levels auf die neueste Messung. Eine neuere manuelle Eingabe wird nie überschrieben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = adopt, onCheckedChange = vm::setAdopt)
        }
        Text(
            "Nur Lesen, die Daten bleiben auf dem Gerät. Zum Trennen: Health Connect > App-Berechtigungen > GymTracker " +
                "(Zugriff entziehen).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showPrivacy = true }) { Text("Datenschutz") }
            TextButton(onClick = { confirmClear = true }) { Text("Importierte Werte löschen") }
        }
    }

    ui.message?.let { msg ->
        AlertDialog(
            onDismissRequest = vm::dismissMessage,
            title = { Text("Health Connect") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } },
        )
    }
    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Datenschutz: Health Connect") },
            text = { Text(HEALTH_PRIVACY_TEXT) },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("OK") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Importierte Werte löschen?") },
            text = { Text("Alle aus Health Connect importierten Gewichts- und Körperfettwerte werden lokal gelöscht. Der nächste Sync lädt sie neu.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearImported() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
