package de.gymtracker.core.machines

import de.gymtracker.core.model.Muscle
import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Laufzyklus, Wadenheben und Zuordnungen aus der Durchsicht der Animationen. */
class MotionReviewTest {
    private fun motion(id: String) = MotionLibrary.all.getValue(id)

    @Test fun gaitPlantsOneFootAndSwingsTheOther() {
        for (id in listOf("walk", "treadmill_walk", "carry")) for (i in 0 until 40) {
            val p = MotionEngine.pose(motion(id), i / 40f)
            assertTrue(maxOf(p.ankle.y, p.farAnkle.y) > 64.5f, "$id schwebt bei ${i / 40f}")
        }
        for (id in listOf("run", "treadmill_run", "walk")) {
            val s = motion(id)
            for (i in 0 until 40) {
                val a = MotionEngine.pose(s, i / 40f).ankle
                val b = MotionEngine.pose(s, (i + 1) / 40f).ankle
                // Am Boden geht der Fuß nach hinten, nach vorn nur in der Luft.
                if (a.y > 65.8f && b.y > 65.8f) assertTrue(b.x < a.x, "$id: Fuß rutscht am Boden nach vorn bei ${i / 40f}")
            }
        }
    }

    @Test fun cyclesCloseAndLegsAreHalfACycleApart() {
        for (s in MotionLibrary.all.values.filter { it.footCycle != null }) {
            val a = MotionEngine.pose(s, 0.2f)
            val b = MotionEngine.pose(s, 0.7f)
            assertTrue(abs(a.farAnkle.x - b.ankle.x) + abs(a.farAnkle.y - b.ankle.y) < 0.01f, s.id)
            val end = MotionEngine.pose(s, 1f).ankle
            val start = MotionEngine.pose(s, 0f).ankle
            assertTrue(abs(end.x - start.x) + abs(end.y - start.y) < 0.01f, s.id)
        }
        assertEquals(0.25f, MotionEngine.progress(motion("run"), 1.25f), 1e-4f)
        assertEquals(1f, MotionEngine.progress(motion("squat"), 0.5f), 1e-4f)
    }

    @Test fun seatedCalfRaiseKeepsTheToesDown() {
        for (id in listOf("calf_seated", "calf_seated_free", "calf_standing", "hoist_calf_seated_plate")) {
            val s = motion(id)
            val toe = assertNotNullToe(s)
            assertTrue(MotionEngine.pose(s, 0f).ankle.y - MotionEngine.pose(s, 1f).ankle.y > 3f, "$id: Ferse hebt sich nicht")
            for (t in listOf(0f, 0.5f, 1f)) assertTrue(
                MotionEngine.frame(s, t).any { it is DrawItem.Seg && it.role == DrawRole.BODY_FOCUS && it.x2 == toe.x && it.y2 == toe.y }, "$id: Zehen lösen sich",
            )
        }
    }

    private fun assertNotNullToe(s: MotionSpec) = requireNotNull(s.toeAnchor) { s.id }

    @Test fun reviewedExercisesShowTheirOwnMovement() {
        fun id(name: String, e: Equipment = Equipment.BODYWEIGHT, c: ExerciseCategory = ExerciseCategory.STRENGTH) = MotionResolver.resolve(name, e, c).id
        assertEquals("handstand_pushup", id("Handstand Push-Ups"))
        assertEquals("hanging_leg_raise", id("Hanging Leg Raise"))
        assertEquals("rollout", id("Barbell Ab Rollout - On Knees", Equipment.BARBELL))
        assertEquals("lunge_bar", id("Barbell Walking Lunge", Equipment.BARBELL))
        assertEquals("carry", id("Farmer's Walk"))
        assertEquals("wood_chop", id("Pallof Press", Equipment.CABLE))
        assertEquals("straight_arm_pulldown", id("Straight-Arm Pulldown", Equipment.CABLE))
        assertEquals("upright_row", id("Upright Barbell Row", Equipment.BARBELL))
        assertEquals("cable_row", id("Seated Cable Row - Straight Bar Underhand", Equipment.CABLE))
        assertEquals("tbar", id("T-Bar Row with Handle", Equipment.BARBELL))
        assertEquals("calf_press", id("Calf Press On The Leg Press Machine", Equipment.MACHINE))
        assertEquals("clean", id("Power Clean", Equipment.BARBELL))
        assertEquals("deadlift", id("Clean Deadlift", Equipment.BARBELL))
        assertEquals("snatch", id("Power Snatch", Equipment.BARBELL))
        assertEquals("walk", id("Spazierengehen", c = ExerciseCategory.CARDIO))
        assertEquals("run", id("Trail Running/Walking", c = ExerciseCategory.CARDIO))
        assertEquals("low_back", id("Back Extension", Equipment.MACHINE))
    }

    @Test fun namedMappingsPointToExistingMotionsAndExercises() {
        val names = Regex("\"name\": ?\"(.*?)\"").findAll(File("../app/src/main/assets/exercises.json").readText()).map { it.groupValues[1].lowercase() }.toSet()
        assertEquals(emptySet(), MotionResolver.BY_NAME.values.toSet() - MotionLibrary.all.keys)
        assertEquals(setOf("superman", "mountain climbers", "pallof press", "pallof press with rotation", "elbow to knee"), MotionResolver.BY_NAME.keys - names)
    }

    /** Starre Hebel: Der Abstand vom Drehpunkt zum Griff bleibt über die ganze Bewegung gleich. */
    @Test fun leversKeepTheirLength() {
        for ((id, pivot) in mapOf("machine_bench_lying" to Pt(24f, 38f), "chest_press_dual" to Pt(47f, 64f)) +
            listOf("incline_press", "hammer_incline_press", "gym_incline_press").associateWith { id -> motion(id).shapes.single { it.kind == ShapeKind.LINK }.let { Pt(it.x1, it.y1) } }) {
            val lengths = (0..10).map { i -> MotionEngine.pose(motion(id), i / 10f).hand.let { kotlin.math.hypot(it.x - pivot.x, it.y - pivot.y) } }
            assertTrue(lengths.max() - lengths.min() < 1f, "$id: $lengths")
        }
    }

    /** Kein Teil wechselt während der Bewegung die Farbe, sonst flackert die Animation beim Anfahren. */
    @Test fun machinePartsKeepTheirColour() {
        for (spec in MotionLibrary.all.values.filter { it.rock != null }) {
            val roles = (0..10).map { i -> MotionEngine.frame(spec, i / 10f).map { it.role }.filter { it == DrawRole.MACHINE || it == DrawRole.MACHINE_MOVING } }
            assertEquals(1, roles.distinct().size, spec.id)
        }
    }

    @Test fun cardioShowsNoMuscleColour() {
        val s = MotionResolver.resolve("Running, Treadmill", Equipment.MACHINE, ExerciseCategory.CARDIO)
        assertTrue((0..10).all { i -> MotionEngine.frame(s, i / 10f).none { it.role == DrawRole.BODY_FOCUS } })
    }

    /** Schrägbank am Kabelzug: Turm hinter der Lehne, das Kabel kommt von unten. */
    @Test fun inclineCablePressPullsFromBehindAndBelow() {
        val s = MotionResolver.resolve("Incline Cable Chest Press", Equipment.CABLE)
        assertEquals("incline_cable_press", s.id)
        val head = MotionEngine.pose(s, 0f).head
        assertTrue(s.stackX!! < head.x - 20f && s.cableAnchor!!.y > s.hip.y)
    }

    @Test fun plateRisesWithTheLeverOfTheHammerPress() {
        val s = motion("hammer_chest_press")
        assertEquals(null, s.stackX)
        fun plate(t: Float) = MotionEngine.frame(s, t).filterIsInstance<DrawItem.Dot>().single { it.role == DrawRole.MACHINE_MOVING && it.r == 5.4f }
        assertTrue(plate(1f).y < plate(0f).y - 2f)
    }

    /** Die Stange ist bei jedem Griff und zu jedem Zeitpunkt gleich lang, und die Hände rutschen nicht darauf. */
    @Test fun barKeepsItsLengthAndHandsDoNotSlide() {
        for (e in listOf(Equipment.BARBELL, Equipment.EZ_BAR, Equipment.SMITH_MACHINE)) for (w in GripWidth.entries) {
            val s = GripMotions.apply("bench", MotionResolver.withProp(motion("bench"), e), e, "", Grip(width = w))
            val plates = (0..10).map { i ->
                MotionEngine.frame(s, i / 10f).filterIsInstance<DrawItem.Seg>().filter { it.role == DrawRole.MACHINE_MOVING && it.width == 2.4f }.map { it.x1 }
            }
            assertEquals(setOf(listOf(25.5f, 74.5f)), plates.toSet(), "$e $w")
            assertEquals(MotionEngine.pose(s, 0f).hand.x, MotionEngine.pose(s, 1f).hand.x, 0.3f)
        }
    }

    @Test fun benchVariantsHaveTheirOwnMotion() {
        fun id(n: String) = MotionResolver.resolve(n, Equipment.BARBELL).id
        assertEquals("bench_guillotine", id("Barbell Guillotine Bench Press"))
        assertEquals("bench_pin", id("Pin Presses"))
        // Pin Press: unten (Pose A) deutlich länger als normal.
        fun low(id: String) = (0 until 100).count { MotionEngine.progress(motion(id), it / 100f) < 0.01f }
        assertTrue(low("bench_pin") > 2 * low("bench"))
        assertEquals("bench_board", id("Board Press"))
        // Mit jedem Griff sieht jede Variante anders aus.
        for (w in GripWidth.entries) {
            val frames = listOf("bench", "bench_board", "bench_guillotine", "bench_pin", "bench_chains").map { b ->
                val s = GripMotions.apply("bench", MotionResolver.withProp(motion(b), Equipment.BARBELL), Equipment.BARBELL, "", Grip(width = w))
                (0..10).map { MotionEngine.frame(s, it / 10f) }
            }
            assertEquals(frames.size, frames.toSet().size, "$w")
        }
        // Ketten auch in der Vorderansicht, mit gleichbleibender Gliederzahl.
        val chains = GripMotions.apply("bench", MotionResolver.withProp(motion("bench_chains"), Equipment.BARBELL), Equipment.BARBELL, "Ketten", Grip(width = GripWidth.WIDE))
        assertEquals(2, chains.shapes.count { it.chain || it.kind == ShapeKind.LINK } + chains.shapes.count { it.chain && it.mirror })
        assertEquals(1, (0..10).map { MotionEngine.frame(chains, it / 10f).size }.toSet().size)
    }

    /** Übungen, die vorher die Bewegung einer anderen gezeigt haben. */
    @Test fun namedExercisesShowTheirOwnMovement() {
        fun id(n: String, e: Equipment) = MotionResolver.resolve(n, e).id
        assertEquals("front_squat", id("Front Barbell Squat", Equipment.BARBELL))
        assertEquals("good_morning", id("Good Morning", Equipment.BARBELL))
        assertEquals("rdl", id("Romanian Deadlift", Equipment.BARBELL))
        assertEquals("squat_db", id("Dumbbell Squat", Equipment.DUMBBELL))
        assertEquals("squat", id("Barbell Squat", Equipment.BARBELL))
        assertEquals("pistol_squat", id("Kettlebell Pistol Squat", Equipment.KETTLEBELL))
        assertEquals("pistol_squat_bar", id("Smith Machine Pistol Squat", Equipment.SMITH_MACHINE))
        assertEquals("kb_halo", id("Kettlebell Halo", Equipment.KETTLEBELL))
        assertEquals("pushdown", id("Cable One Arm Tricep Extension", Equipment.CABLE))
        // Die Stange liegt auf dem Rücken, die Kurzhanteln hängen neben dem Körper.
        for (id in listOf("lunge", "step_up", "split_squat_bench")) {
            fun below(m: String) = MotionEngine.pose(motion(m), 0f).let { it.hand.y - it.shoulder.y }
            assertTrue(below(id) > 18f && below("${id}_bar") < 5f, id)
        }
    }

    /** Im Hang greifen die Hände die Stange, statt darunter in der Luft zu hängen. */
    @Test fun hangingHandsReachTheBar() {
        for (id in listOf("pullup", "scapular_pullup", "muscle_up", "rope_climb")) for (t in listOf(0f, 0.5f, 1f)) {
            val s = motion(id)
            val hand = MotionEngine.pose(s, t).hand
            assertTrue(kotlin.math.hypot(hand.x - s.handA.x, hand.y - s.handA.y) < 0.8f, "$id bei $t: $hand")
        }
    }

    @Test
    fun trainedMuscleIsColouredInEveryMotion() {
        for (spec in MotionLibrary.all.values) for (m in Muscle.entries) {
            // Nahe Körperseite: Waden sind von oben nicht zu sehen, seitlich liegend fehlen Nacken und Arme.
            if (spec.view == MotionView.TOP && m in TOP_HIDDEN || spec.sideLying && m !in LYING_SHOWN || spec.lying && m == Muscle.NECK) continue
            assertTrue(MotionEngine.frame(spec.copy(muscles = setOf(m)), 0.5f).any { it.role == DrawRole.BODY_FOCUS }, "${spec.id}: $m")
        }
    }

    @Test
    fun benchPressColoursTheChestAndNotTheArms() {
        val spec = MotionLibrary.all.getValue("bench").copy(muscles = setOf(Muscle.CHEST))
        val pose = MotionEngine.pose(spec, 0.5f)
        val focus = MotionEngine.frame(spec, 0.5f).filter { it.role == DrawRole.BODY_FOCUS }
        assertTrue(focus.isNotEmpty() && focus.none { it is DrawItem.Seg && it.x2 == pose.elbow.x && it.y2 == pose.elbow.y })
    }

    private companion object {
        val TOP_HIDDEN = setOf(Muscle.CALVES, Muscle.GLUTES, Muscle.NECK)
        val LYING_SHOWN = setOf(Muscle.CHEST, Muscle.LATS, Muscle.UPPER_BACK, Muscle.TRAPS, Muscle.ABS, Muscle.LOWER_BACK, Muscle.GLUTES)
    }
}
