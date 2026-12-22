package de.gymtracker.core.stats

import de.gymtracker.core.model.BodyRegion
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.stats.SessionStat
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test

class StatsTest {
    private val berlin = TimeZone.of("Europe/Berlin")

    @Test
    fun epleyWithRirAndLimits() {
        assertEquals(100.0 * (1 + 5 / 30.0), OneRepMax.estimate(100.0, 5, null)!!, 1e-9)
        assertEquals(100.0 * (1 + 7 / 30.0), OneRepMax.estimate(100.0, 5, 2)!!, 1e-9)
        assertEquals(100.0 * (1 + 9 / 30.0), OneRepMax.estimate(100.0, 5, 6)!!, 1e-9, "RIR zählt höchstens mit 4")
        assertEquals(140.0, OneRepMax.estimate(140.0, 1, 0))
        assertNull(OneRepMax.estimate(100.0, 13, 0), "zu viele Wiederholungen")
        assertNull(OneRepMax.estimate(0.0, 5, 0))
        assertNull(OneRepMax.estimate(100.0, 0, 0))
    }

    @Test
    fun weeksStartOnMondayInLocalTimeAcrossDst() {
        // Mittwoch 2026-10-28; die Umstellung auf Winterzeit war Sonntag 25.10. und liegt in der Vorwoche
        val wed = Instant.parse("2026-10-28T10:00:00Z")
        val start = WeekMath.weekStart(wed, berlin)
        assertEquals("2026-10-25T23:00:00Z", start.toString(), "Mo 26.10. 00:00 MEZ")
        val next = WeekMath.nextWeek(start, berlin)
        assertEquals("2026-11-01T23:00:00Z", next.toString(), "Mo 02.11. 00:00 MEZ")
        assertEquals(start, WeekMath.weekStart(start, berlin), "Montag 00:00 gehört zur eigenen Woche")
        assertEquals(WeekMath.weekStartAgo(wed, berlin, 1), WeekMath.weekStart(start.minus(1.seconds), berlin))
        // Woche mit Zeitumstellung dauert 7 Tage + 1 h
        val before = WeekMath.weekStartAgo(wed, berlin, 1)
        assertEquals(7 * 24 * 3600L + 3600, (start - before).inWholeSeconds)
    }

    @Test
    fun regionsSumMusclesAndDropEmpty() {
        val r = VolumeMath.byRegion(mapOf(Muscle.BICEPS to 8.0, Muscle.TRICEPS to 5.5, Muscle.CHEST to 10.0, Muscle.ABS to 0.0))
        assertEquals(mapOf(BodyRegion.ARMS to 13.5, BodyRegion.CHEST to 10.0), r)
    }

    @Test
    fun landmarkZones() {
        val l = VolumeLandmarks(6.0, 10.0, 16.0, 22.0)
        assertEquals(VolumeZone.NONE, l.zone(0.0))
        assertEquals(VolumeZone.BELOW_MAINTENANCE, l.zone(3.0))
        assertEquals(VolumeZone.MAINTENANCE, l.zone(8.0))
        assertEquals(VolumeZone.PRODUCTIVE, l.zone(10.0))
        assertEquals(VolumeZone.PRODUCTIVE, l.zone(16.0))
        assertEquals(VolumeZone.HIGH, l.zone(20.0))
        assertEquals(VolumeZone.OVER, l.zone(22.5))
        assertFailsWith<IllegalArgumentException> { VolumeLandmarks(10.0, 5.0, 16.0, 22.0) }
        Muscle.entries.forEach { VolumeLandmarks.defaults(it) }
    }

    private val standards = StrengthStandards(
        levelNames = listOf("A", "B", "C"),
        femaleFactor = mapOf(LiftGroup.UPPER to 0.5, LiftGroup.LOWER to 0.8),
        standards = listOf(
            StrengthStandard("bench", LiftGroup.UPPER, listOf(Muscle.CHEST), listOf(0.5, 1.0, 1.5)),
            StrengthStandard("squat", LiftGroup.LOWER, listOf(Muscle.QUADS, Muscle.GLUTES), listOf(1.0, 1.5, 2.0)),
            StrengthStandard("incline", LiftGroup.UPPER, listOf(Muscle.CHEST), listOf(0.4, 0.8, 1.2)),
        ),
    )

    @Test
    fun levelAndProgressBetweenThresholds() {
        val st = standards.byKey.getValue("bench")
        val below = StrengthLevels.level(st, 20.0, 80.0, Sex.MALE, standards) // Schwellen 40/80/120
        assertEquals(0, below.level); assertEquals(0.5f, below.progress, 1e-6f); assertEquals(40.0, below.nextKg)
        val mid = StrengthLevels.level(st, 100.0, 80.0, Sex.MALE, standards)
        assertEquals(2, mid.level); assertEquals(0.5f, mid.progress, 1e-6f); assertEquals(120.0, mid.nextKg); assertEquals(80.0, mid.currentKg)
        assertEquals(2.5, mid.score, 1e-6)
        val top = StrengthLevels.level(st, 130.0, 80.0, Sex.MALE, standards)
        assertEquals(3, top.level); assertEquals(1f, top.progress); assertNull(top.nextKg)
        val exact = StrengthLevels.level(st, 80.0, 80.0, Sex.MALE, standards)
        assertEquals(2, exact.level, "Schwelle genau erreicht zählt")
    }

    @Test
    fun femaleFactorScalesThresholds() {
        val st = standards.byKey.getValue("bench")
        val r = StrengthLevels.level(st, 40.0, 80.0, Sex.FEMALE, standards) // Schwellen 20/40/60
        assertEquals(2, r.level)
        assertEquals(60.0, r.nextKg)
    }

    @Test
    fun bestE1rmIgnoresUnusableSets() {
        val t = Instant.parse("2026-01-01T00:00:00Z")
        val best = StrengthLevels.bestE1rm(
            listOf(
                SetRecord("bench", t, 100.0, 5, null),
                SetRecord("bench", t, 90.0, 8, 1),
                SetRecord("bench", t, 60.0, 20, 0),
                SetRecord("squat", t, 0.0, 5, 0),
            ),
        )
        assertEquals(setOf("bench"), best.keys)
        assertEquals(maxOf(100.0 * (1 + 5 / 30.0), 90.0 * (1 + 9 / 30.0)), best.getValue("bench"), 1e-9)
    }

    @Test
    fun muscleLevelTakesBestExerciseAndCreditsAllMuscles() {
        val levels = StrengthLevels.muscleLevels(mapOf("bench" to 60.0, "incline" to 60.0, "squat" to 100.0, "unknown" to 500.0), standards, 80.0, Sex.MALE)
        // bench: Schwellen 40/80/120 → 1.x ; incline: 32/64/96 → 1 + (60-32)/32 = 1.875
        assertEquals("incline", levels.getValue(Muscle.CHEST).viaKey)
        assertEquals(1, levels.getValue(Muscle.CHEST).result.level)
        assertEquals(levels.getValue(Muscle.QUADS).result, levels.getValue(Muscle.GLUTES).result)
        assertEquals(setOf(Muscle.CHEST, Muscle.QUADS, Muscle.GLUTES), levels.keys)
        assertFailsWith<IllegalArgumentException> { StrengthLevels.muscleLevels(emptyMap(), standards, 0.0, Sex.MALE) }
    }

    private val tiered = StrengthStandards(
        levelNames = listOf("A", "B", "C", "D", "E"),
        femaleFactor = mapOf(LiftGroup.UPPER to 0.6, LiftGroup.LOWER to 0.75),
        standards = listOf(
            StrengthStandard("pull", LiftGroup.UPPER, listOf(Muscle.LATS), listOf(0.5, 0.8, 1.1, 1.45, 1.8), secondary = listOf(Muscle.UPPER_BACK)),
        ),
    )

    @Test
    fun highLevelsNeedTwoSessionsAndSecondaryMusclesCountReduced() {
        val t1 = Instant.parse("2026-01-01T00:00:00Z")
        val t2 = Instant.parse("2026-01-08T00:00:00Z")
        // 80 kg Körpergewicht: Level-4-Schwelle 116 kg, Level 3 ab 88 kg.
        val oneSession = listOf(SetRecord("pull", t1, 100.0, 5, 0)) // e1rm 116.7
        val best = StrengthLevels.bestE1rm(oneSession)
        val unconfirmed = StrengthLevels.muscleLevels(best, tiered, 80.0, Sex.MALE, StrengthLevels.confirmedE1rm(oneSession))
        val lats = unconfirmed.getValue(Muscle.LATS).result
        assertEquals(3, lats.level); assertEquals(true, lats.unconfirmed); assertEquals(1f, lats.progress)
        val twoSessions = oneSession + SetRecord("pull", t2, 100.0, 5, 0)
        val confirmed = StrengthLevels.muscleLevels(StrengthLevels.bestE1rm(twoSessions), tiered, 80.0, Sex.MALE, StrengthLevels.confirmedE1rm(twoSessions))
        assertEquals(4, confirmed.getValue(Muscle.LATS).result.level)
        // Nebenmuskel: 116.7 * 0.7 = 81.7 kg → Level 2 (Schwelle 64), nicht 4.
        assertEquals(2, confirmed.getValue(Muscle.UPPER_BACK).result.level)
    }

    @Test
    fun setsAboveTenRepsDoNotCountForLevels() {
        val t = Instant.parse("2026-01-01T00:00:00Z")
        assertEquals(emptyMap(), StrengthLevels.bestE1rm(listOf(SetRecord("pull", t, 50.0, 12, 0))))
    }

    @Test
    fun invalidStandardsAreRejected() {
        assertFailsWith<IllegalArgumentException> { StrengthStandard("x", LiftGroup.UPPER, listOf(Muscle.CHEST), listOf(1.0, 0.5)) }
        assertFailsWith<IllegalArgumentException> { StrengthStandard("x", LiftGroup.UPPER, emptyList(), listOf(1.0)) }
        assertFailsWith<IllegalArgumentException> {
            StrengthStandards(listOf("A", "B"), emptyMap(), listOf(StrengthStandard("x", LiftGroup.UPPER, listOf(Muscle.CHEST), listOf(1.0))))
        }
    }

    @Test
    fun bodyMapUsesMaxPerSlugAndSkipsUnknownMuscles() {
        val values = mapOf(Muscle.FRONT_DELTS to 2.0, Muscle.SIDE_DELTS to 4.0, Muscle.REAR_DELTS to 1.0, Muscle.CHEST to 3.0)
        val front = BodyMap.slugValues(BodySide.FRONT, values)
        val back = BodyMap.slugValues(BodySide.BACK, values)
        assertEquals(4.0, front.getValue("deltoids"))
        assertEquals(4.0, back.getValue("deltoids"), "seitliche Schulter zählt auch hinten")
        assertEquals(3.0, front.getValue("chest"))
        assertNull(back["chest"])
        assertNull(front["abs"])
        assertNotNull(BodyMap.slugs(BodySide.BACK)["gluteal"])
        // Jeder Muskel ist auf mindestens einer Seite sichtbar.
        val covered = (BodyMap.slugs(BodySide.FRONT).values + BodyMap.slugs(BodySide.BACK).values).flatten().toSet()
        assertTrue(covered.containsAll(Muscle.entries), "nicht sichtbar: ${Muscle.entries - covered}")
    }
}

class SummaryTest {
    private val berlin = TimeZone.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-19T12:00:00Z") // Samstag

    private fun s(iso: String, sets: Int = 10, ton: Double = 5000.0) = SessionStat(Instant.parse(iso), 3600, sets, ton)

    @Test
    fun weeklyBucketsIncludeEmptyWeeksAndBoundaries() {
        val sessions = listOf(
            s("2026-12-14T07:00:00Z"),            // Mo dieser Woche
            s("2026-12-13T22:59:00Z"),            // So 23:59 MEZ → Vorwoche
            s("2026-12-13T23:00:00Z", 8, 4000.0), // Mo 00:00 MEZ → aktuelle Woche
            s("2026-12-02T10:00:00Z"),            // vor 2 Wochen
        )
        val w = Summaries.weekly(sessions, now, berlin, 4)
        assertEquals(4, w.size)
        assertEquals(listOf(0, 1, 1, 2), w.map { it.sessions }, "älteste zuerst; Mi 2.12. liegt in der Woche ab 30.11.")
        assertEquals(18, w.last().workingSets)
        assertEquals(9000.0, w.last().tonnageKg)
        assertEquals(7200, w.last().durationSeconds)
        assertEquals(w.map { it.weekStart }.sorted(), w.map { it.weekStart })
        assertFailsWith<IllegalArgumentException> { Summaries.weekly(emptyList(), now, berlin, 0) }
    }

    private fun week(vararg sessions: Int) = sessions.mapIndexed { i, n -> WeekSummary(Instant.fromEpochSeconds(i * 1000L), n, 0, 0.0, 0) }

    @Test
    fun streakCountsBackwardsAndForgivesRunningWeek() {
        assertEquals(3, Summaries.weekStreak(week(0, 1, 2, 1)))
        assertEquals(2, Summaries.weekStreak(week(1, 0, 3, 2)), "Lücke beendet die Serie")
        assertEquals(3, Summaries.weekStreak(week(1, 1, 1, 0)), "aktuelle Woche noch leer: Serie läuft weiter")
        assertEquals(0, Summaries.weekStreak(week(1, 1, 0, 0)))
        assertEquals(0, Summaries.weekStreak(emptyList()))
    }

    @Test
    fun exerciseSeriesGroupsByDayAndSortsAscending() {
        val d1 = Instant.parse("2026-01-01T10:00:00Z")
        val d2 = Instant.parse("2026-01-08T10:00:00Z")
        val series = Summaries.exerciseSeries(
            listOf(
                SetRecord("x", d2, 100.0, 5, 1), SetRecord("x", d1, 80.0, 8, null), SetRecord("x", d1, 85.0, 6, 2),
                SetRecord("x", d2, 60.0, 20, 0),
            ),
        )
        assertEquals(listOf(d1, d2), series.map { it.time })
        assertEquals(85.0, series[0].topWeightKg)
        assertEquals(80.0 * 8 + 85.0 * 6, series[0].volumeKg)
        assertEquals(maxOf(80.0 * (1 + 8 / 30.0), 85.0 * (1 + 8 / 30.0)), series[0].e1rmKg!!, 1e-9)
        assertEquals(100.0 * (1 + 6 / 30.0), series[1].e1rmKg!!, 1e-9, "20-Wdh.-Satz zählt nicht für 1RM, aber fürs Volumen")
        assertEquals(100.0 * 5 + 60.0 * 20, series[1].volumeKg)
    }
}

class LandmarkOverridesTest {
    @Test
    fun roundTripKeepsOnlyChanges() {
        val custom = VolumeLandmarks(4.0, 8.0, 14.0, 20.0)
        val text = VolumeLandmarks.encodeOverrides(
            mapOf(Muscle.CHEST to custom, Muscle.LATS to VolumeLandmarks.defaults(Muscle.LATS)),
        )
        assertEquals("CHEST=4.0,8.0,14.0,20.0", text)
        assertEquals(mapOf(Muscle.CHEST to custom), VolumeLandmarks.decodeOverrides(text))
    }

    @Test
    fun brokenEntriesAreIgnored() {
        val text = "CHEST=1,2,3;LATS=9,8,7,6;NOPE=1,2,3,4;BICEPS=1,2,3,x;TRICEPS=-1,2,3,4;CALVES=1,2,3,500;ABS=2,4,8,12"
        assertEquals(mapOf(Muscle.ABS to VolumeLandmarks(2.0, 4.0, 8.0, 12.0)), VolumeLandmarks.decodeOverrides(text))
        assertEquals(emptyMap(), VolumeLandmarks.decodeOverrides(null))
        assertEquals(emptyMap(), VolumeLandmarks.decodeOverrides(""))
    }
}
