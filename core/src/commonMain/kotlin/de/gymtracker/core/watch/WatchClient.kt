package de.gymtracker.core.watch

import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import de.gymtracker.core.workout.RestExercise
import de.gymtracker.core.workout.RestRules
import de.gymtracker.core.workout.RestSet
import de.gymtracker.core.workout.RestStep
import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.serialization.Serializable

/** Findet Übung und Satz über echte IDs oder, bei auf der Uhr gestarteten Trainings, über die Stelle ([WatchIds]). */
fun WatchWorkout.exercise(id: Long): WatchExercise? =
    if (id < 0) exercises.getOrNull(WatchIds.exerciseIndex(id)) else exercises.firstOrNull { it.id == id }

fun WatchExercise.set(id: Long): WatchSet? =
    if (id < 0) sets.getOrNull(WatchIds.setIndex(id)) else sets.firstOrNull { it.id == id || (WatchIds.isAdded(id) && it.doneAtMs == id) }

val WatchWorkout.doneSets: Int get() = exercises.sumOf { e -> e.sets.count { it.done } }

/** Rechnet Eingaben der Uhr auf den Stand des Handys, damit die Uhr ohne Verbindung sofort richtig anzeigt. */
object WatchReducer {
    fun apply(state: WatchState, event: WatchEvent): WatchState {
        if (event is WatchEvent.Start) {
            val day = state.days.firstOrNull { it.dayId == event.dayId }
            if (state.workout != null || day == null) return state
            return state.copy(workout = WatchWorkout(event.workout, day.name, exercises = day.exercises), days = emptyList(), finished = null)
        }
        val w = state.workout?.takeIf { it.startedAtMs == event.workout } ?: return state
        val changed = when (event) {
            is WatchEvent.LogSet -> w.log(event)
            // Ein hinzugefügter Satz verschwindet beim Zurücknehmen wieder.
            is WatchEvent.ReopenSet -> w.updateSet(event.exercise, event.set) { if (WatchIds.isAdded(event.set)) null else it.copy(done = false) }
            is WatchEvent.AddSet -> w.copy(
                exercises = w.exercises.map { e ->
                    if (e.id != w.exercise(event.exercise)?.id || e.set(event.atMs) != null) e
                    else e.copy(sets = e.sets + WatchSet(event.atMs, weightKg = event.weightKg, reps = event.reps, rir = event.rir, doneAtMs = event.atMs))
                },
            )
            is WatchEvent.RemoveSet -> w.updateSet(event.exercise, event.set) { null }
            is WatchEvent.Rest -> w.copy(rest = event.rest)
            is WatchEvent.RestEnabled -> w.copy(restEnabled = event.enabled, rest = w.rest.takeIf { event.enabled })
            is WatchEvent.Locker -> w.copy(locker = event.number)
            is WatchEvent.Cardio -> w.copy(
                exercises = w.exercises.map { e ->
                    if (e.cardio == null || e.id != w.exercise(event.exercise)?.id) e
                    else e.copy(cardio = e.cardio.copy(logs = e.cardio.logs.filter { it.atMs != event.log.atMs } + event.log))
                },
            )
            is WatchEvent.Finish -> return state.copy(workout = null, finished = w.finished(event.atMs))
            is WatchEvent.Vitals, is WatchEvent.Start -> w
        }
        return state.copy(workout = changed)
    }

    private fun WatchWorkout.log(event: WatchEvent.LogSet): WatchWorkout {
        val exercise = exercise(event.exercise) ?: return this
        val with = if (exercise.set(event.set) != null || !WatchIds.isAdded(event.set)) this else copy(
            exercises = exercises.map { if (it.id == exercise.id) it.copy(sets = it.sets + WatchSet(event.set, weightKg = 0.0, reps = 0, doneAtMs = event.atMs)) else it },
        )
        return with.updateSet(event.exercise, event.set) {
            val before = with.exercise(event.exercise)!!.sets.takeWhile { s -> s.id != it.id }
            it.copy(type = event.type, parentId = WatchFlow.dropParent(event.type, it.parentId, before), weightKg = event.weightKg, reps = event.reps, rir = event.rir, done = true)
        }
    }

    /** [change] liefert null, um den Satz zu entfernen. */
    private fun WatchWorkout.updateSet(exerciseId: Long, setId: Long, change: (WatchSet) -> WatchSet?): WatchWorkout {
        val exercise = exercise(exerciseId) ?: return this
        val set = exercise.set(setId) ?: return this
        return copy(
            exercises = exercises.map { e ->
                if (e.id != exercise.id) e else e.copy(sets = e.sets.mapNotNull { if (it.id == set.id) change(it) else it })
            },
        )
    }

    /** Ohne erledigten Satz verwirft das Handy das Training, dann gibt es auch keinen Überblick. */
    private fun WatchWorkout.finished(atMs: Long): WatchFinished? {
        val done = exercises.flatMap { it.sets }.filter { it.done }
        if (done.isEmpty() && exercises.all { it.cardio?.logs.isNullOrEmpty() }) return null
        return WatchFinished(
            startedAtMs, atMs, name,
            workingSets = done.count { it.type == SetType.WORKING },
            tonnageKg = done.filter { it.type != SetType.WARMUP }.sumOf { it.weightKg * it.reps },
            locker = locker,
        )
    }
}

/** [stopped] ist gesetzt, sobald die Zeit angehalten ist und nur noch bestätigt wird. */
@Serializable
data class WatchCardioRun(
    val workout: Long,
    val exercise: Long,
    val exerciseId: Long,
    val activity: String,
    val startedAtMs: Long,
    val stopped: WatchCardioLog? = null,
)

/** Hinzugefügter, noch offener Satz, den eine ältere Handy-App erst mit dem Abhaken erfährt. */
@Serializable
data class WatchAdded(val workout: Long, val exercise: Long, val set: WatchSet)

/** Alles, was sich die Uhr merkt: letzter Stand des Handys und noch nicht bestätigte Eingaben. */
@Serializable
data class WatchClient(
    val snapshot: WatchState? = null,
    val outbox: List<WatchEvent> = emptyList(),
    /** Start des Trainings, dessen Abschluss schon weggetippt wurde. */
    val dismissed: Long = 0,
    /** Laufende oder gestoppte, noch nicht gespeicherte Cardio-Einheit. */
    val cardio: WatchCardioRun? = null,
    val added: List<WatchAdded> = emptyList(),
) {
    /** Was die Uhr anzeigt. */
    fun view(): WatchState? {
        val state = snapshot?.let { outbox.fold(it, WatchReducer::apply) } ?: return null
        val workout = state.workout ?: return state
        val own = added.filter { it.workout == workout.startedAtMs }
        if (own.isEmpty()) return state
        return state.copy(
            workout = workout.copy(exercises = workout.exercises.map { e -> e.copy(sets = e.sets + own.filter { it.exercise == e.id }.map { it.set }) }),
        )
    }

    fun received(state: WatchState): WatchClient {
        val applied = state.applied.toSet()
        return copy(snapshot = state, outbox = outbox.filter { it.id !in applied })
    }

    fun send(vararg events: WatchEvent): WatchClient = copy(outbox = outbox + events)

    /** Abschluss mit Spindnummer: bis zum Wegtippen, höchstens [FINISHED_VISIBLE_MS] nach dem Ende. */
    fun finishedToShow(nowMs: Long): WatchFinished? =
        view()?.takeIf { it.workout == null }?.finished
            ?.takeIf { it.startedAtMs != dismissed && nowMs - it.endedAtMs < FINISHED_VISIBLE_MS }

    companion object {
        const val FINISHED_VISIBLE_MS = 60 * 60 * 1000L
    }
}

/** Nächster offener Satz und Navigation im Training. */
object WatchFlow {
    fun nextSet(exercise: WatchExercise): WatchSet? = exercise.sets.firstOrNull { !it.done }

    /** Noch etwas zu tun: ein offener Satz oder Cardio ohne Einheit. */
    fun isOpen(exercise: WatchExercise): Boolean = exercise.cardio?.logs?.isEmpty() ?: (nextSet(exercise) != null)

    /** Gewählte Übung, solange sie offen ist; sonst die nächste offene danach, sonst die erste offene, sonst die letzte. */
    fun current(workout: WatchWorkout, selected: Long?): WatchExercise? {
        val picked = selected?.let(workout::exercise)
        if (picked != null && isOpen(picked)) return picked
        val after = workout.exercises.drop(workout.exercises.indexOf(picked) + 1)
        return after.firstOrNull(::isOpen)
            ?: workout.exercises.firstOrNull(::isOpen)
            ?: workout.exercises.lastOrNull()
    }

    /** Pause und nächste Übung nach dem Abhaken. [workout] enthält den Satz schon als erledigt. */
    data class After(val rest: WatchRest?, val nextExercise: Long?)

    fun afterSet(state: WatchState, workout: WatchWorkout, setId: Long, nowMs: Long): After {
        val after = RestRules.afterSet(
            workout.exercises.map { e -> RestExercise(e.id, e.supersetGroup, e.sets.map { RestSet(it.id, it.type, it.parentId, it.done) }) },
            setId,
        )
        val seconds = when (after.step) {
            RestStep.CONTINUE -> return After(workout.rest, null)
            RestStep.SKIP -> null
            RestStep.WARMUP_REST -> state.warmupRestSeconds
            RestStep.WORKING_REST -> state.restSeconds
        }?.takeIf { workout.restEnabled }
        return After(seconds?.let { WatchRest(it, nowMs + it * 1000L) }, after.nextExerciseId)
    }

    /** Vorlage für einen weiteren Satz: Werte des letzten, aber immer ein Arbeitssatz. */
    fun extraSet(exercise: WatchExercise, atMs: Long): WatchSet {
        val last = exercise.sets.lastOrNull { it.type == SetType.WORKING } ?: exercise.sets.lastOrNull()
        return WatchSet(atMs, weightKg = last?.weightKg ?: 0.0, reps = last?.reps ?: 0, rir = last?.rir)
    }

    /** Ausgangssatz eines Drop-Satzes: der bisherige, sonst der letzte erledigte Satz davor (oder dessen Ausgangssatz). */
    fun dropParent(type: SetType, current: Long?, before: List<WatchSet>): Long? =
        if (type != SetType.DROP) null else current ?: before.lastOrNull { it.done && it.type != SetType.WARMUP }?.let { it.parentId ?: it.id }

    /** Text im Ziffernfeld nach einer Taste: höchstens drei Stellen, beim Gewicht dazu zwei nach dem Komma. */
    fun typed(text: String, key: Char, decimal: Boolean): String {
        val comma = text.indexOf(',')
        return when {
            key == ',' -> if (decimal && comma < 0) text.ifEmpty { "0" } + "," else text
            comma >= 0 -> if (text.length - comma <= 2) text + key else text
            text == "0" -> key.toString()
            else -> if (text.length < 3) text + key else text
        }
    }

    /** Nächstes Gewicht (kg) in festen Schritten von 0,5 kg oder 1 lb. Krumme Werte rasten auf den nächsten Schritt ein. */
    fun step(current: Double, up: Boolean, unit: WeightUnit = WeightUnit.KG): Double {
        val size = if (unit == WeightUnit.KG) 0.5 else 1.0
        val steps = unit.fromKg(current) / size
        val next = if (up) floor(steps + EPS) + 1 else ceil(steps - EPS) - 1
        return unit.toKg(next.coerceAtLeast(0.0) * size)
    }

    private const val EPS = 0.001
}
