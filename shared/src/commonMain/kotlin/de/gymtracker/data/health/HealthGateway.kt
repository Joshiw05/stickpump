package de.gymtracker.data.health

import de.gymtracker.core.health.BodyMetricSample
import kotlin.time.Instant

enum class HcAvailability { AVAILABLE, UPDATE_REQUIRED, UNAVAILABLE }

/**
 * Ein beendetes Training für den Gesundheitsdienst. [clientRecordId] macht das Schreiben idempotent:
 * Der Dienst ersetzt einen Eintrag mit gleicher ID, wenn [version] größer ist, sonst bleibt er unverändert.
 */
data class WorkoutRecord(
    val clientRecordId: String,
    val version: Long,
    val title: String,
    val start: Instant,
    val end: Instant,
    /** Nachgetragen statt live aufgezeichnet. */
    val manualEntry: Boolean,
)

/** Dünne Schicht über den Gesundheitsdienst: Health Connect unter Android, Apple Health unter iOS. */
interface HealthGateway {
    fun availability(): HcAvailability
    val permissions: Set<String>
    /** Zusätzliche Lese-Berechtigungen für Magermasse, Knochenmasse, Körperwasser und Grundumsatz; leer, wenn der Dienst sie nicht hat. */
    val compositionPermissions: Set<String> get() = emptySet()
    /** Berechtigung für Daten älter als 30 Tage; null, wenn der Dienst sie nicht kennt. */
    val historyPermission: String? get() = null
    suspend fun grantedPermissions(): Set<String>

    /** Liest Gewicht, Körperfett und (soweit erlaubt) Körperzusammensetzung im Zeitraum [from, to) vollständig (mit Paginierung). */
    suspend fun read(from: Instant, to: Instant): List<BodyMetricSample>

    /** Schreibrecht für Trainings; null, wenn der Gateway nicht schreiben kann. */
    val workoutWritePermission: String? get() = null

    /** Schreibt Trainings als Krafttraining-Einheiten. */
    suspend fun writeWorkouts(records: List<WorkoutRecord>) {}

    /** Leserecht für Schritte; null, wenn der Gateway sie (noch) nicht liefert. */
    val stepsPermission: String? get() = null

    /** Schritte der letzten [days] Kalendertage (Ortszeit), ältester zuerst, der letzte Eintrag ist heute. */
    suspend fun readDailySteps(days: Int): List<Long> = emptyList()

    /** Bedeutet dieser Fehler, dass die Erlaubnis fehlt? */
    fun isDenied(e: Exception): Boolean = false
}
