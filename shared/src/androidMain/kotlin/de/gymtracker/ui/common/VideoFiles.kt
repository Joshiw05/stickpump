package de.gymtracker.ui.common

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.util.UUID

/**
 * Eigene Übungsvideos liegen als Kopie im App-Speicher (`files/videos`) und werden über den FileProvider der App
 * geöffnet. Nur so lassen sie sich sichern und wiederherstellen: Ein Link auf eine Datei des Geräts verfällt mit dem Gerät.
 */
object VideoFiles {
    const val DIR = "videos"

    fun dir(context: Context): File = File(context.filesDir, DIR)

    /** Der FileProvider der App, derselbe wie für Updates und geteilte Dateien (`update_paths.xml`). */
    private fun prefix(context: Context) = "content://${context.packageName}.updates/$DIR/"

    fun uri(context: Context, file: File) = prefix(context) + file.name

    /** Die Datei hinter einer eigenen Video-Adresse, sonst null (Link, Adresse einer fremden App). */
    fun file(context: Context, uri: String): File? {
        if (!uri.startsWith(prefix(context))) return null
        val name = uri.removePrefix(prefix(context))
        return if (isSafeName(name)) File(dir(context), name) else null
    }

    /** Dateinamen in der Sicherung und im Speicher: nur Buchstaben, Ziffern, Punkt, Strich, keine Pfade. */
    fun isSafeName(name: String) = name.matches(NAME) && name != "." && name != ".."

    /** Kopiert ein gewähltes Video in den App-Speicher und liefert die Adresse der Kopie, oder null, wenn das Lesen scheitert. */
    fun copyIn(context: Context, source: Uri): String? = try {
        val type = context.contentResolver.getType(source)
        val extension = type?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }?.takeIf { it.matches(EXTENSION) } ?: "mp4"
        val target = File(dir(context).apply { mkdirs() }, "${UUID.randomUUID()}.$extension")
        val input = context.contentResolver.openInputStream(source) ?: return null
        try {
            input.use { from -> target.outputStream().use { to -> from.copyTo(to) } }
            uri(context, target)
        } catch (e: Exception) {
            target.delete()
            null
        }
    } catch (e: Exception) {
        null
    }

    /** Löscht Kopien, die keine Übung mehr nutzt. */
    fun deleteUnused(context: Context, usedUris: List<String>) {
        val keep = usedUris.mapNotNull { file(context, it)?.name }.toSet()
        dir(context).listFiles()?.filter { it.isFile && it.name !in keep }?.forEach { it.delete() }
    }

    private val NAME = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}")
    private val EXTENSION = Regex("[a-z0-9]{1,5}")
}
