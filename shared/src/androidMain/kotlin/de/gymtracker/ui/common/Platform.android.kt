package de.gymtracker.ui.common

import de.gymtracker.core.i18n.tr

import android.Manifest
import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import de.gymtracker.shared.R
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_TEXT_BYTES = 20 * 1024 * 1024

private class ContentFile(val uri: Uri, private val resolver: ContentResolver) : PickedFile {
    override suspend fun readText() = withContext(Dispatchers.IO) {
        val input = resolver.openInputStream(uri) ?: throw IOException(tr("Datei konnte nicht geöffnet werden.", "The file could not be opened."))
        input.use {
            // "Öffnen mit" nimmt jede Datei an, ein Video darf den Speicher nicht füllen.
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_TEXT_BYTES) throw IOException(tr("Die Datei ist zu groß.", "The file is too large."))
            }
            out.toByteArray().decodeToString()
        }
    }

    override suspend fun writeText(text: String) = withContext(Dispatchers.IO) {
        val out = resolver.openOutputStream(uri, "wt") ?: throw IOException(tr("Zieldatei konnte nicht geöffnet werden.", "The target file could not be opened."))
        out.use { it.write(text.encodeToByteArray()) }
        true
    }
}

/** Macht eine von außen geöffnete Datei (Intent-Adresse) lesbar. */
fun pickedFileOf(uri: Uri, resolver: ContentResolver): PickedFile = ContentFile(uri, resolver)

/** Adresse der Datei für Android-Code, der mehr als Text braucht. */
val PickedFile.uri: Uri get() = (this as ContentFile).uri

@Composable
actual fun rememberSaveFile(mimeType: String, onPicked: (PickedFile) -> Unit): (suggestedName: String) -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        if (uri != null) onPicked(ContentFile(uri, resolver))
    }
    return { launcher.launch(it) }
}

@Composable
actual fun rememberShareFile(mimeType: String): (fileName: String, text: String) -> Unit {
    val context = LocalContext.current
    return { fileName, text ->
        // Nur die zuletzt geteilte Datei bleibt liegen.
        val dir = File(context.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, fileName.replace('/', '-')).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val send = Intent(Intent.ACTION_SEND).setType(mimeType).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(fileName, uri) // damit auch das Teilen-Menü die Datei lesen darf
        context.startActivity(Intent.createChooser(send, null))
    }
}

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(ContentFile(uri, resolver))
    }
    return { launcher.launch(mimeTypes.toTypedArray()) }
}

@Composable
actual fun rememberPickFolder(onDenied: () -> Unit, onPicked: (uri: String, label: String) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            onPicked(uri.toString(), DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifBlank { uri.authority.orEmpty() })
        } catch (e: SecurityException) {
            onDenied()
        }
    }
    return { launcher.launch(null) }
}

@Composable
actual fun rememberPickVideo(onPicked: (uri: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val result by rememberUpdatedState(onPicked)
    // Das Video wird in den App-Speicher kopiert, damit es mit der Sicherung wandert. Scheitert das Kopieren, bleibt der Link auf die Datei.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val copy = withContext(Dispatchers.IO) { VideoFiles.copyIn(context, uri) }
            if (copy != null) result(copy) else {
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                result(uri.toString())
            }
        }
    }
    return { launcher.launch(arrayOf("video/*")) }
}

@Composable
actual fun rememberPickPhoto(onPicked: (jpeg: ByteArray) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val result by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { jpegFrom(resolver, uri) }.getOrNull() }?.let(result) }
    }
    return { launcher.launch(arrayOf("image/*")) }
}

private const val MAX_PHOTO_EDGE = 1600

/** Liest ein Bild verkleinert (Kantenlänge höchstens [MAX_PHOTO_EDGE]) und kodiert es als JPEG. */
private fun jpegFrom(resolver: ContentResolver, uri: Uri): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_PHOTO_EDGE) sample *= 2
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val scale = MAX_PHOTO_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
    return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}

@Composable
actual fun rememberOpenLink(): (uri: String) -> Unit {
    val context = LocalContext.current
    return { uri ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        }
    }
}

@Composable
actual fun WorkoutScreenEffects() {
    // Ab Android 13 braucht die Benachrichtigung der Pause eine Erlaubnis; einmal beim Start des Trainings fragen.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
actual fun DialogMotion() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    SideEffect { window.setWindowAnimations(R.style.StickDialogMotion) }
}
