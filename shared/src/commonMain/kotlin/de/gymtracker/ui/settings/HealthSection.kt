package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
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
            (if (profile.weightFromHealth) service else tr("manuell eingegeben", "entered manually")) + ", " + format(profile.weightAtMs)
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
        else _ui.value = _ui.value.copy(message = tr("Keine Berechtigung erteilt. Du kannst sie später hier oder in $service freigeben.", "No permission granted. You can allow it later here or in $service."))
    }

    fun sync() {
        viewModelScope.launch {
            val msg = when (val r = repo.sync()) {
                is SyncResult.Success -> tr("${r.imported} Messungen gelesen", "${r.imported} measurements read") + if (r.adoptedWeight) tr(", Körpergewicht übernommen.", ", body weight imported.") else "."
                SyncResult.NoPermission -> tr("Keine Berechtigung. Bitte zuerst verbinden.", "No permission. Please connect first.")
                is SyncResult.NotAvailable -> tr("$service ist nicht verfügbar.", "$service is not available.")
                is SyncResult.Failed -> tr("Sync fehlgeschlagen: ${r.message}", "Sync failed: ${r.message}")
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
            _ui.value = _ui.value.copy(message = tr("Ohne Schreibrecht können keine Trainings in $service eingetragen werden.", "Without write permission no workouts can be recorded in $service."))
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
                    if (r.count > 0) _ui.value = _ui.value.copy(message = tr("${r.count} Trainings nach $service geschrieben.", "${r.count} workouts written to $service."))
                WorkoutExportResult.NoPermission -> _ui.value = _ui.value.copy(message = tr("Keine Schreibberechtigung für Trainings.", "No write permission for workouts."))
                is WorkoutExportResult.Failed -> _ui.value = _ui.value.copy(message = tr("Schreiben fehlgeschlagen: ${r.message}", "Writing failed: ${r.message}"))
                else -> Unit
            }
        }
    }

    fun clearImported() {
        viewModelScope.launch {
            repo.clearImported()
            _ui.value = _ui.value.copy(message = tr("Importierte Werte aus $service gelöscht.", "Imported values from $service deleted."))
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
            HcAvailability.UNAVAILABLE -> tr("$name ist auf diesem Gerät nicht verfügbar.", "$name is not available on this device.")
            HcAvailability.UPDATE_REQUIRED -> tr("$name muss aktualisiert oder installiert werden.", "$name needs to be updated or installed.")
            HcAvailability.AVAILABLE -> if (ui.permitted) tr("Verbunden: Gewicht und Körperfett werden gelesen.", "Connected: weight and body fat are read.") else tr("Nicht verbunden.", "Not connected.")
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (ui.availability == HcAvailability.AVAILABLE && ui.permitted && ui.historyMissing) {
            Text(
                tr("Ohne Verlaufs-Freigabe gibt $name nur die letzten 30 Tage heraus. Mit \"Gesamten Verlauf freigeben\" werden alle älteren Messungen einmalig nachgeladen.", "Without history permission $name only provides the last 30 days. With \"Allow full history\" all older measurements are loaded once."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            tr("Letzter Sync: ", "Last sync: ") + (lastSync?.let(vm::format) ?: tr("noch nie", "never")),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        vm.weightSourceText()?.let {
            Text(tr("Gespeichertes Körpergewicht: $it", "Saved body weight: $it"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when (ui.availability) {
                HcAvailability.AVAILABLE -> {
                    if (!ui.permitted) {
                        OutlinedButton(onClick = { launcher(vm.permissions) }) { Text(tr("Verbinden", "Connect")) }
                    } else {
                        OutlinedButton(enabled = !syncing, onClick = vm::sync) { Text(tr("Jetzt synchronisieren", "Sync now")) }
                        if (ui.historyMissing) {
                            OutlinedButton(onClick = { launcher(vm.permissions) }) { Text(tr("Gesamten Verlauf freigeben", "Allow full history")) }
                        }
                    }
                }
                HcAvailability.UPDATE_REQUIRED -> OutlinedButton(onClick = { openLink(HEALTH_CONNECT_LINK) }) { Text(tr("Im Play Store öffnen", "Open in Play Store")) }
                HcAvailability.UNAVAILABLE -> Unit
            }
            if (syncing) CircularProgressIndicator(Modifier.padding(start = 4.dp).semantics { contentDescription = tr("Läuft", "Running") })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(tr("Körpergewicht aus $name übernehmen", "Import body weight from $name"), style = MaterialTheme.typography.bodyMedium)
                Text(
                    tr("Setzt das Gewicht für die Levels auf die neueste Messung. Eine neuere manuelle Eingabe wird nie überschrieben.", "Sets the weight for levels to the latest measurement. A newer manual entry is never overwritten."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            de.gymtracker.ui.common.StickSwitch(checked = adopt, onCheckedChange = vm::setAdopt)
        }
        if (ui.availability == HcAvailability.AVAILABLE) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Trainings nach $name schreiben", "Write workouts to $name"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr("Jedes beendete Training erscheint dort als Krafttraining mit Name, Start und Ende (ohne Sätze). ", "Every finished workout appears there as strength training with name, start and end (without sets). ") +
                            tr("Beim Einschalten werden die letzten ${HealthWorkoutExporter.BACKFILL_DAYS} Tage übertragen.", "When you switch it on, the last ${HealthWorkoutExporter.BACKFILL_DAYS} days are transferred."),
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
        de.gymtracker.ui.training.StepsGoalCard(name)
        Text(
            tr("Gelesene Daten bleiben auf dem Gerät. Zum Trennen: ${platform.healthRevokePath} (Zugriff entziehen).", "Data that is read stays on the device. To disconnect: ${platform.healthRevokePath} (revoke access)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showPrivacy = true }) { Text(tr("Datenschutz", "Privacy")) }
            TextButton(onClick = { confirmClear = true }) { Text(tr("Importierte Werte löschen", "Delete imported values")) }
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
            title = { Text(tr("Datenschutz: $name", "Privacy: $name")) },
            text = { Text(healthPrivacyText(name, platform.healthRevokePath)) },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("OK") } },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(tr("Importierte Werte löschen?", "Delete imported values?")) },
            text = { Text(tr("Alle aus $name importierten Gewichts- und Körperfettwerte werden lokal gelöscht. Der nächste Sync lädt sie neu.", "All weight and body fat values imported from $name are deleted locally. The next sync loads them again.")) },
            confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearImported() }) { Text(tr("Löschen", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

/** Nur Android meldet [HcAvailability.UPDATE_REQUIRED]. */
private const val HEALTH_CONNECT_LINK = "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"

/** Datenschutztext, auch für die Nachfrage von $service selbst. */
fun healthPrivacyText(service: String, revokePath: String): String =
    tr("Stickpump liest aus $service dein Körpergewicht und deinen Körperfettanteil. ", "Stickpump reads your body weight and body fat from $service. ") +
        tr("Die Werte erscheinen im Dashboard (Gewichtstrend), im Bereich Levels (Körpergewicht für die Stärke-Level) ", "The values appear in the dashboard (weight trend), in Levels (body weight for strength levels) ") +
        tr("und im Fortschritt.\n\n", "and in Progress.\n\n") +
        tr("Auf Android liest Stickpump außerdem deine Schritte der letzten 7 Tage und zeigt sie im Dashboard. ", "On Android, Stickpump also reads your steps of the last 7 days and shows them in the dashboard. ") +
        tr("Sie werden nur angezeigt und nicht gespeichert.\n\n", "They are only displayed and not stored.\n\n") +
        tr("Nur wenn du \"Trainings nach $service schreiben\" einschaltest, legt Stickpump für jedes beendete Training ", "Only if you switch on \"Write workouts to $service\", Stickpump creates for every finished workout ") +
        tr("eine Krafttraining-Einheit an (Name, Start und Ende, keine Sätze oder Gewichte). Andere Apps mit Zugriff darauf ", "a strength training session (name, start and end, no sets or weights). Other apps with access to it ") +
        tr("können diese Einheiten sehen.\n\n", "can see these sessions.\n\n") +
        tr("Die gelesenen Werte bleiben auf diesem Gerät in der App-Datenbank. ", "The values read stay on this device in the app database. ") +
        tr("Es gibt keinen Server und kein Konto; die Daten werden nicht an Dritte weitergegeben.\n\n", "There is no server and no account; the data is not passed on to third parties.\n\n") +
        tr("Du kannst den Zugriff jederzeit entziehen: $revokePath. ", "You can revoke access at any time: $revokePath. ") +
        tr("Bereits importierte Werte lassen sich in den Stickpump-Einstellungen unter $service löschen.", "Values already imported can be deleted in the Stickpump settings under $service.")
