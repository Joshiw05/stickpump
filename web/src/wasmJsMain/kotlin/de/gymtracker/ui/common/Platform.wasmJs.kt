@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gymtracker.JsBytes
import de.gymtracker.JsFile
import de.gymtracker.core.i18n.tr
import de.gymtracker.data.backup.BackupException
import de.gymtracker.stickpump
import de.gymtracker.ui.settings.MessageDialog
import kotlin.io.encoding.Base64
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

/** Der Browser fragt erst nach dem Ziel, wenn die fertige Datei da ist. */
internal class ExportFile(val name: String, private val mimeType: String) : PickedFile {
    override suspend fun readText() = error("Nur zum Schreiben")
    override suspend fun writeText(text: String): Boolean = stickpump.saveText(name, mimeType, text).await<JsBoolean>().toBoolean()
}

internal class ImportFile(val file: JsFile) : PickedFile {
    override suspend fun readText(): String = readable { stickpump.readText(file).await<JsString>().toString() }
    suspend fun readBytes(): JsBytes = readable { stickpump.readBytes(file).await() }

    /** Zum Beispiel, wenn die Datei noch in iCloud liegt und das iPhone sie nicht laden kann. */
    private inline fun <T> readable(read: () -> T): T = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        throw BackupException(tr("Die Datei ließ sich nicht lesen. Liegt sie in iCloud, lade sie zuerst in der Dateien-App.", "The file could not be read. If it is in iCloud, download it in the Files app first."), e)
    }
    override suspend fun writeText(text: String) = error("Nur zum Lesen")
}

@Composable
actual fun rememberSaveFile(mimeType: String, onPicked: (PickedFile) -> Unit): (suggestedName: String) -> Unit = { onPicked(ExportFile(it, mimeType)) }

@Composable
actual fun rememberShareFile(mimeType: String): (fileName: String, text: String) -> Unit = { name, text -> stickpump.saveText(name, mimeType, text) }

@Composable
actual fun rememberOpenFile(mimeTypes: List<String>, onPicked: (PickedFile) -> Unit): () -> Unit = rememberPick(mimeTypes.joinToString(","), ::ImportFile, onPicked)

/** Öffnet die Dateiauswahl und liest mit [read]. Solange das dauert, steht es auf der Seite, und jeder Fehler auch. */
@Composable
private fun <T> rememberPick(accept: String, read: suspend (JsFile) -> T, onPicked: (T) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    var reading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    if (reading) AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = { Text(tr("Datei wird eingelesen …", "Reading the file …")) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
    )
    failure?.let { MessageDialog(tr("Hat nicht geklappt", "That did not work"), it) { failure = null } }
    return {
        // Außerhalb von launch: Safari öffnet die Auswahl nur direkt beim Tipp.
        val choice = stickpump.pick(accept)
        scope.launch {
            try {
                val file = choice.await<JsFile?>() ?: return@launch
                reading = true
                val content = read(file)
                reading = false
                picked(content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                failure = tr("Die Datei ließ sich nicht einlesen: ${e.message}", "The file could not be read: ${e.message}")
            } finally {
                reading = false
            }
        }
    }
}

/** Kommt nie vor: Ohne Ordner zeigt die App stattdessen die Erinnerung an die Sicherung. */
@Composable
actual fun rememberPickFolder(onDenied: () -> Unit, onPicked: (uri: String, label: String) -> Unit): () -> Unit = onDenied

@Composable
actual fun rememberPickVideo(onPicked: (uri: String) -> Unit): () -> Unit =
    rememberPick("video/*", { stickpump.keepVideo(it).await<JsString>().toString() }, onPicked)

@Composable
actual fun rememberPickPhoto(onPicked: (jpeg: ByteArray) -> Unit): () -> Unit =
    rememberPick("image/*", { Base64.decode(stickpump.readPhoto(it).await<JsString>().toString()) }, onPicked)

@Composable
actual fun rememberOpenLink(): (uri: String) -> Unit = remember { { uri -> if (uri.startsWith("video:")) stickpump.playVideo(uri) else stickpump.openLink(uri) } }

@Composable
actual fun WorkoutScreenEffects() {
    DisposableEffect(Unit) {
        stickpump.setAwake(true)
        onDispose { stickpump.setAwake(false) }
    }
}

/** Compose animiert den Dialog hier selbst. */
@Composable
actual fun DialogMotion() = Unit
