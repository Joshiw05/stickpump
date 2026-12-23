package de.gymtracker.data.update

import de.gymtracker.core.release.RemoteRelease
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import platform.UIKit.UIApplication

/** iOS lässt keine App sich selbst installieren. AltStore lädt, signiert und installiert die neue Version aus der eigenen Quelle. */
internal object IosUpdater : Updater() {
    override val suffix = ".ipa"
    override val installLabel = "In AltStore öffnen"
    override val installHint = "AltStore lädt die neue Version, signiert sie mit deiner Apple-ID und installiert sie über die alte. " +
        "Deine Daten bleiben erhalten, solange du die App nicht löschst."

    override suspend fun install(release: RemoteRelease, onProgress: (Float) -> Unit) {
        val opened = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                UIApplication.sharedApplication.openURL(checkNotNull(NSURL.URLWithString(ALTSTORE_LINK)), emptyMap<Any?, Any>()) { cont.resume(it) }
            }
        }
        if (!opened) throw UpdateException("AltStore ist auf diesem iPhone nicht installiert.")
    }

    override suspend fun get(url: String): String = suspendCancellableCoroutine { cont ->
        val request = NSMutableURLRequest(uRL = checkNotNull(NSURL.URLWithString(url)))
        request.setValue("application/vnd.github+json", forHTTPHeaderField = "Accept")
        request.setValue("Stickpump-App", forHTTPHeaderField = "User-Agent")
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, _ ->
            val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt()
            when {
                data == null || code == null -> cont.resumeWithException(UpdateException("GitHub ist nicht erreichbar. Bitte Internetverbindung prüfen."))
                code !in 200..299 -> cont.resumeWithException(httpError(code))
                else -> cont.resume(NSString.create(data, NSUTF8StringEncoding)?.toString().orEmpty())
            }
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

    private const val ALTSTORE_LINK = "altstore://source?url=https://raw.githubusercontent.com/Joshiw05/stickpump-ios/main/altstore.json"
}
