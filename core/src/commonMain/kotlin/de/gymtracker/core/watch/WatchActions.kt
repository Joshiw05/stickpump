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

/** Ein Satz mehr für die Übung, offen am Ende. Alte Sätze früherer Trainings fallen dabei weg. */
fun WatchClient.addSet(exercise: WatchExercise, nowMs: Long): WatchClient {
    val workout = running ?: return this
    val set = WatchFlow.extraSet(exercise, nowMs)
    if (view()?.setEditing == true) {
        return send(WatchEvent.AddSet(newId(), workout.startedAtMs, set.id, exercise.id, exercise.exerciseId, set.weightKg, set.reps, set.rir))
    }
    return copy(added = added.filter { it.workout == workout.startedAtMs } + WatchAdded(workout.startedAtMs, exercise.id, set))
}

/**
 * Der letzte Satz einer Übung bleibt. Vor der Antwort des Handys auf einen Start von der Uhr zählen Sätze nach ihrer Stelle,
 * dann würde ein Löschen die folgenden verschieben.
 */
fun WatchClient.canRemove(exercise: WatchExercise, set: WatchSet): Boolean =
    exercise.sets.size > 1 && (added.any { it.set.id == set.id } || (view()?.setEditing == true && set.id > 0))

fun WatchClient.removeSet(exercise: WatchExercise, set: WatchSet): WatchClient {
    val workout = running ?: return this
    if (!canRemove(exercise, set)) return this
    if (added.any { it.set.id == set.id }) return removeAdded(set.id)
    return send(WatchEvent.RemoveSet(newId(), workout.startedAtMs, exercise.id, exercise.exerciseId, set.id))
}

private fun WatchClient.removeAdded(setId: Long): WatchClient = copy(added = added.filter { it.set.id != setId })

/** Hakt einen Satz mit den eingegebenen Werten ab (ein hinzugefügter Satz kommt dabei dazu, siehe [WatchFlow.extraSet]) und startet die Pause nach denselben Regeln wie das Handy. */
fun WatchClient.log(exercise: WatchExercise, set: WatchSet, weightKg: Double, reps: Int, rir: Int?, nowMs: Long, type: SetType = set.type): WatchClient {
    val workout = running ?: return this
    val start = workout.startedAtMs
    val atMs = if (WatchIds.isAdded(set.id)) set.id else nowMs
    val logged = removeAdded(set.id).send(WatchEvent.LogSet(newId(), start, atMs, exercise.id, set.id, exercise.exerciseId, type, weightKg, reps, rir))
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

// Cardio

fun WatchClient.startCardio(exercise: WatchExercise, nowMs: Long): WatchClient {
    val workout = running ?: return this
    val activity = exercise.cardio?.activity ?: return this
    return endRest().copy(cardio = WatchCardioRun(workout.startedAtMs, exercise.id, exercise.exerciseId, activity, nowMs))
}

/** Hält die Zeit an. Gespeichert wird erst mit [saveCardio]. */
fun WatchClient.stopCardio(distanceMeters: Double?, kcal: Int?, nowMs: Long): WatchClient {
    val run = cardio?.takeIf { it.stopped == null } ?: return this
    val seconds = ((nowMs - run.startedAtMs) / 1000).toInt().coerceAtLeast(1)
    return copy(cardio = run.copy(stopped = WatchCardioLog(nowMs, seconds, distanceMeters?.takeIf { it > 0 }, kcal?.takeIf { it > 0 })))
}

fun WatchClient.changeCardio(change: (WatchCardioLog) -> WatchCardioLog): WatchClient =
    cardio?.stopped?.let { copy(cardio = cardio.copy(stopped = change(it))) } ?: this

fun WatchClient.saveCardio(): WatchClient {
    val run = cardio ?: return this
    val log = run.stopped ?: return this
    return copy(cardio = null).send(WatchEvent.Cardio(newId(), run.workout, run.exercise, run.exerciseId, run.activity, log))
}

fun WatchClient.discardCardio(): WatchClient = copy(cardio = null)

/** Am Handy beendet, während auf der Uhr noch Cardio lief: Die Einheit zählt bis jetzt. */
fun WatchClient.keepCardio(distanceMeters: Double?, kcal: Int?, nowMs: Long): WatchClient =
    if (cardio == null || running?.startedAtMs == cardio.workout) this else stopCardio(distanceMeters, kcal, nowMs).saveCardio()
