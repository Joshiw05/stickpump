package de.gymtracker.data.backup

import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/**
 * Anmeldung bei Google für den Drive-Bereich "appdata" über die Google-Play-Dienste (Authorization API, kein Passwort in der App).
 * Optional: ohne Aufruf von [authorize] wird Google nie kontaktiert.
 */
@Singleton
class DriveAuth @Inject constructor(@ApplicationContext private val context: Context) : DriveTokenProvider {

    private val request: AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DriveBackupFolder.SCOPE))).build()

    /** Fragt Google an. Bei erstmaliger Zustimmung liefert das Ergebnis einen [AuthorizationResult.getPendingIntent], den die UI startet. */
    suspend fun authorize(): AuthorizationResult = suspendCoroutine { cont ->
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener {
                cont.resumeWithException(BackupException("Anmeldung bei Google fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}", it))
            }
    }

    /** Token ohne Oberfläche (Hintergrund-Sicherung). Fehlt die Zustimmung, muss der Nutzer in den Einstellungen neu verbinden. */
    override suspend fun token(): String {
        val result = authorize()
        if (result.hasResolution()) throw BackupException("Die Verbindung zu Google Drive ist abgelaufen. Bitte in den Einstellungen erneut verbinden.")
        return result.accessToken ?: throw BackupException("Google hat kein Zugriffstoken geliefert. Bitte erneut verbinden.")
    }

    fun pendingIntentOf(result: AuthorizationResult): PendingIntent? = result.pendingIntent
}
