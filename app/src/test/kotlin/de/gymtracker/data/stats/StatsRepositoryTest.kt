package de.gymtracker.data.stats

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.model.MuscleRole
import de.gymtracker.core.stats.BodyMap
import de.gymtracker.core.stats.BodySide
import de.gymtracker.core.stats.Sex
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.ExerciseEntity
import de.gymtracker.data.db.entity.ExerciseMuscleEntity
import de.gymtracker.data.repo.ProgressionService
import de.gymtracker.data.repo.WorkoutRepository
import de.gymtracker.data.settings.SettingsStore
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.json.JSONArray
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatsRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var db: GymDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var stats: StatsRepository
    private lateinit var settings: SettingsStore
    private val berlin = TimeZone.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-19T12:00:00Z") // Samstag

    @Before
    fun setUp() {
        ctx.getSharedPreferences("profile", 0).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        workouts = WorkoutRepository(db, db.sessionDao(), db.programDao(), ProgressionService(db))
        settings = SettingsStore(ctx)
        stats = StatsRepository(db, ProfileStore(ctx), settings, ctx)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun exercise(name: String, externalId: String?, primary: Muscle, secondary: Muscle? = null) =
        db.exerciseDao().insertWithMuscles(
            ExerciseEntity(name = name, externalId = externalId, equipment = Equipment.BARBELL, mechanic = Mechanic.COMPOUND),
            listOfNotNull(ExerciseMuscleEntity(0, primary, MuscleRole.PRIMARY), secondary?.let { ExerciseMuscleEntity(0, it, MuscleRole.SECONDARY) }),
        )

    /** Trainiert eine Übung mit gegebenen Sätzen (Gewicht, Wdh., RIR) und beendet die Session 1 h später. */
    private suspend fun train(at: String, exerciseId: Long, vararg sets: Triple<Double, Int, Int?>, warmup: Pair<Double, Int>? = null) {
        val start = Instant.parse(at)
        val s = workouts.startSession("T", start)
        val se = workouts.addExercise(s, exerciseId)
        val dao = db.sessionDao()
        dao.setsOf(se).forEach { dao.deleteSet(it) }
        var pos = 0
        warmup?.let {
            dao.insertSet(de.gymtracker.data.db.entity.LoggedSetEntity(sessionExerciseId = se, position = pos++, setType = de.gymtracker.core.model.SetType.WARMUP, weightKg = it.first, reps = it.second))
        }
        sets.forEach { (w, r, rir) ->
            dao.insertSet(de.gymtracker.data.db.entity.LoggedSetEntity(sessionExerciseId = se, position = pos++, weightKg = w, reps = r, rir = rir))
        }
        workouts.finish(s, start.plus(3600.seconds))
    }

    @Test
    fun recoveryUsesRecentWorkingSetsWithSecondaryWeight() = runTest {
        val bench = exercise("Bankdrücken", "bench", Muscle.CHEST, Muscle.TRICEPS)
        val squat = exercise("Kniebeuge", "squat", Muscle.QUADS)
        // Vor 3 h: 4 Arbeitssätze Bankdrücken (+ Aufwärmsatz, zählt nicht); vor 10 Tagen Kniebeuge.
        train("2026-12-19T08:00:00Z", bench, Triple(80.0, 8, 2), Triple(80.0, 8, 2), Triple(80.0, 8, 2), Triple(80.0, 8, 2), warmup = 40.0 to 10)
        train("2026-12-09T08:00:00Z", squat, Triple(100.0, 5, 2))
        val r = stats.recovery(now)
        val chest = r.getValue(Muscle.CHEST)
        val triceps = r.getValue(Muscle.TRICEPS)
        assertEquals(de.gymtracker.core.stats.RecoveryStatus.FATIGUED, chest.status)
        assertTrue(triceps.fatigue < chest.fatigue, "Sekundär zählt nur anteilig")
        assertEquals(de.gymtracker.core.stats.RecoveryStatus.UNTRAINED, r.getValue(Muscle.QUADS).status)
    }

    @Test
    fun strengthStandardsAssetIsConsistentWithSeedExercises() {
        val standards = StatsRepository(db, ProfileStore(ctx), SettingsStore(ctx), ctx).standards
        val seed = ctx.assets.open("exercises.json").bufferedReader().use { it.readText() }.let { JSONArray(it) }
        val ids = (0 until seed.length()).map { seed.getJSONObject(it).getString("id") }.toSet()
        val unknown = standards.standards.map { it.key }.filter { it !in ids }
        assertTrue(unknown.isEmpty(), "unbekannte Übungs-IDs: $unknown")
        val covered = standards.standards.flatMap { it.muscles }.toSet()
        assertEquals(setOf(Muscle.NECK), Muscle.entries.toSet() - covered, "jeder Muskel außer Nacken braucht einen Standard")
        // Höhere Level verlangen mehr, über alle Übungen
        assertEquals(5, standards.levelNames.size)
        // Plausibilität: Kreuzheben-Level 1 für 80 kg Mann = 64 kg
        val dl = standards.byKey.getValue("Barbell_Deadlift")
        assertEquals(0.8, dl.thresholds.first())
    }

    @Test
    fun bodyMapAssetCoversEveryMappedSlug() {
        val map = stats.bodyMap
        for ((side, data) in listOf(BodySide.FRONT to map.front, BodySide.BACK to map.back)) {
            val slugs = data.parts.map { it.slug }.toSet()
            val missing = BodyMap.slugs(side).keys - slugs
            assertTrue(missing.isEmpty(), "$side: Flächen fehlen in bodymap.json: $missing")
            assertTrue(data.parts.all { p -> p.paths.isNotEmpty() && p.paths.all { it.startsWith("M") } })
            assertEquals(724f, data.width)
            assertEquals(1448f, data.height)
        }
        assertEquals(724f, map.back.minX, "Rückseite beginnt bei x = 724")
        assertTrue(map.back.parts.none { it.slug == "head" }, "keine Kopf-Fläche (Kiefer) auf der Rückseite")
    }

    @Test
    fun femaleBodyMapIsUsedForFemaleReference() {
        stats.sex = Sex.FEMALE
        val map = stats.bodyMap
        for ((side, data) in listOf(BodySide.FRONT to map.front, BodySide.BACK to map.back)) {
            val missing = BodyMap.slugs(side).keys - data.parts.map { it.slug }.toSet()
            assertTrue(missing.isEmpty(), "Frau $side: Flächen fehlen: $missing")
            assertTrue(data.parts.all { p -> p.paths.isNotEmpty() && p.paths.all { it.startsWith("m") || it.startsWith("M") } })
        }
        assertEquals(756f, map.back.minX)
        stats.sex = Sex.MALE
        assertEquals(724f, stats.bodyMap.back.minX)
    }

    @Test
    fun parserRejectsBrokenStandards() {
        assertFailsWith<IllegalArgumentException> { StrengthStandardsParser.parse("{}") }
        assertFailsWith<IllegalArgumentException> { StrengthStandardsParser.parse("kein json") }
        val bad = """{"levels":["A","B"],"female":{"UPPER":0.6,"LOWER":0.7},"standards":[{"id":"x","group":"UPPER","muscles":["CHEST"],"thresholds":[1.0]}]}"""
        assertFailsWith<IllegalArgumentException> { StrengthStandardsParser.parse(bad) }
        val unknownMuscle = """{"levels":["A"],"female":{"UPPER":0.6,"LOWER":0.7},"standards":[{"id":"x","group":"UPPER","muscles":["HORN"],"thresholds":[1.0]}]}"""
        assertFailsWith<IllegalArgumentException> { StrengthStandardsParser.parse(unknownMuscle) }
        val dup = """{"levels":["A"],"female":{"UPPER":0.6,"LOWER":0.7},"standards":[
            {"id":"x","group":"UPPER","muscles":["CHEST"],"thresholds":[1.0]},{"id":"x","group":"UPPER","muscles":["CHEST"],"thresholds":[1.0]}]}"""
        assertFailsWith<IllegalArgumentException> { StrengthStandardsParser.parse(dup) }
    }

    @Test
    fun weeklySummaryAndVolumeFromRealSessions() = runTest {
        val bench = exercise("Bank", "Barbell_Bench_Press_-_Medium_Grip", Muscle.CHEST, Muscle.TRICEPS)
        // Diese Woche (Mo 14.12.): 3 Arbeitssätze + 1 Aufwärmsatz; Vorwoche: 2 Sätze
        train("2026-12-15T10:00:00Z", bench, Triple(100.0, 5, 2), Triple(100.0, 5, 1), Triple(100.0, 4, 0), warmup = 60.0 to 8)
        train("2026-12-09T10:00:00Z", bench, Triple(90.0, 8, null), Triple(90.0, 8, null))

        val weekly = stats.weekly(now, berlin, 3)
        assertEquals(listOf(0, 1, 1), weekly.map { it.sessions })
        assertEquals(3, weekly.last().workingSets, "Aufwärmsatz zählt nicht")
        assertEquals(100.0 * 14, weekly.last().tonnageKg, "Warm-up ohne Tonnage")
        assertEquals(3600, weekly.last().durationSeconds)

        val vol = stats.weeklyVolume(now, berlin, 2)
        assertEquals(2, vol.size)
        assertEquals(2.0, vol[0].muscles.getValue(Muscle.CHEST))
        assertEquals(3.0, vol[1].muscles.getValue(Muscle.CHEST))
        assertEquals(1.5, vol[1].muscles.getValue(Muscle.TRICEPS), "Sekundärmuskel zählt halb")
        assertEquals(4.5, vol[1].regions.values.sum())
        assertNull(vol[1].muscles[Muscle.LATS])

        settings.setSecondaryWeight(1.0)
        assertEquals(3.0, stats.weeklyVolume(now, berlin, 2)[1].muscles.getValue(Muscle.TRICEPS), "Gewichtung aus den Einstellungen")
        settings.setSecondaryWeight(0.0)
        assertEquals(0.0, stats.weeklyVolume(now, berlin, 2)[1].muscles[Muscle.TRICEPS] ?: 0.0)
    }

    @Test
    fun levelsUseBestEstimatedOneRepMaxAndProfile() = runTest {
        val bench = exercise("Bank", "Barbell_Bench_Press_-_Medium_Grip", Muscle.CHEST)
        val custom = exercise("Eigene Übung", null, Muscle.BICEPS)
        train("2026-12-01T10:00:00Z", bench, Triple(80.0, 5, 0), Triple(70.0, 10, 0))
        train("2026-12-10T10:00:00Z", custom, Triple(30.0, 8, 0))
        stats.bodyWeightKg = 80.0

        val res = stats.levels()
        val chest = res.muscles.getValue(Muscle.CHEST)
        assertEquals("Barbell_Bench_Press_-_Medium_Grip", chest.viaKey)
        assertEquals(80.0 * (1 + 5 / 30.0), chest.e1rmKg, 1e-9)
        // Schwellen bei 80 kg: 32/56/80/112/144 → 93,3 kg liegt zwischen Level 3 und 4
        assertEquals(3, chest.result.level)
        assertEquals(setOf(Muscle.CHEST), res.muscles.keys, "Übung ohne Seed-ID wird nicht gewertet")

        stats.bodyWeightKg = 60.0
        // Ab Level 4 muss ein zweites Training die Schwelle bestätigen.
        val single = stats.levels().muscles.getValue(Muscle.CHEST).result
        assertEquals(3, single.level)
        assertTrue(single.unconfirmed)
        train("2026-12-05T10:00:00Z", bench, Triple(80.0, 5, 0))
        assertEquals(4, stats.levels().muscles.getValue(Muscle.CHEST).result.level, "Leichtere Person erreicht höheres Level")
        stats.sex = Sex.FEMALE
        assertEquals(5, stats.levels().muscles.getValue(Muscle.CHEST).result.level)
    }

    @Test
    fun profileValidatesBodyWeight() {
        assertFailsWith<IllegalArgumentException> { stats.bodyWeightKg = 5.0 }
        assertFailsWith<IllegalArgumentException> { stats.bodyWeightKg = 500.0 }
        assertEquals(ProfileStore.DEFAULT_WEIGHT, stats.bodyWeightKg)
        assertEquals(Sex.MALE, stats.sex)
    }

    @Test
    fun trainedExercisesAndSeriesPerDay() = runTest {
        val squat = exercise("Kniebeuge", "Barbell_Squat", Muscle.QUADS)
        val bench = exercise("Bank", "Barbell_Bench_Press_-_Medium_Grip", Muscle.CHEST)
        exercise("Nie trainiert", "Barbell_Curl", Muscle.BICEPS)
        train("2026-12-01T10:00:00Z", squat, Triple(100.0, 5, 2))
        train("2026-12-08T10:00:00Z", squat, Triple(105.0, 5, 2), Triple(105.0, 5, 1))
        train("2026-12-10T10:00:00Z", bench, Triple(80.0, 5, 2))

        val trained = stats.trainedExercises()
        assertEquals(listOf("Bank", "Kniebeuge"), trained.map { it.name }, "zuletzt trainiert zuerst")
        assertEquals(2, trained.last().sessions)

        val series = stats.exerciseSeries(squat)
        assertEquals(2, series.size)
        assertTrue(series[0].time < series[1].time)
        assertEquals(100.0 * (1 + 7 / 30.0), series[0].e1rmKg!!, 1e-9)
        assertEquals(105.0, series[1].topWeightKg)
        assertEquals(1050.0, series[1].volumeKg)
    }

    @Test
    fun recordsFeedFromHistoryNewestFirstIgnoringWarmups() = runTest {
        val bench = exercise("Bankdrücken", "Barbell_Bench_Press_-_Medium_Grip", Muscle.CHEST)
        train("2026-12-01T10:00:00Z", bench, Triple(80.0, 5, null))
        train("2026-12-03T10:00:00Z", bench, Triple(82.5, 5, null), warmup = 200.0 to 1)
        train("2026-12-05T10:00:00Z", bench, Triple(80.0, 8, null))
        val feed = stats.records()
        assertTrue(feed.isNotEmpty())
        assertEquals(Instant.parse("2026-12-05T10:00:00Z"), feed.first().record.time, "neueste zuerst")
        assertTrue(feed.all { it.exerciseName == "Bankdrücken" })
        val weight = feed.single { it.record.type == de.gymtracker.core.stats.RecordType.WEIGHT }
        assertEquals(82.5, weight.record.value, "Aufwärmsatz mit 200 kg zählt nicht")
        assertTrue(feed.any { it.record.type == de.gymtracker.core.stats.RecordType.REPS_AT_WEIGHT && it.record.value == 8.0 })
        // Das laufende Training gehört noch nicht zur Historie.
        val running = workouts.startSession("läuft", now)
        val se = workouts.addExercise(running, bench)
        db.sessionDao().insertSet(de.gymtracker.data.db.entity.LoggedSetEntity(sessionExerciseId = se, position = 9, weightKg = 120.0, reps = 5))
        assertEquals(feed.size, stats.records().size)
        assertEquals(3, workouts.recordHistory(bench).size)
    }
}
