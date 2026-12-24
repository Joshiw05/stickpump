@file:OptIn(ExperimentalWasmJsInterop::class)
@file:JsModule("@noble/curves/nist.js")

package de.gymtracker.core.support

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsModule

internal external interface NobleCurve : JsAny {
    fun verify(signature: JsAny, message: JsAny, publicKey: JsAny, options: JsAny): Boolean
}

internal external val p256: NobleCurve
