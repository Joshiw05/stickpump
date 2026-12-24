package de.gymtracker.data.health

import de.gymtracker.core.health.BodyMetricSample
import kotlin.concurrent.Volatile
import kotlinx.cinterop.ExperimentalForeignApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Instant
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.toNSDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSDate
import platform.Foundation.NSDateComponents
import platform.Foundation.NSError
import platform.Foundation.timeIntervalSince1970
import platform.HealthKit.HKAuthorizationRequestStatusUnnecessary
import platform.HealthKit.HKAuthorizationStatusSharingAuthorized
import platform.HealthKit.HKErrorAuthorizationDenied
import platform.HealthKit.HKErrorAuthorizationNotDetermined
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKMetadataKeySyncIdentifier
import platform.HealthKit.HKMetadataKeySyncVersion
import platform.HealthKit.HKMetadataKeyWasUserEntered
import platform.HealthKit.HKMetadataKeyWorkoutBrandName
import platform.HealthKit.HKMetricPrefixKilo
import platform.HealthKit.HKObjectQueryNoLimit
import platform.HealthKit.HKObjectType
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKQuantityTypeIdentifierBodyFatPercentage
import platform.HealthKit.HKQuantityTypeIdentifierBodyMass
import platform.HealthKit.HKQuantityTypeIdentifierLeanBodyMass
import platform.HealthKit.HKQuantityTypeIdentifierStepCount
import platform.HealthKit.HKQuery
import platform.HealthKit.HKQueryOptionStrictStartDate
import platform.HealthKit.HKSampleQuery
import platform.HealthKit.HKStatisticsCollectionQuery
import platform.HealthKit.HKStatisticsOptionCumulativeSum
import platform.HealthKit.HKUnit
import platform.HealthKit.HKWorkout
import platform.HealthKit.HKWorkoutActivityTypeTraditionalStrengthTraining
import platform.HealthKit.countUnit
import platform.HealthKit.gramUnitWithMetricPrefix
import platform.HealthKit.percentUnit
import platform.HealthKit.predicateForSamplesWithStartDate

private class HealthKitException(message: String, val denied: Boolean) : Exception(message)

/** Apple Health. iOS verrät nie, ob das Lesen erlaubt wurde: Nach der Nachfrage gilt es als erteilt, ohne Freigabe kommen nur keine Werte. */
internal object AppleHealthGateway : HealthGateway {
    private const val READ = "read"
    private const val HISTORY = "history"
    private const val WRITE = "write"
    private const val STEPS = "steps"

    private val store by lazy { HKHealthStore() }
    private val weight by lazy { checkNotNull(HKObjectType.quantityTypeForIdentifier(HKQuantityTypeIdentifierBodyMass)) }
    private val bodyFat by lazy { checkNotNull(HKObjectType.quantityTypeForIdentifier(HKQuantityTypeIdentifierBodyFatPercentage)) }
    private val leanMass by lazy { checkNotNull(HKObjectType.quantityTypeForIdentifier(HKQuantityTypeIdentifierLeanBodyMass)) }
    private val steps by lazy { checkNotNull(HKObjectType.quantityTypeForIdentifier(HKQuantityTypeIdentifierStepCount)) }
    private val workout by lazy { HKObjectType.workoutType() }

    /** Die Installation hat das Recht für HealthKit nicht (möglich, wenn ein Sideloading-Tool es beim Signieren entfernt). */
    @Volatile private var notEntitled = false

    override fun availability() =
        if (HKHealthStore.isHealthDataAvailable() && !notEntitled) HcAvailability.AVAILABLE else HcAvailability.UNAVAILABLE

    override val permissions = setOf(READ)

    /** Apple Health trennt den älteren Verlauf nicht ab, er ist mit dem Lesen immer dabei. */
    override val historyPermission = HISTORY
    override val workoutWritePermission = WRITE
    override val stepsPermission = STEPS
    override fun isDenied(e: Exception) = (e as? HealthKitException)?.denied == true

    /** Zeigt den Dialog von Apple Health und liefert danach die erteilten Berechtigungen. */
    suspend fun request(wanted: Set<String>): Set<String> {
        try {
            await<Unit> { done ->
                store.requestAuthorizationToShareTypes(if (WRITE in wanted) setOf(workout) else null, setOf(weight, bodyFat, leanMass) + (if (STEPS in wanted) setOf(steps) else emptySet())) { _, error -> done(Unit, error) }
            }
        } catch (e: HealthKitException) {
            notEntitled = true
            return emptySet()
        }
        return grantedPermissions()
    }

    override suspend fun grantedPermissions(): Set<String> = buildSet {
        val status = await<Long> { done ->
            store.getRequestStatusForAuthorizationToShareTypes(emptySet<Any>(), setOf(weight, bodyFat, leanMass)) { status, error -> done(status, error) }
        }
        if (status == HKAuthorizationRequestStatusUnnecessary) { add(READ); add(HISTORY) }
        // Wer Apple Health schon vor den Schritten verbunden hat, wird einmal nach den Schritten gefragt.
        val stepsStatus = await<Long> { done ->
            store.getRequestStatusForAuthorizationToShareTypes(emptySet<Any>(), setOf(steps)) { status, error -> done(status, error) }
        }
        if (stepsStatus == HKAuthorizationRequestStatusUnnecessary) add(STEPS)
        if (store.authorizationStatusForType(workout) == HKAuthorizationStatusSharingAuthorized) add(WRITE)
    }

    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> {
        val kg = HKUnit.gramUnitWithMetricPrefix(HKMetricPrefixKilo)
        return samples(weight, from, to).map { BodyMetricSample("w:${it.UUID.UUIDString}", it.timeMs, weightKg = it.quantity.doubleValueForUnit(kg)) } +
            // Apple Health speichert Anteile von 0 bis 1.
            samples(bodyFat, from, to).map { BodyMetricSample("bf:${it.UUID.UUIDString}", it.timeMs, bodyFatPercent = it.quantity.doubleValueForUnit(HKUnit.percentUnit()) * 100) } +
            // Knochenmasse, Körperwasser und Grundumsatz kennt Apple Health nicht als Messwert, nur die Magermasse.
            samples(leanMass, from, to).map { BodyMetricSample("lm:${it.UUID.UUIDString}", it.timeMs, leanMassKg = it.quantity.doubleValueForUnit(kg)) }
    }

    /** Tagessummen der letzten [days] Kalendertage (Ortszeit), ältester zuerst. HealthKit rechnet doppelte Quellen (Uhr und iPhone) heraus. */
    @OptIn(ExperimentalForeignApi::class)
    override suspend fun readDailySteps(days: Int): List<Long> {
        val calendar = NSCalendar.currentCalendar
        val first = calendar.dateByAddingUnit(NSCalendarUnitDay, value = -(days - 1).toLong(), toDate = calendar.startOfDayForDate(NSDate()), options = 0u)
            ?: return List(days) { 0L }
        val interval = NSDateComponents().apply { day = 1 }
        return await { done ->
            val query = HKStatisticsCollectionQuery(steps, null, HKStatisticsOptionCumulativeSum, first, interval)
            query.initialResultsHandler = { _, collection, error ->
                val out = MutableList(days) { 0L }
                collection?.enumerateStatisticsFromDate(first, NSDate()) { stats, _ ->
                    if (stats != null) {
                        val index = calendar.components(NSCalendarUnitDay, first, stats.startDate, 0u).day.toInt()
                        if (index in out.indices) out[index] = stats.sumQuantity()?.doubleValueForUnit(HKUnit.countUnit())?.toLong() ?: 0L
                    }
                }
                done(out, error)
            }
            store.executeQuery(query)
        }
    }

    /** Gleiche Kennung ersetzt den Eintrag, wenn die Version größer ist, sonst bleibt er unverändert. */
    override suspend fun writeWorkouts(records: List<WorkoutRecord>) {
        if (records.isEmpty()) return
        val workouts = records.map { r ->
            HKWorkout.workoutWithActivityType(
                HKWorkoutActivityTypeTraditionalStrengthTraining, startDate = r.start.toNSDate(), endDate = r.end.toNSDate(),
                workoutEvents = null, totalEnergyBurned = null, totalDistance = null,
                metadata = mapOf<Any?, Any?>(
                    HKMetadataKeySyncIdentifier to r.clientRecordId, HKMetadataKeySyncVersion to r.version,
                    HKMetadataKeyWasUserEntered to r.manualEntry, HKMetadataKeyWorkoutBrandName to r.title,
                ),
            )
        }
        await<Unit> { done -> store.saveObjects(workouts) { _, error -> done(Unit, error) } }
    }

    private val HKQuantitySample.timeMs get() = (startDate.timeIntervalSince1970 * 1000).toLong()

    private suspend fun samples(type: platform.HealthKit.HKSampleType, from: Instant, to: Instant): List<HKQuantitySample> = await { done ->
        val range = HKQuery.predicateForSamplesWithStartDate(from.toNSDate(), endDate = to.toNSDate(), options = HKQueryOptionStrictStartDate)
        store.executeQuery(
            HKSampleQuery(type, range, HKObjectQueryNoLimit, null) { _, found, error -> done(found.orEmpty().filterIsInstance<HKQuantitySample>(), error) },
        )
    }

    private suspend fun <T> await(start: (done: (T, NSError?) -> Unit) -> Unit): T = suspendCancellableCoroutine { cont ->
        start { value, error ->
            if (error == null) cont.resume(value)
            else cont.resumeWithException(
                HealthKitException(error.localizedDescription, denied = error.code == HKErrorAuthorizationDenied || error.code == HKErrorAuthorizationNotDetermined),
            )
        }
    }
}
