package de.gymtracker.core.stats

import kotlin.test.assertEquals
import de.gymtracker.core.model.SetType
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.test.Test

class RecordsTest {
    private var nextId = 1L
    private fun set(
        weight: Double,
        reps: Int,
        day: Int = 1,
        rir: Int? = null,
        type: SetType = SetType.WORKING,
        key: Long = 1,
    ) = RecordSet(nextId++, key, Instant.parse("2026-01-01T10:00:00Z").plus((day * 86_400L).seconds), weight, reps, rir, type)

    private fun types(r: List<PersonalRecord>) = r.map { it.type }.toSet()

    @Test
    fun firstSetEverIsNoRecord() {
        assertEquals(emptyList(), Records.detect(emptyList(), set(100.0, 5)))
    }

    @Test
    fun heavierWeightBeatsWeightE1rmAndVolume() {
        val history = listOf(set(100.0, 5), set(100.0, 5))
        val r = Records.detect(history, set(105.0, 5, day = 2))
        assertEquals(setOf(RecordType.WEIGHT, RecordType.E1RM, RecordType.SET_VOLUME), types(r))
        val w = r.single { it.type == RecordType.WEIGHT }
        assertEquals(105.0, w.value)
        assertEquals(100.0, w.previous)
    }

    @Test
    fun moreRepsAtSameWeightIsRepRecord() {
        val r = Records.detect(listOf(set(80.0, 8), set(100.0, 3)), set(80.0, 10, day = 2))
        assertTrue(RecordType.REPS_AT_WEIGHT in types(r))
        assertEquals(10.0, r.single { it.type == RecordType.REPS_AT_WEIGHT }.value)
        assertEquals(8.0, r.single { it.type == RecordType.REPS_AT_WEIGHT }.previous)
        assertTrue(RecordType.WEIGHT !in types(r), "80 kg sind nicht schwerer als 100 kg")
    }

    @Test
    fun newWeightGivesNoRepRecordAndTieIsNoRecord() {
        val history = listOf(set(100.0, 5))
        assertTrue(RecordType.REPS_AT_WEIGHT !in types(Records.detect(history, set(90.0, 12))))
        assertEquals(emptyList(), Records.detect(history, set(100.0, 5)), "Gleichstand zählt nicht")
    }

    @Test
    fun warmupAndDropSetsDoNotCount() {
        val history = listOf(set(100.0, 5))
        assertEquals(emptyList(), Records.detect(history, set(120.0, 5, type = SetType.WARMUP)))
        assertEquals(emptyList(), Records.detect(history, set(120.0, 5, type = SetType.DROP)))
        // Ein schwerer Drop-Satz in der Historie setzt auch keinen Bestwert.
        val withDrop = history + set(150.0, 5, type = SetType.DROP)
        assertTrue(RecordType.WEIGHT in types(Records.detect(withDrop, set(110.0, 5))))
    }

    @Test
    fun e1rmUsesRirAndIgnoresHighRepSets() {
        val history = listOf(set(100.0, 5, rir = 0)) // e1RM 116,7
        val r = Records.detect(history, set(100.0, 5, rir = 3)) // e1RM 126,7, sonst gleich
        assertEquals(setOf(RecordType.E1RM), types(r))
        val high = Records.detect(history, set(60.0, 15))
        assertTrue(RecordType.E1RM !in types(high), "über 12 Wdh. keine 1RM-Schätzung")
    }

    @Test
    fun bodyweightRepsCountButNoWeightOrVolume() {
        val r = Records.detect(listOf(set(0.0, 8)), set(0.0, 10))
        assertEquals(setOf(RecordType.REPS_AT_WEIGHT), types(r))
    }

    @Test
    fun otherExercisesAreIgnored() {
        assertEquals(emptyList(), Records.detect(listOf(set(50.0, 5, key = 2)), set(100.0, 5, key = 1)))
    }

    @Test
    fun feedIsNewestFirstAndPerExercise() {
        val sets = listOf(
            set(100.0, 5, day = 1),
            set(60.0, 8, day = 1, key = 2),
            set(102.5, 5, day = 2),
            set(60.0, 10, day = 3, key = 2),
            set(100.0, 5, day = 4),
        )
        val feed = Records.feed(sets)
        assertTrue(feed.zipWithNext().all { (a, b) -> a.time >= b.time }, "neueste zuerst")
        assertEquals(setOf(2L), feed.filter { it.time == sets[3].time }.map { it.key }.toSet())
        assertEquals(sets[3].id, feed.first().setId)
        assertTrue(feed.none { it.setId == sets[4].id }, "kein Rekord bei Rückschritt")
        assertEquals(setOf(RecordType.WEIGHT, RecordType.E1RM, RecordType.SET_VOLUME), Records.bySet(feed)[sets[2].id])
    }

    @Test
    fun sameSessionSetsBuildOnEachOther() {
        val a = set(100.0, 5, day = 2)
        val b = set(102.5, 5, day = 2)
        val c = set(102.5, 4, day = 2)
        val feed = Records.feed(listOf(set(95.0, 5), a, b, c))
        val bySet = Records.bySet(feed)
        assertTrue(RecordType.WEIGHT in bySet[a.id].orEmpty())
        assertTrue(RecordType.WEIGHT in bySet[b.id].orEmpty())
        assertEquals(null, bySet[c.id])
    }
}
