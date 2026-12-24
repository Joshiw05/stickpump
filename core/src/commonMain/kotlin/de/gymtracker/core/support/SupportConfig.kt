package de.gymtracker.core.support

/**
 * Die zwei Stellen, die man für "Entwickler unterstützen" austauschen muss. Solange sie leer sind, bleibt der
 * jeweilige Teil in der App ausgeblendet. Nichts davon schaltet Funktionen frei.
 */
object SupportConfig {
    /** Adresse, die im Browser aufgeht, z. B. eine PayPal.me-Adresse. Leer = Eintrag, Seite und Hinweis erscheinen nicht. */
    const val SUPPORT_URL: String = "https://ko-fi.com/stickpump"

    /**
     * Öffentlicher Schlüssel (ECDSA P-256, unkomprimierter Punkt, 65 Bytes, base64url ohne Auffüllung) zum Prüfen der
     * Mitwirkenden-Schlüssel. Erzeugt mit `scripts/support-key.sh init`. Der private Teil bleibt außerhalb des Repos.
     * Leer = das Feld für den Mitwirkenden-Schlüssel erscheint nicht.
     */
    const val CONTRIBUTOR_PUBLIC_KEY: String = "BNdX_Of-kSg11DVQnQALQV8AZs6UuBpgam8o4hRSEKax_0HeciO0wY4-dA7iXzDAOyxEEJza-7ELo0DQ34ANI-4"

    val enabled: Boolean get() = SUPPORT_URL.isNotBlank()
}
