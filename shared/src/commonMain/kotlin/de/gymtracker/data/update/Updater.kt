package de.gymtracker.data.update

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.core.release.UpdateCheck
import de.gymtracker.core.release.UpdateStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Prüft die GitHub-Releases auf eine neuere Version. Kontakt zu GitHub gibt es nur auf ausdrücklichen Tastendruck
 * im Versionsbildschirm.
 */
abstract class Updater {
    /** Endung der Datei dieser Plattform, z. B. ".apk". */
    protected abstract val suffix: String

    /** Beschriftung des Knopfs und Erklärung darunter. */
    abstract val installLabel: String
    abstract val installHint: String

    /** Erklärung vor der ersten Prüfung. */
    open val checkHint: String
        get() = tr("Prüft bei GitHub, ob es eine neuere Version gibt. Nur auf Tastendruck, nichts läuft im Hintergrund.", "Checks GitHub for a newer version. Only on tap, nothing runs in the background.")

    /** Holt den Text einer Adresse. Fehler kommen als [UpdateException] mit einer Meldung für den Nutzer. */
    protected abstract suspend fun get(url: String): String

    /** Installiert das Release oder öffnet den Download. [onProgress] bekommt 0 bis 1 oder -1, wenn die Größe unbekannt ist. */
    abstract suspend fun install(release: RemoteRelease, onProgress: (Float) -> Unit)

    open suspend fun check(current: String): UpdateStatus = UpdateCheck.evaluate(current, parseReleases(get("https://api.github.com/repos/${UpdateCheck.repoFor(suffix)}/releases?per_page=30"), suffix), suffix)

    protected fun httpError(code: Int) = UpdateException(
        when (code) {
            403, 429 -> tr("GitHub begrenzt gerade die Anfragen. Bitte später erneut versuchen.", "GitHub is currently rate-limiting requests. Please try again later.")
            404 -> tr("Release nicht gefunden.", "Release not found.")
            else -> tr("GitHub hat mit Fehler $code geantwortet.", "GitHub responded with error $code.")
        },
    )
}

/** Liest die Antwort von GitHub und nimmt je Release die Datei mit der Endung [suffix]. */
fun parseReleases(body: String, suffix: String): List<RemoteRelease> {
    val list = try {
        Json.parseToJsonElement(body) as JsonArray
    } catch (e: Exception) {
        throw UpdateException(tr("Die Antwort von GitHub ist nicht lesbar.", "The response from GitHub is not readable."), e)
    }
    return list.filterIsInstance<JsonObject>().map { o ->
        val file = (o["assets"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
            .filter { it.text("name").endsWith(suffix) }
            // Bevorzugt die versionierte Datei, nicht den wandernden "Stickpump.apk"-Alias.
            .minByOrNull { if (it.text("name") == "Stickpump$suffix") 1 else 0 }
        RemoteRelease(
            tag = o.text("tag_name"),
            draft = (o["draft"] as? JsonPrimitive)?.booleanOrNull == true,
            prerelease = (o["prerelease"] as? JsonPrimitive)?.booleanOrNull == true,
            fileUrl = file?.text("browser_download_url")?.takeIf { it.isNotBlank() },
            fileSize = (file?.get("size") as? JsonPrimitive)?.longOrNull ?: 0L,
            notes = o.text("body"),
        )
    }
}

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
