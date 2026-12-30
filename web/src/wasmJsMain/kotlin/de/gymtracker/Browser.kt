@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise
import org.w3c.dom.HTMLVideoElement
import org.w3c.dom.Worker

/** Eine vom Nutzer gewählte Datei (JavaScript `File`). */
internal external interface JsFile : JsAny

/** Bytes im Browser. Sie bleiben dort, weil das Kopieren nach Wasm Byte für Byte liefe. */
internal external interface JsBytes : JsAny

/** Eine entpackte Sicherung. */
internal external interface JsBackup : JsAny {
    fun text(name: String): String?
    fun header(name: String): String?
    fun size(name: String): Int
    fun stage(name: String): Promise<JsAny?>
}

/** Was `resources/platform.js` bereitstellt. */
internal external interface StickpumpJs : JsAny {
    val worker: Worker
    fun loadAssets(names: String): Promise<JsAny?>
    fun asset(name: String): String?
    fun setLanguage(tag: String)
    fun language(): String?

    fun saveText(name: String, mime: String, text: String): Promise<JsBoolean>
    fun pick(accept: String): Promise<JsFile?>
    fun readText(file: JsFile): Promise<JsString>
    fun readBytes(file: JsFile): Promise<JsBytes>
    fun keepVideo(file: JsFile): Promise<JsString>
    fun playVideo(uri: String): Promise<JsAny?>
    fun deleteUnusedVideos(used: String): Promise<JsAny?>
    fun readPhoto(file: JsFile): Promise<JsString>
    fun postJson(url: String, body: String): Promise<JsString?>
    fun openLink(uri: String)

    /** Demo auf der Webseite, siehe [fillDemo]. */
    val demo: Boolean

    /** Name aus [de.gymtracker.ui.InstallWay], null = als App geöffnet oder installiert. Jede Änderung meldet [onInstallChange]. */
    fun installWay(): String?
    fun onInstallChange(callback: () -> Unit)
    fun install()

    /** Eine neue Fassung ist fertig geladen, während die App offen ist. [onUpdateReady] meldet es. */
    fun updateReady(): Boolean
    fun onUpdateReady(callback: () -> Unit)
    fun applyUpdate()

    fun isIphone(): Boolean
    fun runShortcut(name: String, text: String)
    fun copyText(text: String)
    /** Zwischenablage lesen; verweigert der Browser das, öffnet sich ein Feld zum Einfügen. */
    fun readClipboard(hint: String, ok: String, cancel: String, done: (String) -> Unit)

    fun setAwake(on: Boolean)
    fun restFinished()
    fun workoutNotice(title: String, text: String)
    fun closeWorkoutNotice()
    fun startCamera(video: HTMLVideoElement, onCode: (String) -> Unit): Promise<JsAny>
    fun hasCamera(): Boolean

    fun exportBackup(manifest: String, preferences: String): Promise<JsBytes>
    fun saveBackup(name: String, zip: JsBytes): Promise<JsBoolean>
    fun keepSafetyCopy(name: String, zip: JsBytes): Promise<JsAny?>
    fun size(bytes: JsBytes): Int
    fun openBackup(zip: JsBytes, limit: (String, Double) -> Unit): Promise<JsBackup>
    fun inspect(fileName: String, queries: String): Promise<JsString>
    fun unstage(): Promise<JsAny?>
    fun commitRestore(): Promise<JsAny?>

    fun persist(): Promise<JsBoolean>
    fun reload()
}

internal external val stickpump: StickpumpJs
