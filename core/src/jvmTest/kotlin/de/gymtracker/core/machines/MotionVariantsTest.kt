package de.gymtracker.core.machines

import de.gymtracker.core.model.Equipment
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Varianten (einarmig, abwechselnd), Bank-Bedarf und ROC-IT-Schaukel. */
class MotionVariantsTest {

    private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

    @Test
    fun pushupsAndCrossoversShowTheirSetup() {
        fun id(name: String, e: Equipment = Equipment.BODYWEIGHT) = MotionResolver.resolve(name, e).id
        assertEquals("pushup", id("Pushups"))
        assertEquals("pushup_hands_up", id("Incline Push-Up Wide"))
        assertEquals("pushup_feet_up", id("Push-Ups With Feet Elevated"))
        assertEquals("pushup_feet_up", id("Decline Push-Up"))
        assertEquals("pushup_ball", id("Push-Ups With Feet On An Exercise Ball", Equipment.OTHER))
        assertEquals("pushup_dumbbell", id("Close-Grip Push-Up off of a Dumbbell"))
        assertEquals("pushup_one_arm", id("Single-Arm Push-Up"))
        assertEquals("cable_cross_low", id("Low Cable Crossover", Equipment.CABLE))
        // Iron Cross: Der Arm bleibt auf dem ganzen Weg gestreckt.
        val cross = MotionLibrary.all.getValue("iron_cross")
        for (i in 0..10) MotionEngine.pose(cross, i / 10f).let { p ->
            val bent = kotlin.math.hypot(p.elbow.x - p.shoulder.x, p.elbow.y - p.shoulder.y) + kotlin.math.hypot(p.hand.x - p.elbow.x, p.hand.y - p.elbow.y) -
                kotlin.math.hypot(p.hand.x - p.shoulder.x, p.hand.y - p.shoulder.y)
            assertEquals(true, bent < 0.3f, "gebeugt bei $i: $bent")
        }
    }

    @Test
    fun barbellExercisesWithChainsShowChains() {
        for (n in listOf("Floor Press with Chains", "Squat with Chains", "Deadlift with Chains", "Sumo Deadlift with Chains", "Bench Press with Chains", "Box Squat with Chains")) {
            assertEquals(1, MotionResolver.resolve(n, Equipment.BARBELL).shapes.count { it.chain }, n)
        }
        assertEquals(0, MotionResolver.resolve("Floor Press", Equipment.BARBELL).shapes.count { it.chain })
    }

    @Test
    fun flyesShowTheBenchAngle() {
        fun id(name: String, e: Equipment = Equipment.DUMBBELL) = MotionResolver.resolve(name, e).id
        assertEquals("fly_bench", id("Dumbbell Flyes"))
        assertEquals("fly_bench", id("Dumbbell Flyes", Equipment.KETTLEBELL))
        assertEquals("fly_incline", id("Incline Cable Flye", Equipment.CABLE))
        assertEquals("fly_incline_twist", id("Incline Dumbbell Flyes - With A Twist"))
        assertEquals("fly_decline", id("Decline Dumbbell Flyes"))
        val decline = MotionEngine.pose(MotionLibrary.all.getValue("fly_decline"), 0f)
        assertEquals(true, decline.head.y > decline.hip.y)
        // Schrägbank: Die Hände enden rechts über dem Kopf, also schräg nach vorne oben.
        val incline = MotionEngine.pose(MotionLibrary.all.getValue("fly_incline"), 1f)
        assertEquals(true, incline.hand.y < incline.head.y && incline.hand.x > incline.head.x + 5f)
        // Einarmig hängt der freie Arm still nach unten.
        val single = MotionLibrary.all.getValue("fly_incline").copy(limbMode = LimbMode.SINGLE)
        assertEquals(MotionEngine.pose(single, 0f).farHand, MotionEngine.pose(single, 1f).farHand)
        assertEquals(true, MotionEngine.pose(single, 0f).let { it.farHand.y > it.farShoulder!!.y + 20f })
    }

    @Test fun limbModeFromGermanAndEnglishNames() {
        assertEquals(LimbMode.SINGLE, MotionResolver.limbModeOf("Kurzhantel-Curl einarmig"))
        assertEquals(LimbMode.SINGLE, MotionResolver.limbModeOf("One-Arm Dumbbell Row"))
        assertEquals(LimbMode.SINGLE, MotionResolver.limbModeOf("Single Arm Cable Crossover"))
        assertEquals(LimbMode.SINGLE, MotionResolver.limbModeOf("Single-Leg Leg Extension"))
        assertEquals(LimbMode.SINGLE, MotionResolver.limbModeOf("Beinpresse einbeinig"))
        assertEquals(LimbMode.ALTERNATING, MotionResolver.limbModeOf("Alternate Hammer Curl"))
        assertEquals(LimbMode.ALTERNATING, MotionResolver.limbModeOf("Bizepscurl abwechselnd"))
        assertEquals(LimbMode.ALTERNATING, MotionResolver.limbModeOf("Alternating Kettlebell Press"))
        assertEquals(LimbMode.BOTH, MotionResolver.limbModeOf("Kurzhantel-Curl beidarmig"))
        assertNull(MotionResolver.limbModeOf("Barbell Curl"))
        assertEquals(Limb.LEG, MotionResolver.limbOf("Single Leg Glute Bridge"))
        assertEquals(Limb.ARM, MotionResolver.limbOf("einarmiges Rudern"))
    }

    @Test fun resolveReadsVariantFromNameOrTakesItExplicitly() {
        assertEquals(LimbMode.SINGLE, MotionResolver.resolve("Dumbbell Curl einarmig", Equipment.DUMBBELL).limbMode)
        assertEquals(LimbMode.BOTH, MotionResolver.resolve("Dumbbell Curl", Equipment.DUMBBELL).limbMode)
        val alt = MotionResolver.resolve("Dumbbell Curl", Equipment.DUMBBELL, limbMode = LimbMode.ALTERNATING)
        assertEquals(LimbMode.ALTERNATING, alt.limbMode)
        assertEquals("curl", alt.id)
        // Maschinenmuster plus Variante.
        val m = MotionResolver.resolve("Leg Extension", Equipment.MACHINE, machinePattern = "leg_ext", limbMode = LimbMode.SINGLE)
        assertEquals("leg_ext", m.id)
        assertEquals(Limb.LEG, m.limbForMode)
        // Einbeinig im Namen betrifft die Beine, nicht die Arme.
        val rdl = MotionResolver.resolve("Single Leg Romanian Deadlift", Equipment.DUMBBELL)
        assertEquals(Limb.LEG, rdl.limbForMode)
    }

    @Test fun variantsLookClearlyDifferent() {
        val both = MotionResolver.resolve("Dumbbell Curl", Equipment.DUMBBELL)
        val single = MotionResolver.withLimbMode(both, LimbMode.SINGLE)
        val alt = MotionResolver.withLimbMode(both, LimbMode.ALTERNATING)
        val pb = MotionEngine.pose(both, 1f)
        val ps = MotionEngine.pose(single, 1f)
        val pa = MotionEngine.pose(alt, 1f)
        assertTrue(dist(pb.farHand, pb.hand) < 0.01f, "beidarmig: ferne Hand bewegt sich mit")
        assertTrue(dist(ps.farHand, ps.hand) > 8f, "einarmig: ferne Hand bleibt unten")
        assertTrue(dist(pa.farHand, pa.hand) > 8f, "abwechselnd: ferne Hand ist versetzt")
        // Abwechselnd: bei t = 0 ist die ferne Hand oben, bei t = 1 unten.
        val pa0 = MotionEngine.pose(alt, 0f)
        assertTrue(dist(pa0.farHand, MotionEngine.pose(both, 1f).hand) < 0.5f)
        // Einarmig: ferne Hand ruht immer an derselben Stelle.
        assertTrue(dist(MotionEngine.pose(single, 0f).farHand, ps.farHand) < 0.5f)
        // Zeichnung: abwechselnd zwei Kurzhanteln, einarmig eine.
        fun dumbbells(s: MotionSpec) = MotionEngine.frame(s, 0.5f).count { it is DrawItem.Seg && it.role == DrawRole.MACHINE_MOVING && abs(it.width - 1.0f) < 1e-3 }
        assertEquals(1, dumbbells(single))
        assertEquals(2, dumbbells(alt))
    }

    @Test fun frontViewVariants() {
        val base = MotionResolver.resolve("Dumbbell Lateral Raise", Equipment.DUMBBELL)
        assertEquals(MotionView.FRONT, base.view)
        val single = MotionEngine.pose(MotionResolver.withLimbMode(base, LimbMode.SINGLE), 1f)
        assertTrue(dist(single.farHand, single.hand) > 10f)
        val alt = MotionEngine.pose(MotionResolver.withLimbMode(base, LimbMode.ALTERNATING), 0f)
        assertTrue(alt.farHand.y < alt.hand.y - 10f, "abwechselnd: andere Seite ist oben")
    }

    @Test fun singleLegRestPoses() {
        // Einbeiniges Kreuzheben: freies Bein geht in Rumpfverlängerung nach hinten.
        val rdl = MotionEngine.pose(MotionResolver.resolve("Single Leg Romanian Deadlift", Equipment.DUMBBELL), 1f)
        assertTrue(rdl.farAnkle.x < rdl.hip.x - 15f && rdl.farAnkle.y < MotionEngine.FLOOR_Y - 10f)
        // Einbeiniger Beinstrecker: freies Bein bleibt in der Startposition.
        val le = MotionResolver.resolve("Single-Leg Leg Extension", Equipment.MACHINE, machinePattern = "leg_ext")
        assertTrue(dist(MotionEngine.pose(le, 1f).farAnkle, MotionEngine.pose(le, 0f).ankle) < 0.5f)
    }

    @Test fun benchExercisesNeedABench() {
        fun bench(name: String, eq: Equipment) = MotionResolver.benchFor(MotionResolver.resolve(name, eq))
        assertEquals(BenchType.FLAT, bench("Barbell Bench Press - Medium Grip", Equipment.BARBELL))
        assertEquals(BenchType.INCLINE, bench("Incline Dumbbell Press", Equipment.DUMBBELL))
        assertEquals(BenchType.DECLINE, bench("Decline Barbell Bench Press", Equipment.BARBELL))
        assertEquals(BenchType.SEATED, bench("Dumbbell Shoulder Press", Equipment.DUMBBELL))
        assertEquals(BenchType.INCLINE, bench("Incline Dumbbell Curl", Equipment.DUMBBELL))
        assertEquals(BenchType.PREACHER, bench("Preacher Curl", Equipment.BARBELL))
        assertEquals(BenchType.FLAT, bench("One-Arm Dumbbell Row", Equipment.DUMBBELL))
        assertEquals(BenchType.FLAT, bench("Dumbbell Flyes", Equipment.DUMBBELL))
        assertEquals(BenchType.INCLINE, bench("Incline Dumbbell Flyes", Equipment.DUMBBELL))
        assertEquals(BenchType.FLAT, bench("EZ-Bar Skullcrusher", Equipment.EZ_BAR))
        assertEquals(BenchType.FLAT, bench("Bench Dips", Equipment.BODYWEIGHT))
        assertEquals(BenchType.FLAT, bench("Barbell Hip Thrust", Equipment.BARBELL))
        assertEquals(BenchType.BOX, bench("Dumbbell Step Ups", Equipment.DUMBBELL))
        assertEquals(BenchType.FLAT, bench("Dumbbell Seated One-Leg Calf Raise", Equipment.DUMBBELL))
        assertEquals(BenchType.FLAT, bench("Concentration Curls", Equipment.DUMBBELL))
        assertEquals(BenchType.FLAT, bench("Straight-Arm Dumbbell Pullover", Equipment.DUMBBELL))
        // Ohne Bank:
        assertEquals(BenchType.NONE, bench("Barbell Curl", Equipment.BARBELL))
        assertEquals(BenchType.NONE, bench("Standing Military Press", Equipment.BARBELL))
        assertEquals(BenchType.NONE, bench("Barbell Glute Bridge", Equipment.BARBELL))
        assertEquals(BenchType.NONE, bench("Floor Press", Equipment.BARBELL))
        assertTrue(!MotionResolver.needsBench(MotionResolver.resolve("Chest Press", Equipment.MACHINE, machinePattern = "chest_press")))
        // Einarmiges Rudern auf der Bank ist von sich aus einarmig.
        assertEquals(LimbMode.SINGLE, MotionResolver.resolve("One-Arm Dumbbell Row", Equipment.DUMBBELL).limbMode)
    }

    @Test fun everyBenchPatternDrawsItsBench() {
        for (spec in MotionLibrary.all.values.filter { it.space == null && MotionResolver.needsBench(it) }) {
            assertTrue(spec.shapes.any { it.kind == ShapeKind.PAD && it.follow == Follow.NONE }, "${spec.id}: Bank fehlt in der Zeichnung")
        }
    }

    private fun catalog(): List<Map<String, String?>> {
        val text = File("../app/src/main/assets/machines.json").readText()
        return Regex("""\{\s*"id":\s*"([^"]+)",\s*"brand":\s*"([^"]+)",\s*"line":\s*"([^"]+)",\s*"type":\s*"[A-Z]+",\s*"model":\s*(null|"[^"]*")[\s\S]*?"pattern":\s*"([a-z_]+)"""")
            .findAll(text).map { m ->
                mapOf("id" to m.groupValues[1], "brand" to m.groupValues[2], "line" to m.groupValues[3],
                    "model" to m.groupValues[4].trim('"').takeIf { it != "null" }, "pattern" to m.groupValues[5])
            }.toList()
    }

    @Test fun onlyHoistRocItMachinesRock() {
        val machines = catalog()
        assertEquals(134, machines.size)
        for (m in machines) {
            val spec = assertNotNull(MotionLibrary.forPattern(m["pattern"]), m["id"])
            if (m["brand"] != "Hoist") assertNull(spec.rock, "${m["id"]} darf nicht schaukeln")
        }
        val rocking = machines.filter { it["brand"] == "Hoist" && MotionLibrary.forPattern(it["pattern"])!!.rock != null }
        assertEquals(19, rocking.size, "alle ROC-IT-Geräte außer Rumpfrotation, Bauch, Ab- und Adduktoren")
    }

    @Test fun everyMachineHasAModelCode() {
        val missing = catalog().filter { it["model"].isNullOrBlank() }.map { it["id"] }
        if (missing.isNotEmpty()) fail("ohne Modell: $missing")
    }

    @Test fun rockMovesSeatAndBodyButNotTheStack() {
        val spec = MotionLibrary.all.getValue("hoist_chest_press")
        val a = MotionEngine.pose(spec, 0f)
        val b = MotionEngine.pose(spec, 1f)
        // Zurücklehnen: Schulter wandert nach hinten (links).
        assertTrue(b.shoulder.x < a.shoulder.x - 4f)
        fun machine(t: Float) = MotionEngine.frame(spec, t).filter { it.role == DrawRole.MACHINE || it.role == DrawRole.MACHINE_MOVING }
        val pads0 = machine(0f).filterIsInstance<DrawItem.Seg>().filter { it.width >= 3.2f }
        val pads1 = machine(1f).filterIsInstance<DrawItem.Seg>().filter { it.width >= 3.2f }
        assertTrue(pads0.zip(pads1).any { (p, q) -> abs(p.x2 - q.x2) > 2f }, "Rückenpolster schaukelt mit")
        // Gleiches Muster ohne Schaukel bewegt den Rumpf nicht.
        val plain = MotionLibrary.all.getValue("chest_press")
        assertTrue(abs(MotionEngine.pose(plain, 0f).shoulder.x - MotionEngine.pose(plain, 1f).shoulder.x) < 0.01f)
        // Lat Pulldown: Start vorgeneigt, Ende aufrecht.
        val pd = MotionLibrary.all.getValue("hoist_pulldown")
        assertTrue(MotionEngine.pose(pd, 0f).shoulder.x > MotionEngine.pose(pd, 1f).shoulder.x + 2f)
    }
}

class GymFitTest {
    @kotlin.test.Test
    fun benchExercisesNeedBenchInGym() {
        val noBench = setOf(de.gymtracker.core.model.Equipment.BARBELL, de.gymtracker.core.model.Equipment.DUMBBELL)
        val r = MotionResolver
        kotlin.test.assertFalse(r.fitsGym("Barbell Bench Press - Medium Grip", de.gymtracker.core.model.Equipment.BARBELL, noBench))
        kotlin.test.assertTrue(r.fitsGym("Barbell Bench Press - Medium Grip", de.gymtracker.core.model.Equipment.BARBELL, noBench + de.gymtracker.core.model.Equipment.BENCH))
        kotlin.test.assertTrue(r.fitsGym("Barbell Squat", de.gymtracker.core.model.Equipment.BARBELL, noBench))
        kotlin.test.assertFalse(r.fitsGym("Barbell Squat", de.gymtracker.core.model.Equipment.CABLE, noBench))
    }

    @Test fun sideBendAndDragonFlagResolveByNameInBothLanguages() {
        fun id(name: String, eq: de.gymtracker.core.model.Equipment) = MotionResolver.resolve(name, eq).id
        val bw = de.gymtracker.core.model.Equipment.BODYWEIGHT
        assertEquals("side_bend_45", id("45° Hyperextension Side Bend", bw))
        assertEquals("side_bend_45", id("Seitliches Rumpfheben an der 45°-Bank", bw))
        assertEquals("side_bend_45_plate", id("45° Hyperextension Side Bend with Plate", de.gymtracker.core.model.Equipment.OTHER))
        assertEquals("side_bend_45_plate", id("Seitliches Rumpfheben an der 45°-Bank mit Hantelscheibe", de.gymtracker.core.model.Equipment.OTHER))
        assertEquals("side_bend_45_db", id("45° Hyperextension Side Bend with Dumbbell", de.gymtracker.core.model.Equipment.DUMBBELL))
        assertEquals("side_bend_45_db", id("Seitliches Rumpfheben an der 45°-Bank mit Kurzhantel", de.gymtracker.core.model.Equipment.DUMBBELL))
        assertEquals("dragon_flag_tuck", id("Dragon Flag – Level 1: Tuck (Dragonfly)", bw))
        assertEquals("dragon_flag_tuck", id("Dragon Flag – Stufe 1: Tuck, Beine angewinkelt (Dragonfly)", bw))
        assertEquals("dragon_flag_one_leg", id("Dragon Flag – Level 2: One Leg Extended (Dragonfly)", bw))
        assertEquals("dragon_flag_one_leg", id("Dragon Flag – Stufe 2: ein Bein gestreckt (Dragonfly)", bw))
        assertEquals("dragon_flag_negative", id("Dragon Flag – Level 3: Negative (Dragonfly)", bw))
        assertEquals("dragon_flag_negative", id("Dragon Flag – Stufe 3: Negativ, nur ablassen (Dragonfly)", bw))
        assertEquals("dragon_flag", id("Dragon Flag – Stufe 4: voll gestreckt (Dragonfly)", bw))
        // Das Gewicht steckt im Muster: Scheibe und Kurzhantel bleiben erhalten.
        assertEquals(Prop.PLATE, MotionResolver.resolve("Seitliches Rumpfheben an der 45°-Bank mit Hantelscheibe", de.gymtracker.core.model.Equipment.OTHER).prop)
        assertEquals(Prop.DUMBBELL, MotionResolver.resolve("Seitliches Rumpfheben an der 45°-Bank mit Kurzhantel", de.gymtracker.core.model.Equipment.DUMBBELL).prop)
        // Dragon Flag braucht die Flachbank, das Rumpfheben die 45°-Bank (keine eigene Hantelbank).
        assertTrue(MotionResolver.needsBench(MotionResolver.resolve("Dragon Flag", bw)))
    }

    @Test
    fun crossoverDrawsBothBarsInFrontOfTheBody() {
        val items = MotionEngine.frame(MotionLibrary.all.getValue("gym_chest_crossover"), 0f)
        val lastBody = items.indexOfLast { it.role == DrawRole.BODY }
        val bars = items.drop(lastBody + 1).filterIsInstance<DrawItem.Seg>().filter { it.role == DrawRole.MACHINE_MOVING }
        assertTrue(bars.any { it.x2 < 40f })
        assertTrue(bars.any { it.x2 > 60f })
    }
}
