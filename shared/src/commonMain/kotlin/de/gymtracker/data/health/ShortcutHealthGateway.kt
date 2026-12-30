package de.gymtracker.data.health

import de.gymtracker.core.health.BodyMetricSample
import de.gymtracker.core.health.ShortcutImport
import de.gymtracker.core.time.today
import de.gymtracker.data.KeyValueStore
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

/**
 * Web-App: Apple Health ist nur über einen Kurzbefehl erreichbar. Der zuletzt eingelesene Text liegt in den
 * Einstellungen und wird wie ein Gesundheitsdienst gelesen.
 */
class ShortcutHealthGateway(private val prefs: KeyValueStore) : HealthGateway {
    private fun data() = prefs.getString(KEY, null)?.let(ShortcutImport::parse)

    /** Schon einmal etwas eingelesen? */
    val configured: Boolean get() = data() != null

    /** Hinweis im Dashboard weggetippt. */
    var hintDismissed: Boolean
        get() = prefs.getBoolean("hintDismissed", false)
        set(v) { prefs.edit { putBoolean("hintDismissed", v) } }

    /** Übernimmt [text] aus der Zwischenablage. False, wenn er nicht vom Kurzbefehl stammt. */
    fun store(text: String): Boolean {
        if (ShortcutImport.parse(text) == null) return false
        prefs.edit { putString(KEY, text) }
        return true
    }

    override fun availability() = HcAvailability.AVAILABLE
    override val permissions = setOf("shortcut.weight")
    override val stepsPermission = "shortcut.steps"
    override suspend fun grantedPermissions(): Set<String> = if (data() == null) emptySet() else permissions + stepsPermission

    override suspend fun read(from: Instant, to: Instant): List<BodyMetricSample> {
        val zone = TimeZone.currentSystemDefault()
        val data = data() ?: return emptyList()
        // Der Kurzbefehl nennt nur den Tag. Alles auf einmal: gleiche Kennung ersetzt den alten Eintrag.
        return (data.weights.keys + data.bodyFat.keys + data.leanMass.keys).map { day ->
            val noon = LocalDate.fromEpochDays(day.toInt()).atTime(LocalTime(12, 0)).toInstant(zone)
            BodyMetricSample(
                "shortcut-$day", minOf(noon, Clock.System.now()).toEpochMilliseconds(),
                weightKg = data.weights[day], bodyFatPercent = data.bodyFat[day], leanMassKg = data.leanMass[day],
            )
        }
    }

    override suspend fun readDailySteps(days: Int): List<Long> = data()?.dailySteps(today().toEpochDays().toLong(), days).orEmpty()

    private companion object { const val KEY = "text" }
}
