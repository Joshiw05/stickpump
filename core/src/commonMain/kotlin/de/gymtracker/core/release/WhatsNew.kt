package de.gymtracker.core.release

/** Entscheidet, welche Neuerungen das Pop-up nach einem Update zeigt. Reine Logik, kein Speicher. */
object WhatsNew {
    /** Höchstens so viele Versionen auf einmal, damit das Pop-up klein bleibt (wer mehrere übersprungen hat, sieht die neuesten). */
    const val MAX_VERSIONS = 3

    /**
     * @param lastSeen zuletzt gezeigte Version, null wenn noch keine gespeichert ist
     * @param current installierte Version
     * @param knownInstall die Installation gab es schon vor diesem Start. Eine frische Installation (oder eine Wiederherstellung auf
     *   einem neuen Gerät) bekommt kein Pop-up. Ohne gespeicherte Version gilt eine bekannte Installation als Update von einer
     *   Version, die das Pop-up noch nicht kannte, und zeigt nur die aktuelle Version.
     * Leer = nichts zu zeigen. Neueste zuerst.
     */
    fun pending(lastSeen: String?, current: String, knownInstall: Boolean, releases: List<ReleaseNote> = Changelog.releases): List<ReleaseNote> {
        val shown = when {
            lastSeen != null -> releases.filter { Changelog.compare(it.version, lastSeen) > 0 && Changelog.compare(it.version, current) <= 0 }
            knownInstall -> releases.filter { Changelog.compare(it.version, current) == 0 }
            else -> emptyList()
        }
        return shown.take(MAX_VERSIONS)
    }
}
