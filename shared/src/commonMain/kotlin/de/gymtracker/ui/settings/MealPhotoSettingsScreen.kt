package de.gymtracker.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gymtracker.LocalAppGraph
import de.gymtracker.core.i18n.localDecimal
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.workout.NumberInput
import de.gymtracker.ui.common.AlertDialog
import de.gymtracker.ui.common.AppCard
import de.gymtracker.ui.nutrition.PhotoModel
import kotlin.math.roundToInt

/** Kurzfassung für die Zeile in den Einstellungen. */
internal fun photoSummary(enabled: Boolean, model: PhotoModel): String = when {
    !enabled -> tr("Aus", "Off")
    model is PhotoModel.Ready -> tr("An", "On")
    model is PhotoModel.Loading -> tr("Modell wird geladen", "Downloading model")
    else -> tr("An, Modell fehlt noch", "On, model not downloaded yet")
}

@Composable
fun MealPhotoSettingsScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val reader = graph.platform.mealPhotos ?: return
    val enabled by graph.mealPhotoStore.enabled.collectAsState()
    val model by reader.model.collectAsState()
    MealPhotoSettingsContent(
        enabled, model, reader.enoughMemory, onBack, graph.mealPhotoStore::setEnabled,
        onDownload = reader.rememberDownload(), onCancel = reader::cancelDownload, onDelete = reader::delete,
    )
}

@Composable
fun MealPhotoSettingsContent(
    enabled: Boolean,
    model: PhotoModel,
    enoughMemory: Boolean,
    onBack: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    SettingsPage(tr("Foto-Erkennung", "Photo recognition"), onBack) {
        AppCard(Modifier.fillMaxWidth(), animateSize = false) {
            SwitchRow(tr("Mahlzeiten per Foto erkennen", "Recognize meals by photo"), if (enabled) tr("An", "On") else tr("Aus", "Off"), enabled, onEnabled)
        }
        // Belegter Speicher bleibt auch bei ausgeschalteter Funktion löschbar.
        if (enabled || model !is PhotoModel.Missing || model.partial) ModelCard(model, onDownload, onCancel) { confirmDelete = true }
        @Composable fun hint(text: String, warn: Boolean = false) =
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        if (!enoughMemory) hint(tr("Dein Handy hat wenig Arbeitsspeicher. Die Auswertung kann sehr lange dauern oder die App beenden.", "Your phone has little memory. The analysis may take very long or close the app."), warn = true)
        hint(tr("Du fotografierst dein Essen, die App schlägt Lebensmittel und Mengen vor. Eingetragen wird erst, was du bestätigst.", "You photograph your food and the app suggests foods and amounts. Nothing is logged until you confirm."))
        hint(tr("Alles läuft auf deinem Handy, Fotos werden nicht gesendet. Tempo und Ergebnis hängen vom Handy ab, ältere Geräte brauchen länger.", "Everything runs on your phone, photos are not sent. Speed and result depend on the phone, older devices take longer."))
        hint(tr("Ausgeschaltet bleibt alles wie bisher.", "When switched off, everything stays as it was."))
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("Modell löschen?", "Delete model?")) },
        text = { Text(tr("Für die Foto-Erkennung musst du es dann neu laden. Deine Einträge bleiben erhalten.", "You will have to download it again to use photo recognition. Your entries are kept.")) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(tr("Löschen", "Delete"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

@Composable
private fun ModelCard(model: PhotoModel, onDownload: () -> Unit, onCancel: () -> Unit, onDelete: () -> Unit) = when (model) {
    is PhotoModel.Missing -> SettingsCard(
        tr("Modell laden", "Download model"),
        tr("Einmalig 3,5 GB von huggingface.co, am besten im WLAN. Nach dem ersten Scan belegt die Foto-Erkennung rund 6 GB. Der Download läuft bei gesperrtem Display weiter.", "3.5 GB once from huggingface.co, best over Wi-Fi. After the first scan, photo recognition uses about 6 GB. The download continues while the screen is locked."),
    ) {
        model.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) { Text(if (model.partial) tr("Download fortsetzen", "Resume download") else tr("Jetzt laden", "Download now")) }
        if (model.partial) TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Text(tr("Angefangenen Download löschen", "Delete partial download")) }
    }
    is PhotoModel.Loading -> SettingsCard(tr("Modell wird geladen", "Downloading model")) {
        fun gb(mb: Long) = NumberInput.formatWeight((mb / 100.0).roundToInt() / 10.0).localDecimal()
        if (model.totalMb > 0) {
            LinearProgressIndicator(progress = { model.doneMb.toFloat() / model.totalMb }, modifier = Modifier.fillMaxWidth())
            Text(tr("${gb(model.doneMb)} von ${gb(model.totalMb)} GB", "${gb(model.doneMb)} of ${gb(model.totalMb)} GB"), style = MaterialTheme.typography.bodyMedium)
        } else LinearProgressIndicator(Modifier.fillMaxWidth())
        model.problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        FilledTonalButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(tr("Anhalten", "Pause")) }
    }
    PhotoModel.Ready -> SettingsCard(
        tr("Modell geladen", "Model downloaded"),
        tr("Belegt rund 6 GB: 3,5 GB Modell und nach dem ersten Scan 2,5 GB Cache, der Arbeitsspeicher und Wartezeit spart. Löschen entfernt beides. Beim nächsten Eintragen findest du die Kamera neben dem Barcode-Scan.", "Uses about 6 GB: 3.5 GB model and, after the first scan, 2.5 GB cache that saves memory and waiting time. Deleting removes both. When you log food, the camera is next to the barcode scan."),
    ) {
        FilledTonalButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) { Text(tr("Modell löschen", "Delete model")) }
    }
}
