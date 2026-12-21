package de.gymtracker.core.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

fun today(zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate = Clock.System.now().toLocalDateTime(zone).date

fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)

/** Montag der Woche, in der dieser Tag liegt. */
fun LocalDate.monday(): LocalDate = minusDays(dayOfWeek.isoDayNumber - DayOfWeek.MONDAY.isoDayNumber)

/** Kalenderwoche nach ISO 8601 mit dem Jahr, zu dem sie gehört: Es zählt das Jahr des Donnerstags. */
fun LocalDate.isoWeek(): Pair<Int, Int> {
    val thursday = monday().plusDays(3)
    return thursday.year to (thursday.dayOfYear - 1) / 7 + 1
}

/** Deutsche Datumstexte. kotlinx-datetime kennt keine Sprachen, deshalb stehen die Namen hier. */
object GermanDate {
    private val MONTHS = MonthNames(
        "Januar", "Februar", "März", "April", "Mai", "Juni",
        "Juli", "August", "September", "Oktober", "November", "Dezember",
    )
    private val MONTHS_SHORT = MonthNames(
        "Jan.", "Feb.", "März", "Apr.", "Mai", "Juni", "Juli", "Aug.", "Sept.", "Okt.", "Nov.", "Dez.",
    )
    private val DAYS = DayOfWeekNames("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    private val DAYS_SHORT = DayOfWeekNames("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So.")

    /** 05.03.2026 */
    val full = LocalDate.Format { day(); char('.'); monthNumber(); char('.'); year() }

    /** 05.03.26 */
    val compact = LocalDate.Format { day(); char('.'); monthNumber(); char('.'); yearTwoDigits(2000) }

    /** 05.03. */
    val dayMonth = LocalDate.Format { day(); char('.'); monthNumber(); char('.') }

    /** 5.3. */
    val dayMonthShort = LocalDate.Format { day(Padding.NONE); char('.'); monthNumber(Padding.NONE); char('.') }

    /** 03/26 */
    val monthYear = LocalDate.Format { monthNumber(); char('/'); yearTwoDigits(2000) }

    /** Do. 5. März */
    val weekdayShort = LocalDate.Format { dayOfWeek(DAYS_SHORT); char(' '); day(Padding.NONE); chars(". "); monthName(MONTHS_SHORT) }

    /** Do., 5. März 2026 */
    val weekdayShortYear = LocalDate.Format {
        dayOfWeek(DAYS_SHORT); chars(", "); day(Padding.NONE); chars(". "); monthName(MONTHS_SHORT); char(' '); year()
    }

    /** Donnerstag, 5. März */
    val weekdayLong = LocalDate.Format { dayOfWeek(DAYS); chars(", "); day(Padding.NONE); chars(". "); monthName(MONTHS) }

    /** 5. März */
    val dayMonthLong = LocalDate.Format { day(Padding.NONE); chars(". "); monthName(MONTHS) }

    /** 07:05 */
    val time = LocalDateTime.Format { hour(); char(':'); minute() }

    /** 05.03.2026, 07:05 */
    val dateTime = LocalDateTime.Format { date(full); chars(", "); hour(); char(':'); minute() }

    fun monthName(month: Int): String = MONTHS.names[month - 1]
}
