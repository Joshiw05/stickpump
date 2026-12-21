package de.gymtracker.core.stats

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeightComparisonTest {

    @Test
    fun zeroTonnageGivesNoComparison() {
        assertNull(WeightComparisons.pick(0.0, Random(1)))
    }

    @Test
    fun countStaysInReadableRange() {
        repeat(200) { seed ->
            val c = WeightComparisons.pick(8_000.0, Random(seed))!!
            assertTrue(c.count in 2L..50_000L, "count ${c.count} für ${c.item.singular}")
        }
    }

    @Test
    fun avoidsLastShownItem() {
        val first = WeightComparisons.pick(8_000.0, Random(1))!!
        repeat(100) { seed ->
            val next = WeightComparisons.pick(8_000.0, Random(seed), avoidIndex = first.index)!!
            assertNotEquals(first.index, next.index)
        }
    }

    @Test
    fun differentSeedsGiveVariety() {
        val indices = (0 until 100).map { WeightComparisons.pick(8_000.0, Random(it))!!.index }.toSet()
        assertTrue(indices.size >= 4)
    }

    @Test
    fun tinyWeightStillGivesComparison() {
        val c = WeightComparisons.pick(0.05, Random(1))!!
        assertTrue(c.count >= 1)
    }

    @Test
    fun textUsesThousandsSeparatorAndPlural() {
        val c = WeightComparison(10_000, ComparisonItem("Döner", "Döner", 0.45, "gehoben"), 0)
        assertEquals("10.000 Döner gehoben", c.text)
        val one = WeightComparison(1, ComparisonItem("Elefant", "Elefanten", 5000.0, "bewegt"), 0)
        assertEquals("1 Elefant bewegt", one.text)
        assertEquals("Das ist, als hättest du 10.000 Döner gehoben.", c.sentence)
    }
}
