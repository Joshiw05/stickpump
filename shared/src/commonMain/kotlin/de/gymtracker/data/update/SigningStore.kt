package de.gymtracker.data.update

import de.gymtracker.core.release.SigningExpiry
import de.gymtracker.core.release.SigningExpiryRules
import de.gymtracker.core.release.SigningPeriod
import de.gymtracker.data.KeyValueStore
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ablauf der Signatur und die Angabe des Nutzers, wann er erneuert hat. Eigene Datei, bewusst nicht Teil der Sicherung. */
class SigningStore(
    private val prefs: KeyValueStore,
    private val period: SigningPeriod,
    private val now: () -> Instant = { Clock.System.now() },
    /** Plant die Mitteilung neu. */
    private val schedule: (SigningExpiry) -> Unit,
) {
    private val _expiry = MutableStateFlow(read())
    val expiry: StateFlow<SigningExpiry> = _expiry.asStateFlow()

    /** Beim Öffnen der App. */
    fun refresh() {
        _expiry.value = read()
        schedule(_expiry.value)
    }

    fun markRenewed() {
        prefs.edit { putLong(KEY_RENEWED, now().toEpochMilliseconds()) }
        refresh()
    }

    private fun read(): SigningExpiry {
        val renewed = prefs.getLong(KEY_RENEWED, 0L).takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds)
        return SigningExpiryRules.expiry(period, renewed, now())
    }

    companion object {
        const val PREFS = "signing"
        private const val KEY_RENEWED = "renewedAtMs"
    }
}
