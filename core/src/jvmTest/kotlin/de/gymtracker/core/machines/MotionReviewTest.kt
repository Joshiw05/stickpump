package de.gymtracker.core.machines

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
        assertEquals("lunge", id("Barbell Walking Lunge", Equipment.BARBELL))
        assertEquals("carry", id("Farmer's Walk"))
        assertEquals("cable_press_standing", id("Pallof Press", Equipment.CABLE))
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
        val names = Regex("\\{\"name\":\"(.*?)\"").findAll(File("../app/src/main/assets/exercises.json").readText()).map { it.groupValues[1].lowercase() }.toSet()
        assertEquals(emptySet(), MotionResolver.BY_NAME.values.toSet() - MotionLibrary.all.keys)
        assertEquals(setOf("superman", "mountain climbers"), MotionResolver.BY_NAME.keys - names)
    }

    /** Starre Hebel: Der Abstand vom Drehpunkt zum Griff bleibt über die ganze Bewegung gleich. */
    @Test fun leversKeepTheirLength() {
        for ((id, pivot) in mapOf("machine_bench_lying" to Pt(24f, 38f), "chest_press_dual" to Pt(47f, 64f))) {
            val lengths = (0..10).map { i -> MotionEngine.pose(motion(id), i / 10f).hand.let { kotlin.math.hypot(it.x - pivot.x, it.y - pivot.y) } }
            assertTrue(lengths.max() - lengths.min() < 1f, "$id: $lengths")
        }
    }

    @Test fun plateRisesWithTheLeverOfTheHammerPress() {
        val s = motion("hammer_chest_press")
        assertEquals(null, s.stackX)
        fun plate(t: Float) = MotionEngine.frame(s, t).filterIsInstance<DrawItem.Dot>().single { it.role == DrawRole.MACHINE_MOVING && it.r == 5.4f }
        assertTrue(plate(1f).y < plate(0f).y - 2f)
    }
}
