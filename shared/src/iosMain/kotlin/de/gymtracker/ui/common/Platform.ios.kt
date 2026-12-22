package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import de.gymtracker.data.backup.folderBookmark
import de.gymtracker.data.readText
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeFolder
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject

/** Zeigt einen Dateidialog und wartet auf die Auswahl. Null bei Abbruch. */
private suspend fun pick(picker: UIDocumentPickerViewController): NSURL? = withContext(Dispatchers.Main) {
    var delegate: NSObject? = null // UIKit hält den Delegate nur schwach
    try {
        suspendCancellableCoroutine { cont ->
            val handler = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                    if (cont.isActive) cont.resume(didPickDocumentsAtURLs.firstOrNull() as? NSURL)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    if (cont.isActive) cont.resume(null)
                }
            }
            delegate = handler
            picker.delegate = handler
            topViewController()?.presentViewController(picker, animated = true, completion = null) ?: cont.resume(null)
        }
    } finally {
        delegate = null
    }
}

internal fun topViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.windows.filterIsInstance<UIWindow>().firstOrNull { it.isKeyWindow() }?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

/** iOS will zuerst die fertige Datei und fragt dann nach dem Ziel, deshalb erscheint der Dialog erst beim Schreiben. */
@OptIn(ExperimentalForeignApi::class)
internal class ExportFile(private val name: String) : PickedFile {
    override suspend fun readText() = error("Nur zum Schreiben")

    override suspend fun writeText(text: String): Boolean = save { path ->
        check(NSString.create(string = text).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)) {
            "Datei konnte nicht geschrieben werden."
        }
    }

    /** [write] legt die fertige Datei am Pfad ab, danach fragt iOS nach dem Ziel. false bei Abbruch. */
    suspend fun save(write: suspend (path: String) -> Unit): Boolean {
        val path = NSTemporaryDirectory() + name.replace('/', '-')
        write(path)
        return pick(UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true)) != null
    }
}

internal class ImportFile(val url: NSURL) : PickedFile {
    override suspend fun readText(): String = readText(checkNotNull(url.path))
    override suspend fun writeText(text: String) = error("Nur zum Lesen")
}

@Composable
actual fun rememberSaveFile(mimeType: String, onPicked: (PickedFile) -> Unit): (suggestedName: String) -> Unit = { onPicked(ExportFile(it)) }

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberShareFile(): (fileName: String, text: String) -> Unit = { fileName, text ->
    val path = NSTemporaryDirectory() + fileName.replace('/', '-')
    check(NSString.create(string = text).writeToFile(path, atomically = true, encoding = NSUTF8StringEncoding, error = null)) {
        "Datei konnte nicht geschrieben werden."
    }
    val sheet = UIActivityViewController(activityItems = listOf(NSURL.fileURLWithPath(path)), applicationActivities = null)
    // iPad braucht einen Ankerpunkt; ohne ihn bricht das Teilen-Blatt dort ab.
    topViewController()?.let { top ->
        sheet.popoverPresentationController?.apply {
            sourceView = top.view
            sourceRect = top.view.bounds
        }
        top.presentViewController(sheet, animated = true, completion = null)
    }
}

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        // asCopy: Die Datei liegt danach im eigenen Speicher und ist ohne weitere Erlaubnis lesbar.
        val types = mimeTypes.map { if (it.endsWith("*")) UTTypeItem else UTType.typeWithMIMEType(it) ?: UTTypeItem }.distinct()
        scope.launch { pick(UIDocumentPickerViewController(forOpeningContentTypes = types, asCopy = true))?.let { picked(ImportFile(it)) } }
    }
}

@Composable
actual fun rememberPickFolder(onDenied: () -> Unit, onPicked: (uri: String, label: String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val denied by rememberUpdatedState(onDenied)
    return {
        scope.launch {
            pick(UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFolder), asCopy = false))?.let { url ->
                val bookmark = folderBookmark(url)
                if (bookmark == null) denied() else picked(bookmark, url.lastPathComponent.orEmpty())
            }
        }
    }
}

@Composable
actual fun rememberPickVideo(onPicked: (uri: String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return { scope.launch { Videos.pick()?.let { picked(it) } } }
}

@Composable
actual fun rememberOpenLink(): (uri: String) -> Unit = remember {
    { uri -> if (Videos.isVideo(uri)) Videos.play(uri) else NSURL.URLWithString(uri)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) } }
}

@Composable
actual fun WorkoutScreenEffects() {
    DisposableEffect(Unit) {
        // Ohne App-Paket (Tests) gibt es weder Mitteilungen noch UIApplication, der Zugriff bricht den Prozess ab.
        if (NSBundle.mainBundle.bundleIdentifier == null) return@DisposableEffect onDispose { }
        UNUserNotificationCenter.currentNotificationCenter()
            .requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ -> }
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}
