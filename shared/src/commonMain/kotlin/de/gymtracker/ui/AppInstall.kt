package de.gymtracker.ui

import kotlinx.coroutines.flow.StateFlow

/** Wie sich die Web-App im aktuellen Browser einrichten lässt. */
enum class InstallWay {
    /** Der Browser installiert auf Knopfdruck ([AppInstall.install]): Chrome und Edge am PC. */
    PROMPT,

    /** Chrome, Edge und andere ohne Angebot: über das Symbol in der Adressleiste. */
    ADDRESS_BAR,
    FIREFOX,
    SAFARI_MAC,
    IPHONE,
    ANDROID,
}

/** Einrichtung der Web-App als App mit eigenem Symbol. */
interface AppInstall {
    /** Null, sobald Stickpump als App läuft oder in diesem Browser installiert wurde. Dann erscheint nichts mehr. */
    val way: StateFlow<InstallWay?>

    /** Wurde der Hinweis auf dem Dashboard weggetippt? Der Eintrag in den Einstellungen bleibt. */
    val hintDismissed: StateFlow<Boolean>
    fun dismissHint()

    /** Öffnet die Rückfrage des Browsers, nur bei [InstallWay.PROMPT]. */
    fun install()
}

/** Neue Fassung der Web-App, die schon geladen ist und beim nächsten Start gilt. */
interface AppUpdate {
    val ready: StateFlow<Boolean>

    /** Schaltet die neue Fassung frei und lädt die App neu. Ein laufendes Training steht in der Datenbank und bleibt erhalten. */
    fun apply()
}
