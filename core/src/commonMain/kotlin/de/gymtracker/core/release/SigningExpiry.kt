package de.gymtracker.core.release

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Laufzeit aus dem Signaturprofil im App-Paket (nur iOS, mit kostenloser Apple-ID 7 Tage). */
data class SigningPeriod(val created: Instant, val expires: Instant) {
    val length: Duration get() = expires - created
}

/** Ablauf der Signatur. [estimated] heißt: AltStore hat inzwischen erneuert, [at] ist dann der spätestmögliche Zeitpunkt. */
data class SigningExpiry(val at: Instant, val estimated: Boolean) {
    /** Karte im Dashboard. */
    fun isSoon(now: Instant) = at - now <= CARD_BEFORE
    val notifyAt: Instant get() = at - NOTIFY_BEFORE

    companion object {
        private val CARD_BEFORE = 2.days
        private val NOTIFY_BEFORE = 1.days
    }
}

object SigningExpiryRules {
    /** Liest Beginn und Ende aus dem Text von `embedded.mobileprovision`. Null, wenn sie fehlen oder unbrauchbar sind. */
    fun parse(profile: String): SigningPeriod? {
        fun date(key: String) = Regex("<key>$key</key>\\s*<date>([^<]+)</date>").find(profile)?.groupValues?.get(1)?.let(Instant::parseOrNull)
        val created = date("CreationDate") ?: return null
        val expires = date("ExpirationDate") ?: return null
        return SigningPeriod(created, expires).takeIf { it.length.isPositive() }
    }

    /**
     * Erneuert AltStore im Hintergrund, kann das Datum im App-Paket veraltet sein. Deshalb zählt auch [renewedAt], die Angabe des
     * Nutzers. Läuft die App noch nach dem bekannten Ende, wurde sie spätestens dann erneuert.
     */
    fun expiry(period: SigningPeriod, renewedAt: Instant?, now: Instant): SigningExpiry {
        val known = maxOf(period.expires, renewedAt?.plus(period.length) ?: period.expires)
        if (now < known) return SigningExpiry(known, estimated = false)
        val missed = ((now - known) / period.length).toInt() + 1
        return SigningExpiry(known + period.length * missed, estimated = true)
    }
}
