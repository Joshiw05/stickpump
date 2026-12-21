package de.gymtracker.core.release

/** Ein GitHub-Release, soweit für das Update relevant. [apkUrl] ist null, wenn keine APK angehängt ist. */
data class RemoteRelease(
    val tag: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val apkUrl: String?,
    val apkSize: Long,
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

    fun isTrustedApkUrl(url: String): Boolean = url.startsWith(ALLOWED_PREFIX) && url.endsWith(".apk")

    /** Neuestes installierbares Release (kein Entwurf, vertrauenswürdige APK) im Vergleich zur installierten Version. */
    fun evaluate(current: String, releases: List<RemoteRelease>): UpdateStatus {
        val currentClean = current.substringBefore('-')
        val newest = releases
            .filter { !it.draft && it.apkUrl != null && isTrustedApkUrl(it.apkUrl) }
            .filter { it.version.firstOrNull()?.isDigit() == true }
            .maxWithOrNull { a, b -> Changelog.compare(a.version, b.version) }
        return if (newest != null && Changelog.compare(newest.version, currentClean) > 0) {
            UpdateStatus.Available(newest, currentClean)
        } else {
            UpdateStatus.UpToDate(currentClean)
        }
    }
}
