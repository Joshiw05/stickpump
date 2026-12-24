package de.gymtracker.core.workout

import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.i18n.groupedThousands
import de.gymtracker.core.model.SetType
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Minimale Sicht auf einen Satz für Berechnungen. */
data class SetLite(
    val setType: SetType,
    val weightKg: Double,
    val reps: Int,
    val isCompleted: Boolean,
)

object WorkoutMath {

    /** Volumen-Tonnage (kg × Wdh.) aller abgeschlossenen Arbeits- und Drop-Sätze. Warm-ups zählen nicht. */
    fun tonnageKg(sets: List<SetLite>): Double =
        sets.filter { it.isCompleted && it.setType != SetType.WARMUP }.sumOf { it.weightKg * it.reps }

    /** Anzahl abgeschlossener Arbeitssätze (Drop-Sätze und Warm-ups zählen nicht für das Satzvolumen). */
    fun workingSetCount(sets: List<SetLite>): Int =
        sets.count { it.isCompleted && it.setType == SetType.WORKING }

    /** Geschätztes 1RM nach Epley. Bei 1 Wdh. entspricht es dem Gewicht. Null bei ungültigen Werten. */
    fun epley1Rm(weightKg: Double, reps: Int): Double? {
        if (weightKg <= 0.0 || reps <= 0) return null
        return if (reps == 1) weightKg else weightKg * (1.0 + reps / 30.0)
    }
}

/** Parsen und Anzeigen von Gewichts- und Zahleneingaben (deutsche Tastatur mit Komma). */
object NumberInput {

    /** Akzeptiert "80", "80.5" und "80,5". Gibt null bei leerer, ungültiger oder negativer Eingabe zurück. */
    fun parseWeight(text: String): Double? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return v.takeIf { it >= 0.0 && it.isFinite() }
    }

    fun parseReps(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 0 }

    /** 80.0 wird "80", 82.5 wird "82.5". Eine Nachkommastelle reicht für Scheibenschritte (1.25 wird "1.25"). */
    fun formatWeight(kg: Double): String {
        val rounded = (kg * 100).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }

    /** Feste Zahl an Nachkommastellen mit Komma, kaufmännisch gerundet: 2.25 mit einer Stelle wird "2,3". */
    fun formatDecimals(value: Double, digits: Int): String {
        var factor = 1L
        repeat(digits) { factor *= 10 }
        val scaled = floor(abs(value) * factor + 0.5).toLong()
        val fraction = if (digits == 0) "" else (if (AppLocale.isEnglish) "." else ",") + (scaled % factor).toString().padStart(digits, '0')
        return (if (value < 0) "-" else "") + scaled / factor + fraction
    }

    /** Ganze Zahl mit Tausenderpunkten: 2840 wird "2.840". */
    fun formatGrouped(value: Int): String =
        value.groupedThousands()
}

object TimeFormat {
    /** "m:ss" oder "h:mm:ss". */
    fun duration(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        fun two(v: Long) = v.toString().padStart(2, '0')
        return if (h > 0) "$h:${two(m)}:${two(sec)}" else "$m:${two(sec)}"
    }
}

/** Pausentimer als unveränderlicher Zustand. Die UI übergibt die aktuelle Zeit. */
data class RestTimerState(val totalSeconds: Int, val endAtMs: Long) {

    fun remainingMs(nowMs: Long): Long = (endAtMs - nowMs).coerceAtLeast(0)

    fun remainingSeconds(nowMs: Long): Int = ((remainingMs(nowMs) + 999) / 1000).toInt()

    fun isFinished(nowMs: Long): Boolean = nowMs >= endAtMs

    /** Fortschritt 0..1 (1 = abgelaufen). */
    fun progress(nowMs: Long): Float =
        if (totalSeconds <= 0) 1f else (1f - remainingMs(nowMs) / (totalSeconds * 1000f)).coerceIn(0f, 1f)

    /** Verlängert oder verkürzt die Pause. Die Restzeit wird nie negativ. */
    fun adjust(deltaSeconds: Int, nowMs: Long): RestTimerState {
        val newEnd = (endAtMs + deltaSeconds * 1000L).coerceAtLeast(nowMs)
        val newTotal = (totalSeconds + deltaSeconds).coerceAtLeast(1)
        return RestTimerState(newTotal, newEnd)
    }

    companion object {
        fun start(seconds: Int, nowMs: Long) = RestTimerState(seconds.coerceAtLeast(1), nowMs + seconds.coerceAtLeast(1) * 1000L)
    }
}
