package de.gymtracker.ui.common

import de.gymtracker.data.db.supportDirectory
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UniformTypeIdentifiers.UTTypeMovie
import platform.darwin.NSObject
import platform.UniformTypeIdentifiers.loadFileRepresentationForContentType

/** Verweis auf ein Video im eigenen Speicher: "video:" und der Dateiname. Der volle Pfad ändert sich unter iOS bei jedem Update. */
private const val SCHEME = "video:"

/** iOS gibt keinen dauerhaften Zugriff auf Videos der Mediathek, deshalb kopiert die App sie zu sich. */
@OptIn(ExperimentalForeignApi::class)
internal object Videos {
    private val files = NSFileManager.defaultManager
    private val folder get() = supportDirectory() + "/videos"

    fun isVideo(uri: String) = uri.startsWith(SCHEME)

    fun play(uri: String) {
        val name = uri.removePrefix(SCHEME)
        if ('/' in name) return
        val player = AVPlayer(uRL = NSURL.fileURLWithPath("$folder/$name"))
        topViewController()?.presentViewController(AVPlayerViewController().apply { this.player = player }, animated = true) { player.play() }
    }

    /** Zeigt die Mediathek und kopiert das gewählte Video. Null bei Abbruch oder wenn das Kopieren scheitert. */
    suspend fun pick(): String? = withContext(Dispatchers.Main) {
        var delegate: NSObject? = null // UIKit hält den Delegate nur schwach
        try {
            suspendCancellableCoroutine { cont ->
                val picker = PHPickerViewController(PHPickerConfiguration().apply { filter = PHPickerFilter.videosFilter })
                val handler = object : NSObject(), PHPickerViewControllerDelegateProtocol {
                    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                        picker.dismissViewControllerAnimated(true, null)
                        val provider = (didFinishPicking.firstOrNull() as? PHPickerResult)?.itemProvider
                        if (provider == null) cont.resume(null)
                        else provider.loadFileRepresentationForContentType(UTTypeMovie, openInPlace = false) { url, _, _ ->
                            // Die Datei verschwindet nach diesem Aufruf wieder.
                            cont.resume(url?.let(::store))
                        }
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

    private fun store(source: NSURL): String? {
        files.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        val name = NSUUID().UUIDString + "." + (source.pathExtension ?: "mov")
        return if (files.copyItemAtURL(source, NSURL.fileURLWithPath("$folder/$name"), null)) SCHEME + name else null
    }

    /** Löscht Kopien, die keine Übung mehr nutzt. */
    fun deleteUnused(used: List<String>) {
        files.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>()
            .filter { SCHEME + it !in used }
            .forEach { files.removeItemAtPath("$folder/$it", null) }
    }
}
