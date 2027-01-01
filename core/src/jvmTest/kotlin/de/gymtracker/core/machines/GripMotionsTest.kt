package de.gymtracker.core.machines

import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripHandle
import de.gymtracker.core.catalog.GripHold
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.model.Equipment
import java.io.File
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GripMotionsTest {
    private class Case(val type: String, val motion: String, val equipment: Equipment, val option: String = "", val mode: LimbMode = LimbMode.BOTH)

    private val cases = listOf(
        Case("lat_pulldown", "pulldown", Equipment.CABLE), Case("lat_pulldown", "hoist_pulldown", Equipment.MACHINE), Case("lat_pulldown", "hoist_plate_pulldown", Equipment.MACHINE),
        Case("lat_pulldown", "pulldown", Equipment.CABLE, "Einarmig", LimbMode.SINGLE),
        Case("pullup", "pullup", Equipment.BODYWEIGHT), Case("pullup", "assist_dip_chin", Equipment.MACHINE), Case("pullup", "pullup", Equipment.OTHER, "Einarmig", LimbMode.SINGLE),
        Case("cable_row", "cable_row", Equipment.CABLE), Case("cable_row", "cable_row", Equipment.CABLE, "Einarmig", LimbMode.SINGLE),
        Case("bench", "bench", Equipment.BARBELL), Case("bench", "bench", Equipment.SMITH_MACHINE), Case("bench", "bench", Equipment.DUMBBELL), Case("decline_bench", "bench_decline", Equipment.BARBELL),
        Case("decline_bench", "bench_decline", Equipment.SMITH_MACHINE), Case("decline_bench", "bench_decline", Equipment.DUMBBELL),
        Case("incline_bench", "incline_bench", Equipment.BARBELL), Case("incline_bench", "incline_bench", Equipment.DUMBBELL),
        Case("overhead_press", "overhead_press", Equipment.DUMBBELL), Case("overhead_press", "overhead_press", Equipment.DUMBBELL, "Kurzhantel · Sitzend"),
        Case("curl", "curl", Equipment.BARBELL), Case("curl", "curl", Equipment.EZ_BAR),
        Case("pushup", "pushup", Equipment.BODYWEIGHT), Case("pushup", "pushup_hands_up", Equipment.BODYWEIGHT, "Hände erhöht"), Case("pushup", "pushup_feet_up", Equipment.BODYWEIGHT, "Füße erhöht"), Case("pushup", "pushup_dumbbell", Equipment.BODYWEIGHT, "Auf Kurzhantel"),
        Case("pushdown", "pushdown", Equipment.CABLE),
    )

    private fun spec(c: Case, g: Grip): MotionSpec {
        val base = MotionResolver.withProp(MotionLibrary.all.getValue(c.motion), c.equipment)
        return GripMotions.apply(c.type, if (c.mode == LimbMode.BOTH) base else MotionResolver.withLimbMode(base, c.mode), c.equipment, c.option, g)
    }

    private val grips = GripWidth.entries.map { Grip(width = it) } + GripHold.entries.map { Grip(hold = it) } + GripHandle.entries.map { Grip(handle = it) } +
        GripWidth.entries.flatMap { w -> GripHandle.entries.map { Grip(w, GripHold.UNDER, it) } }

    @Test fun everyGripStaysInTheCanvasWithPlausibleArms() {
        for (c in cases) for (g in grips) {
            // Griffstücke gibt es nur am Kabel und an der Klimmzugstange.
            if (g.handle != null && c.type !in setOf("lat_pulldown", "cable_row", "pushdown") && !(c.type == "pullup" && g.handle == GripHandle.V_BAR)) continue
            val s = spec(c, g)
            assertEquals(c.motion, s.id)
            for (i in 0..10) {
                val p = MotionEngine.pose(s, i / 10f)
                if (s.view != MotionView.SIDE) {
                    // Von vorn und oben sind Arme perspektivisch verkürzt, aber nie länger als in echt.
                    assertTrue(hypot(p.shoulder.x - p.elbow.x, p.shoulder.y - p.elbow.y) < 12f, "${c.type} ${c.option} ${g.germanText}: Oberarm")
                    assertTrue(hypot(p.hand.x - p.elbow.x, p.hand.y - p.elbow.y) < 12f, "${c.type} ${c.option} ${g.germanText}: Unterarm ${i} ${hypot(p.hand.x - p.elbow.x, p.hand.y - p.elbow.y)}")
                }
                for (d in MotionEngine.frame(s, i / 10f)) {
                    val pts = when (d) {
                        is DrawItem.Seg -> listOf(Pt(d.x1, d.y1), Pt(d.x2, d.y2))
                        is DrawItem.Dot -> listOf(Pt(d.x - d.r, d.y - d.r), Pt(d.x + d.r, d.y + d.r))
                        is DrawItem.Oval -> emptyList()
                    }
                    for (q in pts) assertTrue(q.x in -1f..101f && q.y in -1f..76f, "${c.type} ${c.option} ${g.germanText}: $d")
                }
            }
        }
    }

    @Test fun declineBenchKeepsTheHeadBelowTheHip() {
        for (c in cases.filter { it.type == "decline_bench" }) for (g in grips.filter { it.handle == null }) {
            val p = MotionEngine.pose(spec(c, g), 0f)
            assertTrue(p.head.y > p.hip.y + 5f, "${c.equipment} ${g.germanText}")
        }
    }

    @Test fun widthMovesTheHandsAndNoGripChangesNothing() {
        val c = cases.first()
        val hands = GripWidth.entries.map { MotionEngine.pose(spec(c, Grip(width = it)), 0f).hand.x }
        assertEquals(hands.sorted().distinct(), hands)
        assertEquals(MotionLibrary.all.getValue("pulldown").view, spec(c, Grip.NONE).view)
    }

    /** Kontaktbogen zur Sichtprüfung: GRIP_SHEET=1. */
    @Test fun renderGripSheet() {
        if (System.getenv("GRIP_SHEET") == null) return
        val show = cases.mapIndexed { i, c ->
            val g = when (c.type) {
                "overhead_press" -> Grip(hold = GripHold.NEUTRAL)
                "pushdown" -> Grip(handle = GripHandle.ROPE)
                "pullup" -> if (i == 5) Grip(handle = GripHandle.V_BAR) else Grip(if (i % 2 == 0) GripWidth.WIDE else GripWidth.MEDIUM, GripHold.OVER)
                else -> if (c.equipment == Equipment.DUMBBELL) Grip(hold = GripHold.NEUTRAL) else Grip(if (i % 2 == 0) GripWidth.WIDE else GripWidth.NARROW)
            }
            spec(c, g).let { it.copy(id = "${c.type} ${c.equipment} ${c.option} ${g.germanText}") }
        }
        renderSheet(show.take(12), File("build/grip-1.png"))
        renderSheet(show.drop(12), File("build/grip-2.png"))
        renderSheet(GripHandle.entries.map { h -> spec(cases.first(), Grip(handle = h)).let { it.copy(id = h.name) } } + spec(cases[7], Grip(handle = GripHandle.V_BAR)), File("build/grip-3.png"))
    }
}
