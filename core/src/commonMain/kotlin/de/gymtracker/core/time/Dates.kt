package de.gymtracker.core.time

import de.gymtracker.core.i18n.AppLocale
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


/** Englische Datumstexte, gleiche Formate wie [GermanDate]. */
object EnglishDate {
    private val MONTHS = MonthNames(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val MONTHS_SHORT = MonthNames("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val DAYS = DayOfWeekNames("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    private val DAYS_SHORT = DayOfWeekNames("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** Mar 5, 2026 */
    val full = LocalDate.Format { monthName(MONTHS_SHORT); char(' '); day(Padding.NONE); chars(", "); year() }

    /** 03/05/26 */
    val compact = LocalDate.Format { monthNumber(); char('/'); day(); char('/'); yearTwoDigits(2000) }

    /** 03/05 */
    val dayMonth = LocalDate.Format { monthNumber(); char('/'); day() }

    /** 3/5 */
    val dayMonthShort = LocalDate.Format { monthNumber(Padding.NONE); char('/'); day(Padding.NONE) }

    /** 03/26 */
    val monthYear = LocalDate.Format { monthNumber(); char('/'); yearTwoDigits(2000) }

    /** Thu, Mar 5 */
    val weekdayShort = LocalDate.Format { dayOfWeek(DAYS_SHORT); chars(", "); monthName(MONTHS_SHORT); char(' '); day(Padding.NONE) }

    /** Thu, Mar 5, 2026 */
    val weekdayShortYear = LocalDate.Format {
        dayOfWeek(DAYS_SHORT); chars(", "); monthName(MONTHS_SHORT); char(' '); day(Padding.NONE); chars(", "); year()
    }

    /** Thursday, March 5 */
    val weekdayLong = LocalDate.Format { dayOfWeek(DAYS); chars(", "); monthName(MONTHS); char(' '); day(Padding.NONE) }

    /** March 5 */
    val dayMonthLong = LocalDate.Format { monthName(MONTHS); char(' '); day(Padding.NONE) }

    /** 07:05 (24 Stunden, wie auf Deutsch) */
    val time = LocalDateTime.Format { hour(); char(':'); minute() }

    /** Mar 5, 2026, 07:05 */
    val dateTime = LocalDateTime.Format { date(full); chars(", "); hour(); char(':'); minute() }

    fun monthName(month: Int): String = MONTHS.names[month - 1]
}

/** Datumstexte in der Sprache der App ([AppLocale]). Die Formate der beiden Sprachen stehen in [GermanDate] und [EnglishDate]. */
object LocalizedDate {
    private val en get() = AppLocale.isEnglish
    val full get() = if (en) EnglishDate.full else GermanDate.full
    val compact get() = if (en) EnglishDate.compact else GermanDate.compact
    val dayMonth get() = if (en) EnglishDate.dayMonth else GermanDate.dayMonth
    val dayMonthShort get() = if (en) EnglishDate.dayMonthShort else GermanDate.dayMonthShort
    val monthYear get() = if (en) EnglishDate.monthYear else GermanDate.monthYear
    val weekdayShort get() = if (en) EnglishDate.weekdayShort else GermanDate.weekdayShort
    val weekdayShortYear get() = if (en) EnglishDate.weekdayShortYear else GermanDate.weekdayShortYear
    val weekdayLong get() = if (en) EnglishDate.weekdayLong else GermanDate.weekdayLong
    val dayMonthLong get() = if (en) EnglishDate.dayMonthLong else GermanDate.dayMonthLong
    val time get() = if (en) EnglishDate.time else GermanDate.time
    val dateTime get() = if (en) EnglishDate.dateTime else GermanDate.dateTime
    fun monthName(month: Int): String = if (en) EnglishDate.monthName(month) else GermanDate.monthName(month)
}
