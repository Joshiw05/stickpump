package de.gymtracker.wear

import android.content.SharedPreferences
import androidx.core.content.edit
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.watch.VitalsRecorder
import de.gymtracker.core.watch.WatchClient
import de.gymtracker.core.watch.WatchCodec
import de.gymtracker.core.watch.WatchEvent
import de.gymtracker.core.watch.WatchOutbox
import de.gymtracker.core.watch.WatchState
import de.gymtracker.core.watch.WorkoutVitals
import de.gymtracker.core.watch.keepCardio
import de.gymtracker.core.watch.vitals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** null = die Uhr misst es nicht. */
data class CardioLive(val distanceMeters: Double? = null, val kcal: Int? = null)

/** Gezählte Wiederholungen des Satzes nach [doneSets] erledigten Sätzen. So landet ein Zählstand nie beim nächsten Satz. */
data class RepCount(val doneSets: Int, val reps: Int)

/**
 * Gedächtnis der Uhr. Jede Eingabe wird erst gespeichert und dann verschickt, damit sie einen Neustart übersteht.
 * [push] überträgt die Liste unbestätigter Eingaben ans Handy.
 */
class WatchStore(private val prefs: SharedPreferences, private val push: (WatchOutbox) -> Unit) {
    private val _client = MutableStateFlow(prefs.getString(KEY_CLIENT, null)?.let(WatchCodec::client) ?: WatchClient())
    val client: StateFlow<WatchClient> = _client.asStateFlow()

    /** Aktueller Puls. 0 = Messung läuft, gerade ohne Signal; null = keine Messung. */
    val bpm = MutableStateFlow<Int?>(null)

    /** Laufende Aufzeichnung für die Anzeige, null ohne Messung. */
    val vitals = MutableStateFlow<WorkoutVitals?>(null)

    /** Messwerte der laufenden Cardio-Einheit. */
    val cardio = MutableStateFlow(CardioLive())

    /** Zählstand des laufenden Satzes, null solange nichts erkannt ist. */
    val reps = MutableStateFlow<RepCount?>(null)

    private val _countReps = MutableStateFlow(prefs.getBoolean(KEY_COUNT_REPS, false))
    val countReps: StateFlow<Boolean> = _countReps.asStateFlow()

    fun setCountReps(on: Boolean) {
        prefs.edit { putBoolean(KEY_COUNT_REPS, on) }
        _countReps.value = on
    }

    private var openedAtMs = 0L

    @Synchronized
    fun update(change: (WatchClient) -> WatchClient) {
        val before = _client.value
        val after = change(before).keepCardio(cardio.value.distanceMeters, cardio.value.kcal, System.currentTimeMillis())
        if (after == before) return
        prefs.edit(commit = true) { putString(KEY_CLIENT, WatchCodec.encode(after)) }
        _client.value = after
        if (after.outbox != before.outbox) push(WatchOutbox(openedAtMs, after.outbox, cardio = true))
        sendFinishedRecording()
    }

    /** Uhr-App geöffnet: beim Handy melden, damit es seinen neuesten Stand schickt. */
    @Synchronized
    fun opened(nowMs: Long) {
        openedAtMs = nowMs
        push(WatchOutbox(openedAtMs, _client.value.outbox, cardio = true))
        sendFinishedRecording()
    }

    fun received(state: WatchState) {
        // Die Uhr zeigt die Sprache der Handy-App; wer nichts mitschickt (ältere App), behält die Uhrsprache.
        state.language.takeIf { it.isNotEmpty() }?.let { AppLocale.language = AppLanguage.fromTag(it) }
        update { it.received(state) }
    }

    // Pulsaufzeichnung

    private var recorder: Pair<Long, VitalsRecorder>? = null

    /**
     * Beginnt die Aufzeichnung oder setzt sie nach einem Neustart fort. [sameMeasurement]: Die Messung der Uhr lief dabei
     * weiter, ihre Kalorien enthalten die schon gespeicherten also bereits.
     */
    @Synchronized
    fun record(workout: Long, sameMeasurement: Boolean): VitalsRecorder {
        val current = recorder?.takeIf { it.first == workout }?.second
        if (current != null && sameMeasurement) return current
        val saved = current?.snapshot() ?: savedRecording()?.takeIf { it.workout == workout }?.vitals
        return VitalsRecorder(workout, if (sameMeasurement) saved?.copy(kcal = null) else saved).also { recorder = workout to it }
    }

    @Synchronized
    fun saveRecording() {
        val (workout, r) = recorder ?: return
        prefs.edit(commit = true) { putString(KEY_RECORDING, WatchCodec.encode(WatchOutbox(events = listOf(WatchEvent.Vitals("", workout, r.snapshot()))))) }
    }

    /** Training vorbei, egal ob auf Uhr oder Handy beendet: Aufzeichnung ans Handy geben. */
    private fun sendFinishedRecording() {
        saveRecording()
        val saved = savedRecording() ?: return
        if (_client.value.view()?.workout?.startedAtMs == saved.workout) return
        recorder = null
        prefs.edit(commit = true) { remove(KEY_RECORDING) }
        update { it.vitals(saved.workout, saved.vitals) }
    }

    private fun savedRecording(): WatchEvent.Vitals? =
        prefs.getString(KEY_RECORDING, null)?.let(WatchCodec::outbox)?.events?.firstOrNull() as? WatchEvent.Vitals

    companion object {
        const val PREFS = "watch"
        private const val KEY_CLIENT = "client"
        private const val KEY_COUNT_REPS = "countReps"
        private const val KEY_RECORDING = "recording"
    }
}
