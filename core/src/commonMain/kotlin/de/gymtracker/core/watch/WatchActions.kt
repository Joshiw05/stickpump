package de.gymtracker.core.watch

import de.gymtracker.core.model.SetType
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
private fun newId() = Uuid.random().toString()

private val WatchClient.running get() = view()?.workout

/** Startet einen Plantag. Läuft schon ein Training, passiert nichts. */
fun WatchClient.start(dayId: Long, nowMs: Long): WatchClient {
    val state = view() ?: return this
    if (state.workout != null || state.days.none { it.dayId == dayId }) return this
    return send(WatchEvent.Start(newId(), nowMs, dayId))
}

/** Hakt einen Satz mit den eingegebenen Werten ab (ein hinzugefügter Satz kommt dabei dazu, siehe [WatchFlow.extraSet]) und startet die Pause nach denselben Regeln wie das Handy. */
fun WatchClient.log(exercise: WatchExercise, set: WatchSet, weightKg: Double, reps: Int, rir: Int?, nowMs: Long, type: SetType = set.type): WatchClient {
    val workout = running ?: return this
    val start = workout.startedAtMs
    val atMs = if (WatchIds.isAdded(set.id)) set.id else nowMs
    val logged = send(WatchEvent.LogSet(newId(), start, atMs, exercise.id, set.id, exercise.exerciseId, type, weightKg, reps, rir))
    val state = logged.view() ?: return logged
    val rest = WatchFlow.afterSet(state, state.workout ?: return logged, set.id, nowMs).rest
    return if (rest == workout.rest) logged else logged.send(WatchEvent.Rest(newId(), start, rest))
}

/** Ändert einen schon erledigten Satz. Die Pause bleibt, wie sie ist. */
fun WatchClient.edit(exercise: WatchExercise, set: WatchSet, weightKg: Double, reps: Int, rir: Int?, nowMs: Long, type: SetType = set.type): WatchClient {
    val workout = running ?: return this
    // Noch nicht bestätigt: Eingabe selbst ändern. So bleibt es ein Satz, auch wenn das Handy das Training schon beendet hat.
    val pending = outbox.indexOfLast {
        it is WatchEvent.LogSet && it.workout == workout.startedAtMs && workout.exercise(it.exercise)?.let { e -> e.id == exercise.id && e.set(it.set)?.id == set.id } == true
    }
    if (pending < 0) {
        return send(WatchEvent.LogSet(newId(), workout.startedAtMs, nowMs, exercise.id, set.id, exercise.exerciseId, type, weightKg, reps, rir))
    }
    val old = outbox[pending] as WatchEvent.LogSet
    return copy(outbox = outbox.toMutableList().also { it[pending] = old.copy(id = newId(), type = type, weightKg = weightKg, reps = reps, rir = rir) })
}

/** Ein auf der Uhr abgehakter Satz, der sich zurücknehmen lässt. */
data class WatchUndo(val workout: Long, val exercise: Long, val set: Long)

fun WatchClient.reopen(undo: WatchUndo): WatchClient {
    val workout = running?.takeIf { it.startedAtMs == undo.workout } ?: return this
    val reopened = send(WatchEvent.ReopenSet(newId(), undo.workout, undo.exercise, undo.set))
    return if (workout.rest == null) reopened else reopened.endRest()
}

fun WatchClient.extendRest(seconds: Int, nowMs: Long): WatchClient {
    val workout = running ?: return this
    val rest = workout.rest?.takeIf { it.endAtMs > nowMs } ?: return this
    return send(WatchEvent.Rest(newId(), workout.startedAtMs, WatchRest(rest.totalSeconds + seconds, rest.endAtMs + seconds * 1000L)))
}

fun WatchClient.endRest(): WatchClient {
    val workout = running ?: return this
    return if (workout.rest == null) this else send(WatchEvent.Rest(newId(), workout.startedAtMs, null))
}

fun WatchClient.setRestEnabled(enabled: Boolean): WatchClient =
    running?.let { send(WatchEvent.RestEnabled(newId(), it.startedAtMs, enabled)) } ?: this

fun WatchClient.setLocker(number: String): WatchClient =
    running?.let { send(WatchEvent.Locker(newId(), it.startedAtMs, number.trim().ifEmpty { null })) } ?: this

fun WatchClient.finish(nowMs: Long): WatchClient =
    running?.let { send(WatchEvent.Finish(newId(), it.startedAtMs, nowMs)) } ?: this

fun WatchClient.vitals(workout: Long, vitals: WorkoutVitals): WatchClient =
    if (vitals.isEmpty) this else send(WatchEvent.Vitals(newId(), workout, vitals))
