package de.gymtracker.core.time

import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import de.gymtracker.core.time.isoWeek
import de.gymtracker.core.time.monday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.format

class DatesTest {
    @Test fun mondayOfWeek() {
        assertEquals(LocalDate(2026, 12, 14), LocalDate(2026, 12, 14).monday())
        assertEquals(LocalDate(2026, 12, 14), LocalDate(2026, 12, 20).monday())
        assertEquals(LocalDate(2026, 12, 28), LocalDate(2027, 1, 3).monday())
    }

    @Test fun isoWeekAtYearBoundaries() {
        assertEquals(2020 to 53, LocalDate(2021, 1, 3).isoWeek())
        assertEquals(2021 to 1, LocalDate(2021, 1, 4).isoWeek())
        assertEquals(2026 to 53, LocalDate(2027, 1, 1).isoWeek())
        assertEquals(2025 to 1, LocalDate(2024, 12, 30).isoWeek())
    }

    @Test fun germanTexts() {
        val d = LocalDate(2026, 3, 5)
        assertEquals("05.03.2026", d.format(GermanDate.full))
        assertEquals("05.03.26", d.format(GermanDate.compact))
        assertEquals("05.03.", d.format(GermanDate.dayMonth))
        assertEquals("5.3.", d.format(GermanDate.dayMonthShort))
        assertEquals("03/26", d.format(GermanDate.monthYear))
        assertEquals("Do. 5. März", d.format(GermanDate.weekdayShort))
        assertEquals("Do., 5. März 2026", d.format(GermanDate.weekdayShortYear))
        assertEquals("Donnerstag, 5. März", d.format(GermanDate.weekdayLong))
        assertEquals("5. März", d.format(GermanDate.dayMonthLong))
        assertEquals("März", GermanDate.monthName(3))
        assertEquals("07:05", LocalDateTime(2026, 3, 5, 7, 5).format(GermanDate.time))
        assertEquals("05.03.2026, 07:05", LocalDateTime(2026, 3, 5, 7, 5).format(GermanDate.dateTime))
    }

    @Test fun englishTextsFollowTheAppLanguage() {
        val d = LocalDate(2026, 3, 5)
        AppLocale.language = AppLanguage.EN
        try {
            assertEquals("Mar 5, 2026", d.format(LocalizedDate.full))
            assertEquals("Thu, Mar 5", d.format(LocalizedDate.weekdayShort))
            assertEquals("Thursday, March 5", d.format(LocalizedDate.weekdayLong))
            assertEquals("March", LocalizedDate.monthName(3))
            assertEquals("Mar 5, 2026, 07:05", LocalDateTime(2026, 3, 5, 7, 5).format(LocalizedDate.dateTime))
        } finally {
            AppLocale.language = AppLanguage.DE
        }
        assertEquals("05.03.2026", d.format(LocalizedDate.full))
    }
}
