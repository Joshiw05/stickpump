@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalComposeUiApi::class)

package de.gymtracker.ui.nutrition

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.WebElementView
import de.gymtracker.stickpump
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlinx.browser.document
import kotlinx.coroutines.await
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLVideoElement

/**
 * Kamera für den Scan. Das Kamerabild liegt über der gezeichneten Oberfläche, deshalb bleibt oben Platz für den Zurück-Knopf,
 * der Zielrahmen ist ein eigenes Element, und während einer Rückfrage ([active] ist falsch) ist das Bild ausgeblendet.
 */
@Composable
internal fun BarcodeCamera(active: Boolean, onCode: suspend (String) -> Unit, denied: @Composable (openSettings: () -> Unit) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val isActive by rememberUpdatedState(active)
    val report by rememberUpdatedState(onCode)
    // Die Stile stehen am Element: Compose hängt es in einen Shadow Root, den das Stylesheet der Seite nicht erreicht.
    val video = remember {
        (document.createElement("video") as HTMLVideoElement).apply {
            setAttribute("playsinline", "")
            muted = true
            style.cssText = "width:100%;height:100%;object-fit:cover;display:block"
        }
    }
    val frame = remember {
        val target = (document.createElement("div") as HTMLElement).apply {
            style.cssText = "position:absolute;left:10%;right:10%;top:50%;height:140px;transform:translateY(-50%);" +
                "border:3px solid #fff;border-radius:16px;box-shadow:0 0 0 9999px rgba(0,0,0,.45);box-sizing:border-box"
        }
        (document.createElement("div") as HTMLElement).apply {
            style.cssText = "position:relative;width:100%;height:100%;overflow:hidden;background:#000"
            append(video, target)
        }
    }

    LaunchedEffect(attempt) {
        failed = false
        // Ein Code auf einmal: Solange der vorige verarbeitet wird, verfallen weitere.
        val codes = Channel<String>(Channel.RENDEZVOUS)
        launch { for (code in codes) report(code) }
        val stop = try {
            stickpump.startCamera(video) { if (isActive) codes.trySend(it) }.await<JsAny>()
        } catch (e: Throwable) {
            failed = true
            return@LaunchedEffect codes.close().let { }
        }
        try { awaitCancellation() } finally { call(stop) }
    }
    // Eine abgelehnte Erlaubnis lässt sich von hier nicht ändern, aber der Browser fragt beim nächsten Versuch wieder.
    if (failed) denied { attempt++ }
    else WebElementView(
        factory = { frame },
        modifier = Modifier.fillMaxSize().padding(top = 64.dp),
        update = { it.style.visibility = if (active) "visible" else "hidden" },
    )
}

private fun call(action: JsAny): Unit = js("action()")
