package de.gymtracker.core.io

import kotlin.test.assertEquals
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.SetType
import de.gymtracker.core.model.WeightUnit
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test

class WorkoutCsvTest {

    @Test
    fun csvHandlesQuotesDelimitersAndLineBreaks() {
        val rows = Csv.parse("a,\"b,c\",\"say \"\"hi\"\"\"\r\n\"multi\nline\",,x\n\n")
        assertEquals(listOf(listOf("a", "b,c", "say \"hi\""), listOf("multi\nline", "", "x")), rows)
        assertEquals(listOf(listOf("x", "y")), Csv.parse("\uFEFFx,y"))
        assertEquals(';', Csv.detectDelimiter("Date;Workout Name;Exercise Name\n"))
        assertEquals(',', Csv.detectDelimiter("title,start_time\n"))
    }

    @Test
    fun writeThenParseRoundTrips() {
        val rows = listOf(listOf("a", "b,c", "q\"x", "line\nbreak"), listOf("1", "", "2", "3"))
        assertEquals(rows, Csv.parse(Csv.write(rows)))
    }

    @Test
    fun strongCommaFormatGroupsWorkoutsAndUsesDefaultUnit() {
        val csv = """
            Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,Notes,Workout Notes,RPE
            2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),W,60,10,,,,"Gut, schnell",
            2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),1,100,8,,,Pause,"Gut, schnell",8
            2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),2,100,7,,,,"Gut, schnell",9.5
            2024-01-22 12:28:00,Upper A,1h 05m,Running,1,0,0,5,1800,,"Gut, schnell",
            2024-01-22 12:28:00,Upper A,1h 05m,Bench Press (Barbell),Rest Timer,0,0,,90,,"Gut, schnell",
            2024-01-24 18:00:00,Lower A,44m,Squat (Barbell),1,225,5,,,,,
        """.trimIndent()
        val r = WorkoutCsvImport.parse(csv, WeightUnit.KG)
        assertEquals(CsvSource.STRONG, r.source)
        assertEquals(WeightUnit.KG, r.assumedUnit)
        assertEquals(2, r.workouts.size)
        assertEquals(2, r.skippedRows)
        val w = r.workouts[0]
        assertEquals("Upper A", w.name)
        assertEquals(LocalDateTime(2024, 1, 22, 12, 28), w.start)
        assertEquals(LocalDateTime(2024, 1, 22, 13, 33), w.end)
        assertEquals("Gut, schnell", w.notes)
        val bench = w.exercises.single()
        assertEquals("Bench Press (Barbell)", bench.name)
        assertEquals(listOf(SetType.WARMUP, SetType.WORKING, SetType.WORKING), bench.sets.map { it.type })
        assertEquals(listOf(null, 2, 1), bench.sets.map { it.rir }, "RPE 9,5 → RIR 0,5 → 1")
        assertEquals("Pause", bench.sets[1].notes)
        assertEquals(LocalDateTime(2024, 1, 24, 18, 44), r.workouts[1].end)
    }

    @Test
    fun strongSemicolonVariantWithUnitsAndDecimalComma() {
        val csv = "Date;Workout Name;Exercise Name;Set Order;Weight;Weight Unit;Reps;RPE;Distance;Distance Unit;Seconds;Notes;Workout Notes;Workout Duration\n" +
            "2023-07-30 16:49:28;\"Arms\";\"Bench Press (Dumbbell)\";1;14,5;kg;8;;;;0;\"\";\"\";44m\n" +
            "2023-07-30 16:49:28;\"Arms\";\"Curl (Dumbbell)\";1;45;lbs;10;7;;;0;;;44m\n"
        val r = WorkoutCsvImport.parse(csv, WeightUnit.LB)
        assertNull(r.assumedUnit)
        val ex = r.workouts.single().exercises
        assertEquals(14.5, ex[0].sets[0].weightKg, 1e-9)
        assertEquals(45 / WeightUnit.LB_PER_KG, ex[1].sets[0].weightKg, 1e-9)
        assertEquals(3, ex[1].sets[0].rir)
        assertEquals(LocalDateTime(2023, 7, 30, 17, 33, 28), r.workouts.single().end)
    }

    @Test
    fun hevyFormat() {
        val csv = """
            "title","start_time","end_time","description","exercise_title","superset_id","exercise_notes","set_index","set_type","weight_kg","reps","distance_km","duration_seconds","rpe"
            "Push","26 Jul 2024, 07:32","26 Jul 2024, 08:40","Morgens","Bench Press (Barbell)",,"Enger Griff",0,"warmup",40,12,,,
            "Push","26 Jul 2024, 07:32","26 Jul 2024, 08:40","Morgens","Bench Press (Barbell)",,"Enger Griff",1,"normal",80,8,,,8.5
            "Push","26 Jul 2024, 07:32","26 Jul 2024, 08:40","Morgens","Bench Press (Barbell)",,"Enger Griff",2,"dropset",60,10,,,
            "Push","26 Jul 2024, 07:32","26 Jul 2024, 08:40","Morgens","Plank",,"",0,"normal",,,,60,
            "Pull","28 Jul 2024, 18:00","28 Jul 2024, 19:00","","Lat Pulldown (Cable)",,"",0,"failure",55.5,10,,,10
        """.trimIndent()
        val r = WorkoutCsvImport.parse(csv)
        assertEquals(CsvSource.HEVY, r.source)
        assertEquals(2, r.workouts.size)
        assertEquals(1, r.skippedRows)
        val push = r.workouts[0]
        assertEquals(LocalDateTime(2024, 7, 26, 7, 32), push.start)
        assertEquals(LocalDateTime(2024, 7, 26, 8, 40), push.end)
        assertEquals("Morgens", push.notes)
        val bench = push.exercises.single()
        assertEquals("Enger Griff", bench.notes)
        assertEquals(listOf(SetType.WARMUP, SetType.WORKING, SetType.DROP), bench.sets.map { it.type })
        assertEquals(2, bench.sets[1].rir, "RPE 8,5 → RIR 1,5 → 2")
        assertEquals(0, r.workouts[1].exercises.single().sets.single().rir)
        assertEquals(55.5, r.workouts[1].exercises.single().sets.single().weightKg)
    }

    @Test
    fun hevyPoundsColumnIsConverted() {
        val csv = "title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_lbs,reps,distance_miles,duration_seconds,rpe\n" +
            "Legs,2024-05-01 10:00:00,2024-05-01 11:00:00,,Squat (Barbell),,,0,normal,225,5,,,\n"
        val s = WorkoutCsvImport.parse(csv).workouts.single().exercises.single().sets.single()
        assertEquals(225 / WeightUnit.LB_PER_KG, s.weightKg, 1e-9)
    }

    @Test
    fun unknownFormatFails() {
        assertFailsWith<CsvFormatException> { WorkoutCsvImport.parse("foo,bar\n1,2\n") }
        assertFailsWith<CsvFormatException> { WorkoutCsvImport.parse("") }
    }

    @Test
    fun dateDurationAndRpeHelpers() {
        assertEquals(LocalDateTime(2021, 12, 27, 10, 2, 51), WorkoutCsvImport.parseDateTime("2021-12-27 10:02:51 +0000"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("5 Mar 2024, 18:05"))
        assertEquals(LocalDateTime(2024, 3, 5, 12, 0), WorkoutCsvImport.parseDateTime("2024-03-05"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("05.03.2024 18:05"))
        assertNull(WorkoutCsvImport.parseDateTime("gestern"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("3/5/2024, 6:05 PM"))
        assertEquals(LocalDateTime(2024, 3, 5, 0, 5), WorkoutCsvImport.parseDateTime("3/5/2024, 12:05 AM"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("Mar 5, 2024, 18:05"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("Mar 5, 2024, 6:05 PM"))
        assertEquals(LocalDateTime(2024, 3, 5, 18, 5), WorkoutCsvImport.parseDateTime("5 Mar 2024, 6:05\u202fPM"))
        assertNull(WorkoutCsvImport.parseDateTime("2024-13-01 10:00"))
        assertNull(WorkoutCsvImport.parseDateTime("5 Xyz 2024, 18:05"))
        assertEquals(3900L, WorkoutCsvImport.parseDuration("1h 5m"))
        assertEquals(3720L, WorkoutCsvImport.parseDuration("01:02:00"))
        assertEquals(2640L, WorkoutCsvImport.parseDuration("44m"))
        assertEquals(90L, WorkoutCsvImport.parseDuration("90"))
        assertNull(WorkoutCsvImport.parseDuration("lang"))
        assertNull(WorkoutCsvImport.rirFromRpe(null))
        assertNull(WorkoutCsvImport.rirFromRpe(0.0))
        assertEquals(6, WorkoutCsvImport.rirFromRpe(2.0), "RIR 8 wird zu 6+")
        assertEquals(12.5, WorkoutCsvImport.parseNumber("12,5", decimalComma = false))
    }

    @Test
    fun nameCandidatesAndEquipment() {
        assertEquals(
            listOf("Bench Press (Barbell)", "Barbell Bench Press", "Bench Press Barbell", "Bench Press"),
            ExerciseNameMatch.candidates(" Bench Press  (Barbell) "),
        )
        assertEquals(listOf("Kniebeuge"), ExerciseNameMatch.candidates("Kniebeuge"))
        assertEquals(Equipment.DUMBBELL, ExerciseNameMatch.guessEquipment("Curl (Dumbbell)"))
        assertEquals(Equipment.SMITH_MACHINE, ExerciseNameMatch.guessEquipment("Squat (Smith Machine)"))
        assertEquals(Equipment.OTHER, ExerciseNameMatch.guessEquipment("Klimmzug"))
    }

    @Test
    fun exportWritesOneRowPerSet() {
        val out = WorkoutCsvExport.write(
            listOf(
                ExportSetRow(LocalDateTime(2024, 1, 2, 18, 30, 45), "Push, schwer", "Bankdrücken", 1, SetType.WORKING, 102.5, 5, 2, "sauber"),
                ExportSetRow(LocalDateTime(2024, 1, 2, 18, 30), "Push, schwer", "Bankdrücken", 2, SetType.DROP, 80.0, 8, null, ""),
            ),
        )
        val rows = Csv.parse(out)
        assertEquals(WorkoutCsvExport.HEADER, rows[0])
        assertEquals(listOf("2024-01-02 18:30", "Push, schwer", "Bankdrücken", "1", "working", "102.5", "5", "2", "sauber"), rows[1])
        assertEquals(listOf("2024-01-02 18:30", "Push, schwer", "Bankdrücken", "2", "drop", "80", "8", "", ""), rows[2])
        assertTrue(out.startsWith("date,workout_name"))
    }
}
