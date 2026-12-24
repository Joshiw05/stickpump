package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import de.gymtracker.data.backup.DriveAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Optional: verbindet die App direkt mit Google Drive (versteckter App-Ordner). Ohne Aufruf bleibt die App komplett offline. */
@Composable
fun rememberDriveConnect(drive: DriveAuth, viewModel: AutoBackupViewModel): (forRestore: Boolean) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restore by rememberSaveable { mutableStateOf(false) }
    // Zustimmungsdialog von Google beim ersten Mal.
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        try {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(r.data)
            if (result.accessToken == null) viewModel.driveFailed(NOT_GRANTED) else viewModel.driveConnected(restore)
        } catch (e: Exception) {
            viewModel.driveFailed(e.message ?: NOT_GRANTED)
        }
    }
    return { forRestore ->
        restore = forRestore
        viewModel.driveWorking(true)
        scope.launch {
            try {
                val result = drive.authorize()
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    viewModel.driveWorking(false)
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    viewModel.driveConnected(forRestore)
                }
            } catch (e: CancellationException) {
                viewModel.driveWorking(false)
                throw e
            } catch (e: Exception) {
                viewModel.driveFailed(e.message ?: tr("Anmeldung bei Google fehlgeschlagen.", "Google sign-in failed."))
            }
        }
    }
}

private val NOT_GRANTED: String get() = tr("Zugriff auf Google Drive wurde nicht erteilt.", "Access to Google Drive was not granted.")
