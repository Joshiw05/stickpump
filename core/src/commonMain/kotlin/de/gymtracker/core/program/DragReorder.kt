package de.gymtracker.core.program

/** Zielplatz einer gezogenen Zeile: ein Nachbar ist überholt, sobald mehr als seine halbe Höhe überquert ist. */
fun dropIndex(heights: List<Int>, from: Int, lift: Float): Int {
    val step = if (lift < 0) -1 else 1
    var to = from
    var passed = 0
    while (to + step in heights.indices && lift * step > passed + heights[to + step] / 2f) {
        to += step
        passed += heights[to]
    }
    return to
}
