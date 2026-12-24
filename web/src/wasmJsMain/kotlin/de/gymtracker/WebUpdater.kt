@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker

import de.gymtracker.core.i18n.tr
import de.gymtracker.core.release.RemoteRelease
import de.gymtracker.core.release.UpdateStatus
import de.gymtracker.data.update.UpdateException
import de.gymtracker.data.update.Updater
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlinx.coroutines.await

/** Neue Versionen kommen von der eigenen Adresse der App. Der Service Worker lädt sie, ein Neustart wechselt um. */
internal object WebUpdater : Updater() {
    override val suffix = ""
    override val installLabel get() = tr("Neu starten und aktualisieren", "Restart and update")
    override val installHint get() = tr("Die neue Version ist schon geladen. Deine Daten bleiben erhalten.", "The new version is already loaded. Your data is kept.")
    override val checkHint get() = tr(
        "Fragt app.stickpump.de nach einer neueren Version. Das passiert auch bei jedem Start, sie gilt dann ab dem nächsten Öffnen.",
        "Asks app.stickpump.de for a newer version. This also happens on every start, the new version then applies the next time you open the app.",
    )

    override suspend fun check(current: String): UpdateStatus {
        val version = try {
            stickpump.findUpdate().await<JsString?>()?.toString()
        } catch (e: Throwable) {
            throw UpdateException(tr("Keine Verbindung. Bitte Internetverbindung prüfen.", "No connection. Please check your internet connection."), e)
        }
        return if (version == null) UpdateStatus.UpToDate(current)
        else UpdateStatus.Available(RemoteRelease(tag = "v$version", draft = false, prerelease = true, fileUrl = null, fileSize = 0, notes = ""), current)
    }

    override suspend fun install(release: RemoteRelease, onProgress: (Float) -> Unit) { stickpump.applyUpdate().await<JsAny?>() }
    override suspend fun get(url: String) = error("Nicht genutzt")
}
