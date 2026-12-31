package de.gymtracker.core.nutrition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PackageSplitTest {
    @Test
    fun piece_is_package_divided_by_count() {
        assertEquals(12.5, PackageSplit.pieceGrams(200.0, 16))
    }

    @Test
    fun rejects_missing_or_impossible_input() {
        assertNull(PackageSplit.pieceGrams(null, 4))
        assertNull(PackageSplit.pieceGrams(200.0, null))
        assertNull(PackageSplit.pieceGrams(200.0, 0))
        assertNull(PackageSplit.pieceGrams(0.0, 4))
        assertNull(PackageSplit.pieceGrams(9000.0, 4))
    }
}
