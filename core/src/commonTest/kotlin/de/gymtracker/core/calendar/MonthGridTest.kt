package de.gymtracker.core.calendar

import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth

class MonthGridTest {
    @Test fun `weeks start on monday and have seven days`() {
        for (m in 1..12) {
            val g = MonthGrid.of(YearMonth(2026, m))
            assertTrue(g.weeks.size in 4..6)
            g.weeks.forEach {
                assertEquals(7, it.size)
                assertEquals(DayOfWeek.MONDAY, it.first().date.dayOfWeek)
                assertEquals(DayOfWeek.SUNDAY, it.last().date.dayOfWeek)
            }
        }
    }

    @Test fun `december 2026 layout`() {
        val g = MonthGrid.of(YearMonth(2026, 12))
        // 1.12.2026 ist ein Dienstag
        assertEquals(LocalDate(2026, 11, 30), g.weeks.first().first().date)
        assertEquals(false, g.weeks.first().first().inMonth)
        assertEquals(true, g.weeks.first()[1].inMonth)
        assertEquals(LocalDate(2027, 1, 3), g.weeks.last().last().date)
        assertEquals(31, g.weeks.flatten().count { it.inMonth })
    }

    @Test fun `february 2027 has exactly four weeks`() {
        val g = MonthGrid.of(YearMonth(2027, 2))
        assertEquals(4, g.weeks.size)
        assertTrue(g.weeks.flatten().all { it.inMonth })
    }

    @Test fun `leap february counts 29 days`() {
        assertEquals(29, MonthGrid.of(YearMonth(2028, 2)).weeks.flatten().count { it.inMonth })
    }

    @Test fun `dayOf uses local zone across midnight`() {
        val zone = TimeZone.of("Europe/Berlin")
        val late = Instant.parse("2026-03-28T23:30:00Z") // 29.03. 00:30 MEZ
        assertEquals(LocalDate(2026, 3, 29), MonthGrid.dayOf(late, zone))
        // DST-Wechsel am 29.03.2026: 23 Stunden langer Tag, Zuordnung bleibt stabil
        assertEquals(LocalDate(2026, 3, 29), MonthGrid.dayOf(Instant.parse("2026-03-29T21:59:00Z"), zone))
        assertEquals(LocalDate(2026, 3, 30), MonthGrid.dayOf(Instant.parse("2026-03-29T22:00:00Z"), zone))
    }

    @Test fun `groupByDay groups`() {
        val zone = TimeZone.of("Europe/Berlin")
        val items = listOf("2026-12-01T08:00:00Z", "2026-12-01T17:00:00Z", "2026-12-02T08:00:00Z").map(Instant::parse)
        val m = MonthGrid.groupByDay(items, zone) { it }
        assertEquals(2, m[LocalDate(2026, 12, 1)]?.size)
        assertEquals(1, m[LocalDate(2026, 12, 2)]?.size)
    }
}
