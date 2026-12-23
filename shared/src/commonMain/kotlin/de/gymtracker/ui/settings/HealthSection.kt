package de.gymtracker.ui.settings

import de.gymtracker.ui.onboarding.HealthSetupResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import de.gymtracker.ui.common.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import de.gymtracker.ui.common.OutlinedButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.ui.common.appViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.time.LocalizedDate
import de.gymtracker.data.health.HcAvailability
import de.gymtracker.data.health.HealthSettings
import de.gymtracker.data.health.HealthSyncRepository
import de.gymtracker.data.health.HealthWorkoutExporter
import de.gymtracker.data.health.SyncResult
import de.gymtracker.data.health.WorkoutExportResult
import de.gymtracker.data.stats.ProfileStore
import de.gymtracker.LocalAppGraph
import de.gymtracker.ui.common.rememberOpenLink
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime

data class HealthUi(
    val availability: HcAvailability = HcAvailability.UNAVAILABLE,
    val permitted: Boolean = false,
    val historyMissing: Boolean = false,
    /** Schreibrecht für Trainings erteilt. */
    val writePermitted: Boolean = false,
    val message: String? = null,
)

class HealthViewModel(
    private val repo: HealthSyncRepository,
    private val settings: HealthSettings,
    private val profile: ProfileStore,
    private val exporter: HealthWorkoutExporter,
    /** Name des Gesundheitsdienstes. */
    private val service: String,
) : ViewModel() {
    private val _ui = MutableStateFlow(HealthUi())
    val ui: StateFlow<HealthUi> = _ui
    val syncing: StateFlow<Boolean> = repo.syncing
    val adoptWeight: StateFlow<Boolean> = settings.adoptWeight
    val lastSync: StateFlow<Long?> = settings.lastSyncMs
    val permissions: Set<String> get() = repo.requiredPermissions
    /** Lesen, Verlauf und Trainings schreiben. */
    val allPermissions: Set<String> get() = repo.allPermissions
    val writeWorkouts: StateFlow<Boolean> = settings.writeWorkouts

    fun isAvailable(): Boolean = repo.availability() == HcAvailability.AVAILABLE

    fun weightSourceText(): String? =
        if (profile.weightAtMs > 0L) {
            (if (profile.weightFromHealth) service else "manuell eingegeben") + ", " + format(profile.weightAtMs)
        } else null

    fun refresh() {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(
                availability = repo.availability(),
                permitted = repo.hasAnyPermission(),
                historyMissing = repo.historyMissing(),
                writePermitted = exporter.hasWritePermission(),
            )
        }
    }

    fun onPermissionsResult(granted: Set<String>) {
        refresh()
        if (granted.any { it in repo.requiredPermissions }) sync()
        else _ui.value = _ui.value.copy(message = "Keine Berechtigung erteilt. Du kannst sie später hier oder in $service freigeben.")
    }

    fun sync() {
        viewModelScope.launch {
            val msg = when (val r = repo.sync()) {
                is SyncResult.Success -> "${r.imported} Messungen gelesen" + if (r.adoptedWeight) ", Körpergewicht übernommen." else "."
                SyncResult.NoPermission -> "Keine Berechtigung. Bitte zuerst verbinden."
                is SyncResult.NotAvailable -> "$service ist nicht verfügbar."
                is SyncResult.Failed -> "Sync fehlgeschlagen: ${r.message}"
            }
            _ui.value = _ui.value.copy(message = msg, permitted = repo.hasAnyPermission())
        }
    }

    fun setAdopt(on: Boolean) = settings.setAdoptWeight(on)

    /** Schalter "Trainings schreiben". Einschalten ohne Berechtigung übernimmt die UI (Berechtigungsdialog). */
    fun setWriteWorkouts(on: Boolean) {
        settings.setWriteWorkouts(on)
        if (on) exportNow()
    }

    /** Antwort auf den Berechtigungsdialog nach Einschalten des Schreib-Schalters. */
    fun onWritePermissionResult(granted: Set<String>) {
        refresh()
        val write = repo.allPermissions - repo.requiredPermissions
        if (granted.any { it in write }) {
            setWriteWorkouts(true)
        } else {
            _ui.value = _ui.value.copy(message = "Ohne Schreibrecht können keine Trainings in $service eingetragen werden.")
        }
    }

    /**
     * Abschluss des Onboardings: Lesen erteilt → Sync starten, Schreiben erteilt → Schalter an und
     * Trainings übertragen. Ruft [onResult] mit dem Ergebnis auf.
     */
    fun completeSetup(granted: Set<String>, onResult: (HealthSetupResult) -> Unit) {
        val read = granted.any { it in repo.requiredPermissions }
        val write = granted.any { it in (repo.allPermissions - repo.requiredPermissions) }
        if (write) settings.setWriteWorkouts(true)
        viewModelScope.launch {
            if (read) repo.sync()
            if (write) exporter.exportPending()
            refresh()
            onResult(HealthSetupResult(available = true, readGranted = read, writeGranted = write))
        }
    }

    private fun exportNow() {
        viewModelScope.launch {
            when (val r = exporter.exportPending()) {
                is WorkoutExportResult.Written ->
                    if (r.count > 0) _ui.value = _ui.value.copy(message = "${r.count} Trainings nach $service geschrieben.")
                WorkoutExportResult.NoPermission -> _ui.value = _ui.value.copy(message = "Keine Schreibberechtigung für Trainings.")
                is WorkoutExportResult.Failed -> _ui.value = _ui.value.copy(message = "Schreiben fehlgeschlagen: ${r.message}")
                else -> Unit
            }
        }
    }

    fun clearImported() {
        viewModelScope.launch {
            repo.clearImported()
            _ui.value = _ui.value.copy(message = "Importierte Werte aus $service gelöscht.")
        }
    }

    fun dismissMessage() { _ui.value = _ui.value.copy(message = null) }

    fun format(ms: Long): String =
        Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).format(LocalizedDate.dateTime)
}

/**
 * Für das Onboarding: Gibt eine Funktion zurück, die alle Berechtigungen auf einmal anfragt
 * (Gewicht/Körperfett lesen, gesamter Verlauf, Trainings schreiben) und danach den Sync einrichtet:
 * Lesen erteilt → erster Sync, Schreiben erteilt → Schalter "Trainings schreiben" an.
 * Ist der Gesundheitsdienst nicht verfügbar, kommt sofort `HealthSetupResult(available = false, …)` zurück.
 *
 * Verwendung: `val setup = rememberHealthSetup { result -> … }` und `Button(onClick = setup)`.
 */
@Composable
fun rememberHealthSetup(
    vm: HealthViewModel = appViewModel(),
    onResult: (HealthSetupResult) -> Unit = {},
): () -> Unit {
    val callback by androidx.compose.runtime.rememberUpdatedState(onResult)
    val launcher = LocalAppGraph.current.platform.rememberHealthPermissions { granted ->
        vm.completeSetup(granted) { callback(it) }
    }
    return remember(vm, launcher) {
        {
            if (vm.isAvailable()) launcher(vm.allPermissions)
            else callback(HealthSetupResult(available = false, readGranted = false, writeGranted = false))
        }
    }
}

/** Abschnitt zum Gesundheitsdienst in den Einstellungen: Status, Verbinden, Sync, Gewicht übernehmen. */
@Composable
fun HealthSection(vm: HealthViewModel = appViewModel()) {
    val ui by vm.ui.collectAsState()
    val syncing by vm.syncing.collectAsState()
    val adopt by vm.adoptWeight.collectAsState()
    val lastSync by vm.lastSync.collectAsState()
    val platform = LocalAppGraph.current.platform
    val name = platform.healthService
    val openLink = rememberOpenLink()
    var showPrivacy by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val writeWorkouts by vm.writeWorkouts.collectAsState()
    val launcher = platform.rememberHealthPermissions { granted ->
        vm.onPermissionsResult(granted)
    }
    val writeLauncher = platform.rememberHealthPermissions { granted ->
        vm.onWritePermissionResult(granted)
    }
    LaunchedEffect(Unit) { vm.refresh() }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val status = when (ui.availability) {
            HcAvailability.UNAVAILABLE -> "$name ist auf diesem Gerät nicht verfügbar."
            HcAvailability.UPDATE_REQUIRED -> "$name muss aktualisiert oder installiert werden."
            HcAvailability.AVAILABLE -> if (ui.permitted) "Verbunden: Gewicht und Körperfett werden gelesen." else "Nicht verbunden."
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (ui.availability == HcAvailability.AVAILABLE && ui.permitted && ui.historyMissing) {
            Text(
                "Ohne Verlaufs-Freigabe gibt $name nur die letzten 30 Tage heraus. Mit \"Gesamten Verlauf freigeben\" werden alle älteren Messungen einmalig nachgeladen.",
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
                        OutlinedButton(onClick = { launcher(vm.permissions) }) { Text("Verbinden") }
                    } else {
                        OutlinedButton(enabled = !syncing, onClick = vm::sync) { Text("Jetzt synchronisieren") }
                        if (ui.historyMissing) {
                            OutlinedButton(onClick = { launcher(vm.permissions) }) { Text("Gesamten Verlauf freigeben") }
                        }
                    }
                }
                HcAvailability.UPDATE_REQUIRED -> OutlinedButton(onClick = { openLink(HEALTH_CONNECT_LINK) }) { Text("Im Play Store öffnen") }
                HcAvailability.UNAVAILABLE -> Unit
            }
            if (syncing) CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = "Läuft" })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Körpergewicht aus $name übernehmen", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Setzt das Gewicht für die Levels auf die neueste Messung. Eine neuere manuelle Eingabe wird nie überschrieben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            de.gymtracker.ui.common.StickSwitch(checked = adopt, onCheckedChange = vm::setAdopt)
        }
        if (ui.availability == HcAvailability.AVAILABLE) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Trainings nach $name schreiben", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Jedes beendete Training erscheint dort als Krafttraining mit Name, Start und Ende (ohne Sätze). " +
                            "Beim Einschalten werden die letzten ${HealthWorkoutExporter.BACKFILL_DAYS} Tage übertragen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                de.gymtracker.ui.common.StickSwitch(
                    checked = writeWorkouts && ui.writePermitted,
                    onCheckedChange = { on ->
                        if (on && !ui.writePermitted) writeLauncher(vm.allPermissions) else vm.setWriteWorkouts(on)
                    },
                )
            }
        }
        Text(
            "Gelesene Daten bleiben auf dem Gerät. Zum Trennen: ${platform.healthRevokePath} (Zugriff entziehen).",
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
            title = { Text(name) },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } },
        )
    }
    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Datenschutz: $name") },
            text = { Text(healthPrivacyText(name, platform.healthRevokePath)) },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("OK") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Importierte Werte löschen?") },
            text = { Text("Alle aus $name importierten Gewichts- und Körperfettwerte werden lokal gelöscht. Der nächste Sync lädt sie neu.") },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearImported() }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

/** Nur Android meldet [HcAvailability.UPDATE_REQUIRED]. */
private const val HEALTH_CONNECT_LINK = "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"

/** Datenschutztext, auch für die Nachfrage von $service selbst. */
fun healthPrivacyText(service: String, revokePath: String): String =
    "Stickpump liest aus $service dein Körpergewicht und deinen Körperfettanteil. " +
        "Die Werte erscheinen im Dashboard (Gewichtstrend), im Bereich Levels (Körpergewicht für die Stärke-Level) " +
        "und im Fortschritt.\n\n" +
        "Auf Android liest Stickpump außerdem deine Schritte der letzten 7 Tage und zeigt sie im Dashboard. " +
        "Sie werden nur angezeigt und nicht gespeichert.\n\n" +
        "Nur wenn du \"Trainings nach $service schreiben\" einschaltest, legt Stickpump für jedes beendete Training " +
        "eine Krafttraining-Einheit an (Name, Start und Ende, keine Sätze oder Gewichte). Andere Apps mit Zugriff darauf " +
        "können diese Einheiten sehen.\n\n" +
        "Die gelesenen Werte bleiben auf diesem Gerät in der App-Datenbank. " +
        "Es gibt keinen Server und kein Konto; die Daten werden nicht an Dritte weitergegeben.\n\n" +
        "Du kannst den Zugriff jederzeit entziehen: $revokePath. " +
        "Bereits importierte Werte lassen sich in den Stickpump-Einstellungen unter $service löschen."
