@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker.core.support

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny

internal actual fun verifyEcdsaP256(publicKeyPoint: ByteArray, message: ByteArray, signatureDer: ByteArray): Boolean =
    p256.verify(signatureDer.toUint8Array(), message.toUint8Array(), publicKeyPoint.toUint8Array(), derOptions())

private fun ByteArray.toUint8Array(): JsAny = newUint8Array(size).also { array -> forEachIndexed { i, b -> setByte(array, i, b.toInt()) } }

private fun newUint8Array(size: Int): JsAny = js("new Uint8Array(size)")
private fun setByte(array: JsAny, index: Int, value: Int) { js("array[index] = value") }

/** Java und Apple lassen beide Hälften des Wertebereichs von s zu, darum hier auch. */
private fun derOptions(): JsAny = js("({ format: 'der', lowS: false })")
