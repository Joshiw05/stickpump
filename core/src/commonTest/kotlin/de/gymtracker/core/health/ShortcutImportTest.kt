package de.gymtracker.core.health

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class ShortcutImportTest {
    private fun day(d: Int) = LocalDate(2026, 12, d).toEpochDays().toLong()

    @Test
    fun readsStepsAndWeight() {
        val data = ShortcutImport.parse("#Schritte\n2026-12-29T00:00:00+01:00\n2026-12-30T00:00:00+01:00\n8.432\n12 001\n#Gewicht\n30.12.2026, 07:10\n82,4 kg")!!
        assertEquals(mapOf(day(29) to 8432L, day(30) to 12001L), data.steps)
        assertEquals(mapOf(day(30) to 82.4), data.weights)
    }

    @Test
    fun sumsUngroupedStepsAndKeepsFirstWeightPerDay() {
        val data = ShortcutImport.parse("#steps\r\n2026-12-30\r\n2026-12-30\r\n100\r\n250,6\r\n#weight\r\n2026-12-30\r\n2026-12-30\r\n81.9\r\n83.0")!!
        assertEquals(mapOf(day(30) to 351L), data.steps)
        assertEquals(mapOf(day(30) to 81.9), data.weights)
    }

    @Test
    fun readsOptionalBodyComposition() {
        val data = ShortcutImport.parse("#Gewicht\n#Körperfett\n2026-12-30\n2026-12-29\n17 %\n0,18\n#Magermasse\n2026-12-30\n65,2 kg")!!
        assertEquals(mapOf(day(30) to 17.0, day(29) to 18.0), data.bodyFat)
        assertEquals(mapOf(day(30) to 65.2), data.leanMass)
    }

    @Test
    fun convertsPounds() {
        assertEquals(81.65, ShortcutImport.parse("#Gewicht\n2026-12-30\n180 lb")!!.weights.getValue(day(30)), 0.01)
    }

    @Test
    fun rejectsForeignTextAndUnevenBlocks() {
        assertNull(ShortcutImport.parse(""))
        assertNull(ShortcutImport.parse("Einkauf: 2 Eier\n30.12.2026"))
        assertNull(ShortcutImport.parse("#Schritte\n2026-12-30\n2026-12-29\n500"))
        assertNull(ShortcutImport.parse("#Schritte\n31.02.2026\n500"))
    }

    @Test
    fun dailyStepsEndToday() {
        val data = ShortcutData(mapOf(day(28) to 5L, day(30) to 7L), emptyMap())
        assertEquals(listOf(5L, 0L, 7L), data.dailySteps(today = day(30), days = 3))
        assertEquals(emptyList(), ShortcutData(emptyMap(), emptyMap()).dailySteps(day(30), 3))
    }
}
