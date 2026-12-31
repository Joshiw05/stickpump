package de.gymtracker.core.watch

import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Abgleich zwischen Handy und Uhr. Das Handy bleibt die einzige Quelle: Es schickt seinen Stand als [WatchState], die Uhr
 * schickt ihre noch nicht bestätigten [WatchEvent]s als Liste ([WatchOutbox]). Beides sind vollständige Stände und keine
 * Einzelnachrichten. Geht eine Übertragung verloren oder kommt sie doppelt, stimmt es nach der nächsten wieder.
 */

/** Stand des Handys für die Uhr. */
@Serializable
data class WatchState(
    /** Neuer als [WatchCodec.PROTOCOL] heißt: Die Uhr-App ist veraltet. */
    val protocol: Int = WatchCodec.PROTOCOL,
    /** Version der Handy-App, "4.3.0". Ist sie neuer als die der Uhr, bietet die Uhr ihr Update an. */
    val appVersion: String = "",
    /** Sprache der Handy-App ("de", "en"), die Uhr übernimmt sie. Leer bei älteren Handy-Apps: dann gilt die Sprache der Uhr. */
    val language: String = "",
    val unit: WeightUnit = WeightUnit.KG,
    val showRir: Boolean = false,
    val restSeconds: Int = 120,
    val warmupRestSeconds: Int = 60,
    /** Laufendes Training. */
    val workout: WatchWorkout? = null,
    /** Startbare Plantage, nur ohne laufendes Training. Vollständig, damit die Uhr auch ohne Handy starten kann. */
    val days: List<WatchDay> = emptyList(),
    /** Zuletzt beendetes Training (für Überblick und Spindnummer). */
    val finished: WatchFinished? = null,
    /** IDs der zuletzt verarbeiteten Ereignisse. Die Uhr streicht sie aus ihrer Liste. */
    val applied: List<String> = emptyList(),
    /** Die Handy-App versteht [WatchEvent.AddSet] und [WatchEvent.RemoveSet]. */
    val setEditing: Boolean = false,
)

@Serializable
data class WatchDay(
    val dayId: Long,
    val name: String,
    /** Wochentag oder "Heute". */
    val label: String = "",
    val suggested: Boolean = false,
    val exercises: List<WatchExercise> = emptyList(),
)

/** [startedAtMs] ist zugleich die Kennung des Trainings: Sie steht schon fest, wenn die Uhr ohne Handy startet. */
@Serializable
data class WatchWorkout(
    val startedAtMs: Long,
    val name: String,
    val locker: String? = null,
    val restEnabled: Boolean = false,
    val rest: WatchRest? = null,
    val exercises: List<WatchExercise> = emptyList(),
)

@Serializable
data class WatchRest(val totalSeconds: Int, val endAtMs: Long)

/** [id] ist die Übung im Training, [exerciseId] die in der Bibliothek. Vor dem Start gelten Platzhalter, siehe [WatchIds]. */
@Serializable
data class WatchExercise(
    val id: Long,
    val exerciseId: Long,
    val name: String,
    val supersetGroup: Int? = null,
    val sets: List<WatchSet> = emptyList(),
    /** Nur bei Cardio, dann ohne Sätze. */
    val cardio: WatchCardio? = null,
)

@Serializable
data class WatchCardio(
    /** Gespeicherter Wert aus `CardioMath.ACTIVITIES` oder der Name einer eigenen Übung. */
    val activity: String,
    val targetMinutes: Int? = null,
    val logs: List<WatchCardioLog> = emptyList(),
)

/** Eingetragene Einheit. [atMs] ist ihr Ende. */
@Serializable
data class WatchCardioLog(val atMs: Long, val durationSeconds: Int, val distanceMeters: Double? = null, val kcal: Int? = null)

@Serializable
data class WatchSet(
    val id: Long,
    val type: SetType = SetType.WORKING,
    val weightKg: Double,
    val reps: Int,
    val rir: Int? = null,
    val done: Boolean = false,
    val parentId: Long? = null,
    /** Zeitpunkt des Abhakens. Daran ist ein auf der Uhr hinzugefügter Satz zu erkennen, siehe [WatchIds.isAdded]. */
    val doneAtMs: Long? = null,
)

@Serializable
data class WatchFinished(
    val startedAtMs: Long,
    val endedAtMs: Long,
    val name: String,
    val workingSets: Int,
    val tonnageKg: Double,
    val locker: String? = null,
)

/** Eingabe auf der Uhr. [workout] ist [WatchWorkout.startedAtMs] des Trainings, zu dem sie gehört. */
@Serializable
sealed interface WatchEvent {
    val id: String
    val workout: Long

    /** Startet einen Plantag. Der Startzeitpunkt ist [workout]. */
    @Serializable
    @SerialName("start")
    data class Start(override val id: String, override val workout: Long, val dayId: Long) : WatchEvent

    /** Satz erledigt oder ein erledigter Satz geändert. [exerciseId] und Werte stehen dabei, damit der Satz auch zählt, wenn das Handy die Zeile schon entfernt hat. */
    @Serializable
    @SerialName("log")
    data class LogSet(
        override val id: String,
        override val workout: Long,
        val atMs: Long,
        val exercise: Long,
        val set: Long,
        val exerciseId: Long,
        val type: SetType,
        val weightKg: Double,
        val reps: Int,
        val rir: Int?,
    ) : WatchEvent

    /** Nimmt das Abhaken zurück. */
    @Serializable
    @SerialName("reopen")
    data class ReopenSet(override val id: String, override val workout: Long, val exercise: Long, val set: Long) : WatchEvent

    /** Neuer, noch offener Satz. [atMs] ist seine Kennung, siehe [WatchIds.isAdded]. Nur bei [WatchState.setEditing]. */
    @Serializable
    @SerialName("addSet")
    data class AddSet(
        override val id: String,
        override val workout: Long,
        val atMs: Long,
        val exercise: Long,
        val exerciseId: Long,
        val weightKg: Double,
        val reps: Int,
        val rir: Int?,
    ) : WatchEvent

    /** Satz gelöscht. Nur bei [WatchState.setEditing]. */
    @Serializable
    @SerialName("removeSet")
    data class RemoveSet(override val id: String, override val workout: Long, val exercise: Long, val exerciseId: Long, val set: Long) : WatchEvent

    /** Pause gestartet, geändert oder (null) beendet. */
    @Serializable
    @SerialName("rest")
    data class Rest(override val id: String, override val workout: Long, val rest: WatchRest?) : WatchEvent

    @Serializable
    @SerialName("restEnabled")
    data class RestEnabled(override val id: String, override val workout: Long, val enabled: Boolean) : WatchEvent

    @Serializable
    @SerialName("locker")
    data class Locker(override val id: String, override val workout: Long, val number: String?) : WatchEvent

    @Serializable
    @SerialName("finish")
    data class Finish(override val id: String, override val workout: Long, val atMs: Long) : WatchEvent

    /** Beendete Cardio-Einheit. Nur an ein Handy, das Cardio geschickt hat: Ältere könnten sonst die ganze Liste nicht lesen. */
    @Serializable
    @SerialName("cardio")
    data class Cardio(
        override val id: String,
        override val workout: Long,
        val exercise: Long,
        val exerciseId: Long,
        val activity: String,
        val log: WatchCardioLog,
    ) : WatchEvent

    /** Puls und Kalorien des ganzen Trainings, einmal am Ende. */
    @Serializable
    @SerialName("vitals")
    data class Vitals(override val id: String, override val workout: Long, val vitals: WorkoutVitals) : WatchEvent
}

/** Unbestätigte Eingaben der Uhr. [openedAtMs] ändert sich bei jedem Öffnen, damit sich die Uhr auch ohne Eingabe beim Handy meldet. */
@Serializable
data class WatchOutbox(
    val openedAtMs: Long = 0,
    val events: List<WatchEvent> = emptyList(),
    /** Die Uhr kann Cardio. Älteren Uhren schickt das Handy diese Übungen nicht, dort stünden sie ohne Sätze da. */
    val cardio: Boolean = false,
)

/** Platzhalter-IDs für Plantage: Vor dem Start gibt es noch keine Zeilen, also zählt die Stelle. */
object WatchIds {
    private const val STRIDE = 1000L
    fun exercise(index: Int): Long = -(index + 1) * STRIDE
    fun set(exerciseIndex: Int, setIndex: Int): Long = exercise(exerciseIndex) - setIndex - 1
    fun exerciseIndex(id: Long): Int = (-id / STRIDE - 1).toInt()
    fun setIndex(id: Long): Int = (-id % STRIDE - 1).toInt()

    /**
     * Auf der Uhr hinzugefügte Sätze heißen wie ihr Zeitpunkt. Den kennt auch das Handy, und keine Datenbank-ID wird so groß.
     * Ältere Handy-Apps kennen [WatchEvent.AddSet] nicht und erfahren den Satz erst mit dem Abhaken.
     */
    fun isAdded(setId: Long): Boolean = setId >= 1_000_000_000_000L
}

object WatchCodec {
    const val PROTOCOL = 1

    /** Pfade der beiden Stände im Wearable Data Layer. */
    const val PATH_STATE = "/stickpump/state"
    const val PATH_OUTBOX = "/stickpump/outbox"
    const val KEY_JSON = "json"

    /** Öffnet die Uhr-App vom Handy aus. */
    const val URI_OPEN = "stickpump://watch"

    /** "event" statt des üblichen "type", weil [WatchEvent.LogSet] selbst ein Feld `type` hat. */
    private val json = Json {
        ignoreUnknownKeys = true
        classDiscriminator = "event"
    }

    fun encode(state: WatchState): String = json.encodeToString(WatchState.serializer(), state)
    fun encode(outbox: WatchOutbox): String = json.encodeToString(WatchOutbox.serializer(), outbox)

    /** null, wenn der Text nicht lesbar ist (andere App-Version, beschädigt). */
    fun state(text: String): WatchState? = runCatching { json.decodeFromString(WatchState.serializer(), text) }.getOrNull()
    fun encode(client: WatchClient): String = json.encodeToString(WatchClient.serializer(), client)
    fun client(text: String): WatchClient? = runCatching { json.decodeFromString(WatchClient.serializer(), text) }.getOrNull()
    fun outbox(text: String): WatchOutbox? = runCatching { json.decodeFromString(WatchOutbox.serializer(), text) }.getOrNull()
}
