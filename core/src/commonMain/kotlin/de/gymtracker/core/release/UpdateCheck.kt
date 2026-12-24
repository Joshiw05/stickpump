package de.gymtracker.core.release

/** Ein GitHub-Release, soweit für das Update relevant. [fileUrl] ist null, wenn keine Datei für diese Plattform angehängt ist. */
data class RemoteRelease(
    val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val fileUrl: String?,
    val fileSize: Long,
    val notes: String,
    /** Von GitHub berechnete Prüfsumme der Datei ("sha256:…"), falls vorhanden. */
    val fileDigest: String? = null,
) {
    /** "v3.2.0" wird zu "3.2.0". */
    val version: String get() = tag.removePrefix("v").removePrefix("V")
}

sealed interface UpdateStatus {
    data class UpToDate(val current: String) : UpdateStatus
    data class Available(val release: RemoteRelease, val current: String) : UpdateStatus
}

object UpdateCheck {
    /** Nur die eigenen Releases sind als Download erlaubt (Schutz vor manipulierten Antworten). Android und iPhone haben je ein Repo. */
    fun repoFor(suffix: String): String = if (suffix == ".ipa") "Joshiw05/stickpump-ios" else "Joshiw05/stickpump"

    /** [suffix] ist die Dateiendung der Plattform, z. B. ".apk". */
    fun isTrustedUrl(url: String, suffix: String): Boolean = url.startsWith("https://github.com/${repoFor(suffix)}/releases/download/") && url.endsWith(suffix)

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
