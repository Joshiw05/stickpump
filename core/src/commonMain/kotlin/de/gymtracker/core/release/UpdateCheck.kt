package de.gymtracker.core.release

/** Ein GitHub-Release, soweit für das Update relevant. [fileUrl] ist null, wenn keine Datei für diese Plattform angehängt ist. */
data class RemoteRelease(
    val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val fileUrl: String?,
    val fileSize: Long,
    val notes: String,
) {
    /** "v3.2.0" wird zu "3.2.0". */
    val version: String get() = tag.removePrefix("v").removePrefix("V")
}

sealed interface UpdateStatus {
    data class UpToDate(val current: String) : UpdateStatus
    data class Available(val release: RemoteRelease, val current: String) : UpdateStatus
}

object UpdateCheck {
    /** Nur der Host der eigenen Releases ist als Download erlaubt (Schutz vor manipulierten Antworten). */
    private val ALLOWED_PREFIX = "https://github.com/Joshiw05/stickpump/releases/download/"

    /** [suffix] ist die Dateiendung der Plattform, z. B. ".apk". */
    fun isTrustedUrl(url: String, suffix: String): Boolean = url.startsWith(ALLOWED_PREFIX) && url.endsWith(suffix)

    /** Neuestes installierbares Release (kein Entwurf, vertrauenswürdige Datei) im Vergleich zur installierten Version. */
    fun evaluate(current: String, releases: List<RemoteRelease>, suffix: String = ".apk"): UpdateStatus {
        val currentClean = current.substringBefore('-')
        val newest = releases
            .filter { !it.draft && it.fileUrl != null && isTrustedUrl(it.fileUrl, suffix) }
            .filter { it.version.firstOrNull()?.isDigit() == true }
            .maxWithOrNull { a, b -> Changelog.compare(a.version, b.version) }
        return if (newest != null && Changelog.compare(newest.version, currentClean) > 0) {
            UpdateStatus.Available(newest, currentClean)
        } else {
            UpdateStatus.UpToDate(currentClean)
        }
    }
}
