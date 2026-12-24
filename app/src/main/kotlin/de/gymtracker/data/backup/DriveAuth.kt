package de.gymtracker.data.backup

import de.gymtracker.core.i18n.tr
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/**
 * Anmeldung bei Google für den Drive-Bereich "appdata" über die Google-Play-Dienste (Authorization API, kein Passwort in der App).
 * Optional: ohne Aufruf von [authorize] wird Google nie kontaktiert.
 */
class DriveAuth(private val context: Context) : DriveTokenProvider {

    private val request: AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DriveBackupFolder.SCOPE))).build()

    /** Fragt Google an. Bei erstmaliger Zustimmung liefert das Ergebnis einen [AuthorizationResult.getPendingIntent], den die UI startet. */
    suspend fun authorize(): AuthorizationResult = suspendCoroutine { cont ->
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener {
                cont.resumeWithException(BackupException(tr("Anmeldung bei Google fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}", "Google sign-in failed: ${it.message ?: it.javaClass.simpleName}"), it))
            }
    }

    /** Token ohne Oberfläche (Hintergrund-Sicherung). Fehlt die Zustimmung, muss der Nutzer in den Einstellungen neu verbinden. */
    override suspend fun token(): String {
        val result = authorize()
        if (result.hasResolution()) throw BackupException(tr("Die Verbindung zu Google Drive ist abgelaufen. Bitte in den Einstellungen erneut verbinden.", "The connection to Google Drive has expired. Please reconnect in Settings."))
        return result.accessToken ?: throw BackupException(tr("Google hat kein Zugriffstoken geliefert. Bitte erneut verbinden.", "Google did not return an access token. Please reconnect."))
    }

}
