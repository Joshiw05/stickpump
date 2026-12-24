@file:OptIn(ExperimentalWasmJsInterop::class)

package de.gymtracker.core

import kotlin.js.ExperimentalWasmJsInterop

/** Lädt die Zeitzonen-Tabellen für Tests wie `TimeZone.of("Europe/Berlin")`. */
@JsModule("@js-joda/timezone")
private external object JsJodaTimeZoneModule

@OptIn(ExperimentalStdlibApi::class)
@Suppress("unused")
@EagerInitialization
private val timeZones = JsJodaTimeZoneModule
