@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import de.gymtracker.JsFile
import de.gymtracker.stickpump
import kotlin.io.encoding.Base64
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

/** Der Browser fragt erst nach dem Ziel, wenn die fertige Datei da ist. */
internal class ExportFile(val name: String, private val mimeType: String) : PickedFile {
    override suspend fun readText() = error("Nur zum Schreiben")
    override suspend fun writeText(text: String): Boolean = stickpump.saveText(name, mimeType, text).await<JsBoolean>().toBoolean()
}

internal class ImportFile(val file: JsFile) : PickedFile {
    override suspend fun readText(): String = stickpump.readText(file).await<JsString>().toString()
    override suspend fun writeText(text: String) = error("Nur zum Lesen")
}

@Composable
actual fun rememberSaveFile(mimeType: String, onPicked: (PickedFile) -> Unit): (suggestedName: String) -> Unit = { onPicked(ExportFile(it, mimeType)) }

@Composable
actual fun rememberShareFile(mimeType: String): (fileName: String, text: String) -> Unit = { name, text -> stickpump.saveText(name, mimeType, text) }

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        // Außerhalb von launch: Safari öffnet die Auswahl nur direkt beim Tipp.
        val choice = stickpump.pick(mimeTypes.joinToString(","))
        scope.launch { choice.await<JsFile?>()?.let { picked(ImportFile(it)) } }
    }
}

/** Kommt nie vor: Ohne Ordner zeigt die App stattdessen die Erinnerung an die Sicherung. */
@Composable
actual fun rememberPickFolder(onDenied: () -> Unit, onPicked: (uri: String, label: String) -> Unit): () -> Unit = onDenied

@Composable
actual fun rememberPickVideo(onPicked: (uri: String) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        val choice = stickpump.pickVideo()
        scope.launch { choice.await<JsString?>()?.let { picked(it.toString()) } }
    }
}

@Composable
actual fun rememberPickPhoto(onPicked: (jpeg: ByteArray) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    return {
        val choice = stickpump.pickPhoto()
        scope.launch { choice.await<JsString?>()?.let { picked(Base64.decode(it.toString())) } }
    }
}

@Composable
actual fun rememberOpenLink(): (uri: String) -> Unit = remember { { uri -> if (uri.startsWith("video:")) stickpump.playVideo(uri) else stickpump.openLink(uri) } }

@Composable
actual fun WorkoutScreenEffects() {
    DisposableEffect(Unit) {
        stickpump.setAwake(true)
        onDispose { stickpump.setAwake(false) }
    }
}
