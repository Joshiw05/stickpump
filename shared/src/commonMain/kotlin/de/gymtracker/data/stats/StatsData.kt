package de.gymtracker.data.stats

import de.gymtracker.core.i18n.tr
import de.gymtracker.data.KeyValueStore
import de.gymtracker.data.array
import de.gymtracker.data.arrayOrNull
import de.gymtracker.data.double
import de.gymtracker.data.obj
import de.gymtracker.data.objects
import de.gymtracker.data.parseJson
import de.gymtracker.data.string
import de.gymtracker.data.strings
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.nutrition.ActivityLevel
import de.gymtracker.core.nutrition.EnergyNeeds
import de.gymtracker.core.nutrition.EnergyProfile
import de.gymtracker.core.stats.LiftGroup
import de.gymtracker.core.stats.Sex
import de.gymtracker.core.stats.StrengthStandard
import de.gymtracker.core.stats.StrengthStandards
import de.gymtracker.core.time.today
import kotlin.time.Clock

/** Liest `assets/strength_standards.json`. Fehlerhafte Dateien werden mit klarer Meldung abgelehnt. */
object StrengthStandardsParser {
    fun parse(json: String): StrengthStandards {
        try {
            val root = parseJson(json).jsonObject
            val names = root.array("levels").strings()
            val female = root.obj("female").let { f -> LiftGroup.entries.associateWith { f.double(it.name) } }
            val standards = root.array("standards").objects().map { o ->
                StrengthStandard(
                    key = o.string("id"),
                    group = LiftGroup.valueOf(o.string("group")),
                    muscles = o.array("muscles").strings().map(Muscle::valueOf),
                    thresholds = o.array("thresholds").map { it.jsonPrimitive.content.toDouble() },
                    secondary = o.arrayOrNull("secondary")?.strings()?.map(Muscle::valueOf).orEmpty(),
                )
            }
            require(standards.map { it.key }.toSet().size == standards.size) { "Doppelte Übungs-ID in den Stärkestandards" }
            return StrengthStandards(names, female, standards)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Stärkestandards ungültig: ${e.message}", e)
        }
    }
}

/** Fläche der Körperkarte mit ihren SVG-Pfaden (Koordinaten der ViewBox). */
class BodyPart(val slug: String, val paths: List<String>)

class BodyMapSide(val viewBox: List<Float>, val parts: List<BodyPart>) {
    val minX get() = viewBox[0]
    val minY get() = viewBox[1]
    val width get() = viewBox[2]
    val height get() = viewBox[3]
}

class BodyMapData(val front: BodyMapSide, val back: BodyMapSide) {
    companion object {
        fun parse(json: String): BodyMapData {
            val root = parseJson(json).jsonObject
            fun side(key: String): BodyMapSide {
                val o = root.obj(key)
                val vb = o.string("viewBox").trim().split(Regex("\\s+")).map { it.toFloat() }
                require(vb.size == 4 && vb[2] > 0 && vb[3] > 0) { "viewBox ungültig: ${o.string("viewBox")}" }
                return BodyMapSide(vb, o.array("parts").objects().map { BodyPart(it.string("slug"), it.array("paths").strings()) })
            }
            return BodyMapData(side("front"), side("back"))
        }
    }
}

/** Körpergewicht und Referenz für die Levels (lokal gespeichert). */
class ProfileStore(private val prefs: KeyValueStore) {

    var bodyWeightKg: Double
        get() = prefs.getFloat(KEY_WEIGHT, DEFAULT_WEIGHT.toFloat()).toDouble()
        set(value) {
            require(value in MIN_WEIGHT..MAX_WEIGHT) { tr("Körpergewicht außerhalb von $MIN_WEIGHT–$MAX_WEIGHT kg", "Body weight outside $MIN_WEIGHT–$MAX_WEIGHT kg") }
            // Manuelle Eingabe: merkt sich Zeitpunkt und Quelle, damit eine ältere Health-Connect-Messung sie nicht überschreibt.
            prefs.edit {
                putFloat(KEY_WEIGHT, value.toFloat())
                putString(KEY_SOURCE, SOURCE_MANUAL)
                putLong(KEY_AT, Clock.System.now().toEpochMilliseconds())
            }
        }

    /** Zeitpunkt des gespeicherten Gewichts (Eingabe bzw. Messung), 0 = unbekannt. */
    val weightAtMs: Long get() = prefs.getLong(KEY_AT, 0L)

    /** Kommt das Gewicht aus Health Connect (sonst manuell eingegeben)? */
    val weightFromHealth: Boolean get() = prefs.getString(KEY_SOURCE, SOURCE_MANUAL) == SOURCE_HEALTH

    /** Übernimmt ein Health-Connect-Gewicht samt Messzeit, ohne es als manuelle Eingabe zu zählen. */
    fun setWeightFromHealth(kg: Double, measuredAtMs: Long) {
        if (kg !in MIN_WEIGHT..MAX_WEIGHT) return
        prefs.edit {
            putFloat(KEY_WEIGHT, kg.toFloat())
            putString(KEY_SOURCE, SOURCE_HEALTH)
            putLong(KEY_AT, measuredAtMs)
        }
    }

    var sex: Sex
        get() = runCatching { Sex.valueOf(prefs.getString(KEY_SEX, null) ?: Sex.MALE.name) }.getOrDefault(Sex.MALE)
        set(value) = prefs.edit { putString(KEY_SEX, value.name) }

    /** Körpergröße für den Kalorienbedarf, null = noch nicht eingerichtet. */
    var heightCm: Double?
        get() = prefs.getFloat(KEY_HEIGHT, 0f).toDouble().takeIf { it in EnergyProfile.HEIGHT_RANGE_CM }
        set(value) {
            require(value != null && value in EnergyProfile.HEIGHT_RANGE_CM) { tr("Größe außerhalb von ${EnergyProfile.HEIGHT_RANGE_CM} cm", "Height outside ${EnergyProfile.HEIGHT_RANGE_CM} cm") }
            prefs.edit { putFloat(KEY_HEIGHT, value.toFloat()) }
        }

    var birthYear: Int?
        get() = prefs.getInt(KEY_BIRTH_YEAR, 0).takeIf { it > 0 }
        set(value) {
            require(value != null && today().year - value in EnergyProfile.AGE_RANGE) { tr("Alter außerhalb von ${EnergyProfile.AGE_RANGE}", "Age outside ${EnergyProfile.AGE_RANGE}") }
            prefs.edit { putInt(KEY_BIRTH_YEAR, value) }
        }

    var activity: ActivityLevel
        get() = ActivityLevel.entries.firstOrNull { it.name == prefs.getString(KEY_ACTIVITY, null) } ?: ActivityLevel.MODERATE
        set(value) = prefs.edit { putString(KEY_ACTIVITY, value.name) }

    /** Krafttrainings pro Woche für den Kalorienbedarf. Null = nie gefragt (bis 4.0.0 steckte das Training in [activity]). */
    var trainingsPerWeek: Int?
        get() = prefs.getInt(KEY_TRAININGS, -1).takeIf { it in EnergyNeeds.TRAININGS_PER_WEEK }
        set(value) {
            require(value != null && value in EnergyNeeds.TRAININGS_PER_WEEK) { tr("Trainings pro Woche außerhalb von ${EnergyNeeds.TRAININGS_PER_WEEK}", "Workouts per week outside ${EnergyNeeds.TRAININGS_PER_WEEK}") }
            prefs.edit { putInt(KEY_TRAININGS, value) }
        }

    companion object {
        const val PREFS = "profile"
        const val DEFAULT_WEIGHT = 80.0
        const val MIN_WEIGHT = 30.0
        const val MAX_WEIGHT = 300.0
        private const val KEY_WEIGHT = "bodyWeightKg"
        private const val KEY_SEX = "sex"
        private const val KEY_HEIGHT = "heightCm"
        private const val KEY_BIRTH_YEAR = "birthYear"
        private const val KEY_ACTIVITY = "activity"
        private const val KEY_TRAININGS = "trainingsPerWeek"
        private const val KEY_SOURCE = "weightSource"
        private const val KEY_AT = "weightAtMs"
        private const val SOURCE_MANUAL = "MANUAL"
        private const val SOURCE_HEALTH = "HEALTH_CONNECT"
    }
}
