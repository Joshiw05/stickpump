package de.gymtracker.core.machines

import de.gymtracker.core.catalog.Grip
import de.gymtracker.core.catalog.GripHandle
import de.gymtracker.core.catalog.GripHold
import de.gymtracker.core.catalog.GripWidth
import de.gymtracker.core.machines.MotionEngine.FLOOR_Y
import de.gymtracker.core.machines.MotionEngine.FOREARM
import de.gymtracker.core.machines.MotionEngine.UPPER_ARM
import de.gymtracker.core.model.Equipment

/**
 * Animation passend zum gewählten Griff. Die Griffweite sieht man nur von vorn (Latzug, Klimmzug, Drücken, Curl,
 * Liegestütz) oder von oben (Rudern am Kabel), deshalb wechselt die Ansicht, sobald ein Griff gewählt ist.
 * Die id bleibt gleich: Bewegungsmuster, Bank und Hauptübung ändern sich durch den Griff nicht.
 */
object GripMotions {
    fun apply(type: String, spec: MotionSpec, equipment: Equipment, option: String, grip: Grip): MotionSpec {
        if (grip.isEmpty) return spec
        val single = spec.limbMode == LimbMode.SINGLE
        val dx = handOffset(grip)
        val s = when (type) {
            "lat_pulldown" -> pulldown(spec, dx, single)
            "pullup" -> pullup(spec, dx, assisted = spec.id == "assist_dip_chin", bar = if (grip.handle == GripHandle.V_BAR) BAR_Y - 5f else BAR_Y)
            "cable_row" -> cableRow(spec, dx, single)
            "bench", "decline_bench" -> bench(spec, if ("Enger Griff" in option && grip.width == null) (if (grip.hold == GripHold.NEUTRAL) -4.5f else -2.5f) else dx, equipment).let { if (type == "decline_bench") decline(it) else it }
            "incline_bench" -> incline(spec, dx, equipment)
            // Mit Kurzhanteln ist Sitzen der Normalfall.
            "overhead_press" -> overhead(spec, seated = "Sitzend" in option || equipment == Equipment.DUMBBELL && "Stehend" !in option)
            "curl" -> curl(spec, dx)
            "pushup" -> pushup(spec, dx)
            else -> spec
        }
        return s.copy(handle = grip.handle ?: s.handle, hold = grip.hold)
    }

    /** Seitlicher Abstand der Hand von der Schulter; ohne gewählte Weite so, wie man den Griff üblicherweise hält. */
    private fun handOffset(g: Grip): Float = when (g.width) {
        GripWidth.NARROW -> -4.5f
        GripWidth.MEDIUM -> 2f
        GripWidth.WIDE -> 9f
        null -> when (g.handle) {
            GripHandle.WIDE_BAR -> 9f
            GripHandle.V_BAR -> -5.5f
            GripHandle.ROPE -> -4.5f
            GripHandle.MAG, GripHandle.SINGLE -> -1f
            else -> if (g.hold == GripHold.UNDER) 0f else 2f
        }
    }

    private enum class Bend { OUT, DOWN }

    /** Ellbogen (relativ zur Schulter) zur Handposition [hand]: nach außen oder nach unten gebeugt. */
    private fun elbow(hand: Pt, bend: Bend): Pt {
        val o = Pt(0f, 0f)
        val a = MotionEngine.ik(o, hand, UPPER_ARM, FOREARM, 1).first
        val b = MotionEngine.ik(o, hand, UPPER_ARM, FOREARM, -1).first
        return if (bend == Bend.OUT) (if (a.x >= b.x) a else b) else (if (a.y >= b.y) a else b)
    }

    private fun MotionSpec.front(hip: Pt, a: Pt, b: Pt, bendA: Bend = Bend.OUT, bendB: Bend = Bend.DOWN) = copy(
        view = MotionView.FRONT, hip = hip, hipB = null, hipMid = null, torsoB = null, handA = a, handB = b, handMid = null,
        elbowA = elbow(a, bendA), elbowB = elbow(b, bendB), footMid = null, farFoot = null, rock = null, stackRope = null,
        cableAnchor = null, leverPivot = null, shapes = emptyList(), propAtHip = false,
    )

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 2.2f, follow: Follow = Follow.NONE) = MotionShape(ShapeKind.LINE, x1, y1, x2, y2, follow, w)
    private fun pad(x1: Float, y1: Float, x2: Float, y2: Float, follow: Follow = Follow.NONE, front: Boolean = false) =
        MotionShape(ShapeKind.PAD, x1, y1, x2, y2, follow, 3.4f, front = front)

    private val REST = Pt(-1f, 17f)

    private fun pulldown(spec: MotionSpec, dx: Float, single: Boolean): MotionSpec {
        val x = if (single) 2f else dx
        // Hebelgerät mit Scheiben: Griffe hängen an Armen vom Drehpunkt oben, kein Seil.
        val lever = spec.id == "hoist_plate_pulldown"
        return spec.front(Pt(50f, 51f), Pt(x, -20f), Pt(x, 0f)).copy(
            kneeA = Pt(2.5f, 5f), footA = Pt(2.5f, 15f), footB = Pt(2.5f, 15f), restHand = REST.takeIf { single },
            handleTop = Pt(if (single) 60.5f else 50f, 3f).takeIf { !lever },
            shapes = listOf(pad(42f, 54.5f, 58f, 54.5f), line(50f, 56f, 50f, FLOOR_Y), pad(40f, 51.5f, 60f, 51.5f, front = true)) +
                if (lever) listOf(
                    line(24f, 3f, 76f, 3f), line(24f, 3f, 24f, FLOOR_Y), line(76f, 3f, 76f, FLOOR_Y),
                    MotionShape(ShapeKind.LINK, 60f, 3f, 0f, 0f, Follow.HAND, 1.8f, mirror = true),
                    MotionShape(ShapeKind.DOT, 24f, 50f, width = 6f), MotionShape(ShapeKind.DOT, 76f, 50f, width = 6f),
                ) else listOf(line(50f, 3f, 88f, 3f), line(94f, 3f, 88f, 3f)),
            stackX = if (lever) null else 88f,
        )
    }

    private const val BAR_Y = 12f

    private fun pullup(spec: MotionSpec, dx: Float, assisted: Boolean, bar: Float): MotionSpec {
        val single = spec.limbMode == LimbMode.SINGLE
        val x = if (single) 0f else dx
        return spec.front(Pt(50f, 52f), Pt(x, -20f), Pt(if (single) 3.5f else x, -1f)).copy(
            hipB = Pt(50f, 33f), kneeA = Pt(1.2f, 11f), footA = Pt(1.2f, 14f), footB = Pt(1.2f, 14f), restHand = REST.takeIf { single },
            shapes = listOf(line(18f, bar, 82f, bar, 2.2f), line(18f, bar, 18f, FLOOR_Y), line(82f, bar, 82f, FLOOR_Y)) +
                if (assisted) listOf(pad(41f, 66.5f, 59f, 66.5f, Follow.HIP)) else emptyList(),
            stackX = if (assisted) 92f else null,
        )
    }

    private fun cableRow(spec: MotionSpec, dx: Float, single: Boolean): MotionSpec {
        val a = Pt(if (single) 0f else dx, -19.5f)
        val b = Pt(if (single) 0f else dx, -3f)
        return spec.copy(
            view = MotionView.TOP, focus = Focus.ARM, torso = 0f, torsoB = null, handA = a, handB = b, handMid = null,
            elbowA = elbow(a, Bend.OUT), elbowB = elbow(b, Bend.DOWN), torsoWorks = true, stackX = null, stackRope = null,
            shapes = emptyList(), topStack = Pt(50f, 7f), handleTop = Pt(50f, 14f), cableAnchor = null,
        )
    }

    private val BENCH = listOf(pad(41f, 50.5f, 59f, 50.5f), line(43f, 52f, 43f, FLOOR_Y, 1.8f), line(57f, 52f, 57f, FLOOR_Y, 1.8f))
    /** Führungsschienen der Multipresse. */
    private const val RAIL = 21f
    private val RAILS = listOf(line(50f - RAIL, 4f, 50f - RAIL, FLOOR_Y), line(50f + RAIL, 4f, 50f + RAIL, FLOOR_Y), line(50f - RAIL, 4f, 50f + RAIL, 4f))

    /** Ketten an beiden Enden der Stange. */
    private val CHAINS = listOf(
        MotionShape(ShapeKind.LINK, 78f, FLOOR_Y - 0.8f, 78f, 0f, Follow.HAND_Y, 1.7f, mirror = true, chain = true),
        MotionShape(ShapeKind.DOT, 78f, FLOOR_Y - 1.2f, width = 1.7f, mirror = true), MotionShape(ShapeKind.DOT, 80.5f, FLOOR_Y - 0.9f, width = 1.3f, mirror = true),
    )

    private val BENCH_EXTRAS = mapOf(
        "bench_chains" to CHAINS,
        // Brett auf der Brust, auf dem die Stange stoppt.
        "bench_board" to listOf(MotionShape(ShapeKind.PAD, 44f, 40.6f, 56f, 40.6f, width = 5.4f, front = true)),
        // Ständer mit Ablagen, auf denen die Stange unten liegt.
        "bench_pin" to listOf(line(29.5f, 8f, 29.5f, FLOOR_Y), line(70.5f, 8f, 70.5f, FLOOR_Y), line(29.5f, 43.4f, 34f, 43.4f), line(70.5f, 43.4f, 66f, 43.4f)),
    )

    /** Obere Handposition: An der Stange bleibt die Griffweite gleich, Kurzhanteln kommen oben zusammen. */
    private fun top(dx: Float, e: Equipment) = if (e == Equipment.DUMBBELL || e == Equipment.KETTLEBELL) Pt(minOf(dx, 7f), -20f) else Pt(dx, -19.5f)

    private fun propFor(spec: MotionSpec, e: Equipment) = when (e) {
        Equipment.DUMBBELL -> Prop.DUMBBELL
        Equipment.EZ_BAR -> Prop.EZ_BAR
        Equipment.BARBELL, Equipment.SMITH_MACHINE -> Prop.BARBELL
        else -> spec.prop
    }

    /** Vom Fußende gesehen, wie die Fliegenden auf der Bank. */
    private fun bench(spec: MotionSpec, dx: Float, e: Equipment) =
        spec.front(Pt(50f, 46f), Pt(dx, -5f), top(dx, e), Bend.OUT, Bend.OUT).let {
            // Eng gegriffen bleiben die Ellbogen unten am Körper.
            if (dx < 0f) it.copy(handA = Pt(dx, -4f), elbowA = Pt(2.5f, 5f)) else it
        }.let {
            when (spec.id) {
                // Zum Hals: Ellbogen weit ab auf Schulterhöhe, die Stange kommt tiefer.
                "bench_guillotine" -> it.copy(handA = Pt(dx, -2.5f), elbowA = Pt(maxOf(dx, 0f) * 0.35f + 11f, 0.5f))
                "bench_board" -> Pt(dx, -10f).let { a -> it.copy(handA = a, elbowA = if (dx < 0f) Pt(4f, 0.5f) else elbow(a, Bend.OUT)) }
                else -> it
            }
        }.copy(
            lying = true, kneeA = Pt(9f, -3f), footA = Pt(13f, 19f), footB = Pt(13f, 19f), stackX = null,
            shapes = BENCH + (if (e == Equipment.SMITH_MACHINE) RAILS else emptyList()) + BENCH_EXTRAS[spec.id].orEmpty(),
            prop = propFor(spec, e), railX = RAIL.takeIf { e == Equipment.SMITH_MACHINE },
        )

    /** Negativbank vom Kopfende wie bei den Fliegenden: Kopf unten, Hüfte oben, Füße unter der Rolle. */
    private fun decline(flat: MotionSpec) = MotionLibrary.all.getValue("fly_decline").let { d ->
        flat.copy(lying = false, hip = d.hip, lean = d.lean, kneeA = d.kneeA, footA = d.footA, footB = d.footB, shapes = d.shapes + (flat.shapes - BENCH.toSet()))
    }

    /** Von vorn: die Schräglage verkürzt den Rumpf. */
    private fun incline(spec: MotionSpec, dx: Float, e: Equipment) =
        spec.front(Pt(50f, 53f), Pt(dx, 0f), top(dx, e), Bend.DOWN, Bend.OUT).copy(
            rock = Rock(Pt(50f, 53f), 38f, 38f), kneeA = Pt(5f, 4f), footA = Pt(6f, 14f), footB = Pt(6f, 14f), stackX = null,
            shapes = listOf(pad(44f, 32f, 56f, 32f), pad(44f, 40f, 56f, 40f), pad(42f, 56.5f, 58f, 56.5f), line(50f, 58f, 50f, FLOOR_Y)) + if (e == Equipment.SMITH_MACHINE) RAILS else emptyList(),
            prop = propFor(spec, e), railX = RAIL.takeIf { e == Equipment.SMITH_MACHINE },
        )

    private fun overhead(spec: MotionSpec, seated: Boolean): MotionSpec {
        val a = Pt(3.5f, -3f)
        val b = Pt(0.5f, -20.5f)
        return if (seated) spec.front(Pt(50f, 52f), a, b, Bend.OUT, Bend.OUT).copy(
            kneeA = Pt(2f, 6f), footA = Pt(2f, 15f), footB = Pt(2f, 15f), stackX = null, restHand = REST,
            shapes = listOf(pad(42f, 55.5f, 58f, 55.5f), line(44f, 57f, 44f, FLOOR_Y, 1.8f), line(56f, 57f, 56f, FLOOR_Y, 1.8f)),
        ) else spec.front(Pt(50f, 44f), a, b, Bend.OUT, Bend.OUT).copy(
            kneeA = Pt(1.5f, 15f), footA = Pt(2.5f, 29.5f), footB = Pt(2.5f, 29.5f), stackX = null, floorY = 73.5f, restHand = REST,
        )
    }

    private fun curl(spec: MotionSpec, dx: Float): MotionSpec {
        val x = dx.coerceIn(-4.5f, 7f)
        val pin = Pt(1.5f, 10.8f)
        return spec.front(Pt(50f, 38f), Pt(x, 19.5f), Pt(x, 1.5f)).copy(
            elbowA = pin, elbowB = pin, kneeA = Pt(1.5f, 15f), footA = Pt(2.5f, 29.5f), footB = Pt(2.5f, 29.5f), stackX = null,
        )
    }

    /** Schräg von oben: Körper und Handabstand sind zugleich zu sehen. */
    private fun pushup(spec: MotionSpec, dx: Float) = spec.copy(prone = spec.prone?.copy(width = 7.5f + dx))
}
