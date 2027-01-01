package de.gymtracker.core.machines

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Übungen mit Drehung oder Seitlage als räumliche Figur ([Space]). Blickt die Figur nach rechts, zeigt ihre rechte Seite zum Betrachter;
 * blickt sie zum Betrachter, liegt ihre rechte Seite links im Bild.
 */
internal object SpaceMotions {
    private val X = P3(1f, 0f, 0f)
    private val Y = P3(0f, 1f, 0f)
    private val Z = P3(0f, 0f, 1f)
    private val DOWN = Y * -1f
    private fun v(x: Number, y: Number, z: Number = 0f) = P3(x.toFloat(), y.toFloat(), z.toFloat())
    private fun rad(d: Float) = d * PI.toFloat() / 180f
    /** Richtung in der Bildebene, 0 = rechts, 90 = oben. */
    private fun dir(deg: Float, z: Float = 0f) = v(cos(rad(deg)), sin(rad(deg)), z).unit()
    private fun P3.turn(axis: P3, deg: Float): P3 {
        val k = axis.unit(); val c = cos(rad(deg)); val s = sin(rad(deg))
        return this * c + k.cross(this) * s + k * (k.dot(this) * (1f - c))
    }

    /** Ziel einer Hand oder eines Fußes und die Richtung, in die Ellbogen oder Knie zeigen. */
    private class Reach(val to: P3, val pole: P3? = null)

    /** Rumpf einer Haltung mit den Ansatzpunkten der Gliedmaßen. */
    private class Trunk(val hip: P3, spine: P3, val hipR: P3, shR: P3 = hipR, val curl: Float = 0f) {
        val u = spine.unit()
        val r = (shR - u * shR.dot(u)).unit()
        val front = u.cross(r)
        val belly = u.cross((hipR - u * hipR.dot(u)).unit())
        val chest = hip + u * sqrt(MotionEngine.TORSO_LEN * MotionEngine.TORSO_LEN - 4f * curl * curl)
        fun hipOf(side: Int) = hip + hipR.unit() * (4.2f * side)
        fun shoulderOf(side: Int) = chest + r * (7.5f * side)
        /** Punkt an der Brust: nach rechts, nach vorn, Richtung Kopf. */
        fun at(right: Float, fwd: Float, up: Float) = chest + r * right + front * fwd + u * up
        fun leg(side: Int, thigh: P3, shin: P3) = Reach(hipOf(side) + thigh.unit() * 15f + shin.unit() * 15f, thigh)
        fun arm(side: Int, upper: P3, fore: P3) = Reach(shoulderOf(side) + upper.unit() * 11f + fore.unit() * 11f, upper)
        /** Hand am Hinterkopf, Ellbogen zur Seite und etwas nach vorn. */
        fun elbowOf(side: Int, hand: Reach) = SpaceEngine.ik(shoulderOf(side), hand.to, hand.pole!!, MotionEngine.UPPER_ARM, MotionEngine.FOREARM).first
        fun atHead(side: Int, fwd: Float = 0.5f) = Reach(at(4.5f * side, -1.5f, 7f), r * side.toFloat() + front * fwd)
        /** Rechter Ellbogen vor dem Bauch, Hand am Kopf: so kommt er beim Eindrehen ans linke Knie. */
        fun across() = arm(1, front * 0.75f - u * 0.65f - r * 0.3f, u * 0.9f - front * 0.45f)
        fun stance(armR: Reach, armL: Reach, legR: Reach, legL: Reach, load: P3? = null) =
            Stance(hip, u, hipR, r, armR.to, armL.to, legR.to, legL.to, armR.pole, armL.pole, legR.pole, legL.pole, curl, load)
    }

    /** Seitenverkehrte Haltung, gespiegelt an der Ebene quer zu [axis]. */
    private fun Stance.mirrored(axis: P3): Stance {
        fun m(p: P3) = p - axis * (2f * p.dot(axis))
        return Stance(
            m(hip), m(spine), m(hipR) * -1f, m(shR) * -1f, m(handL), m(handR), m(footL), m(footR),
            elbowL?.let(::m), elbowR?.let(::m), kneeL?.let(::m), kneeR?.let(::m), curl, load?.let(::m),
        )
    }

    private fun bar(a: P3, b: P3, w: Float, moves: Boolean = false, bias: Float = 0f) = Solid(a, b, w, moves, bias)
    private fun ball(a: P3, r: Float, moves: Boolean = false, bias: Float = 0f) = Solid(a, null, r, moves, bias)

    private fun spec(id: String, space: Space, prop: Prop = Prop.NONE, millis: Int = 2800, stackX: Float? = null, focus: Focus = Focus.TORSO) = MotionSpec(
        id = id, view = MotionView.FRONT, focus = focus, hip = Pt(50f, 38f), handA = Pt(4f, 20f), handB = Pt(4f, 8f), footA = Pt(2f, 29f), footB = Pt(2f, 29f),
        stackX = stackX, prop = prop, space = space, tempo = if (space.loop) MotionEngine.DEFAULT_TEMPO.copy(millis = millis) else MotionEngine.DEFAULT_TEMPO,
    )

    private val MAT = Pt(43f, 13f)
    private fun floor(keys: List<Stance>, loop: Boolean, hold: Hold = Hold.NONE, yaw: Float = 12f, gear: (Body3) -> List<Solid> = { emptyList() }) =
        Space(keys, yaw = yaw, pitch = 24f, at = Pt(50f, 60f), loop = loop, hold = hold, mat = MAT, gear = gear)

    fun build(): List<MotionSpec> = supine() + sideLying() + seated() + cables() + standing()

    private fun supine(): List<MotionSpec> = buildList {
        /** Rückenlage mit dem Kopf links: Oberkörper um [lift] Grad gehoben und um [twist] eingedreht (+ = rechter Ellbogen kommt hoch). */
        fun lying(lift: Float, twist: Float, curl: Float, x: Float = 6f, hip: P3 = v(x, 3.6f)) =
            dir(180f - lift).let { Trunk(hip, it, Z, Z.turn(it, twist), curl) }

        val bike = lying(40f, 42f, 3.5f).run { stance(across(), atHead(-1, -0.2f), leg(1, dir(14f), dir(12f)), leg(-1, dir(112f), dir(-12f))) }
        val mid = lying(38f, 0f, 3.5f).run { stance(atHead(1), atHead(-1), leg(1, dir(64f), dir(-4f)), leg(-1, dir(64f), dir(-4f))) }
        add(spec("bicycle_crunch", floor(listOf(bike, mid, bike.mirrored(Z), mid), loop = true).let { Space(it.keys, yaw = it.yaw, pitch = it.pitch, at = it.at, loop = true, flow = true, mat = it.mat) }, millis = 3000))

        // Crunch: der Rücken rollt sich ein, bis die Brust zu den Knien kommt; mit Zusatzgewicht liegt eine Scheibe vor der Brust.
        run {
            fun key(lift: Float, curl: Float, plate: Boolean) = lying(lift, 0f, curl).run {
                fun hand(side: Int) = if (plate) Reach(at(2.5f * side, 6.5f, -4f), r * side.toFloat() - u * 0.6f) else atHead(side, if (lift > 30f) 2f else 0.5f)
                stance(hand(1), hand(-1), leg(1, dir(64f), dir(-74f)), leg(-1, dir(64f), dir(-74f)))
            }
            add(spec("floor_crunch", floor(listOf(key(4f, 0f, false), key(62f, 6f, false)), loop = false)))
            add(spec("floor_crunch_plate", floor(listOf(key(4f, 0f, true), key(62f, 6f, true)), loop = false, hold = Hold.BOTH), Prop.PLATE))
        }
        // Diagonaler Crunch: aus der Rückenlage abwechselnd zur anderen Seite eindrehen, Knie und Ellbogen kommen sich entgegen.
        run {
            val flat = lying(6f, 0f, 0f).run { stance(atHead(1), atHead(-1), leg(1, dir(52f), dir(-50f)), leg(-1, dir(52f), dir(-50f))) }
            val turn = lying(42f, 45f, 4f).run { stance(across(), atHead(-1, 0f), leg(1, dir(52f), dir(-50f)), leg(-1, dir(100f), dir(-20f))) }
            add(spec("crunch_cross", floor(listOf(flat, turn, flat, turn.mirrored(Z)), loop = true), millis = 4800))
        }
        // Negativbank: aufrollen und dabei abwechselnd eindrehen, Füße unter der Rolle.
        run {
            val hip = v(10, 24)
            val legs = Reach(v(27, 16.5f, 4)) to Reach(v(27, 16.5f, -4))
            val flat = lying(-15f, 0f, 0f, hip = hip).run { stance(atHead(1), atHead(-1), legs.first, legs.second) }
            val turn = lying(45f, 48f, 4f, hip = hip).run { stance(across(), atHead(-1, 0f), legs.first, legs.second) }
            val bench = listOf(
                bar(v(-29, 8.6f, -3), v(13, 20, -3), 3.6f, bias = -9f), bar(v(-29, 8.6f, 3), v(13, 20, 3), 3.6f, bias = -9f), bar(v(-24, 8), v(-24, 0), 2f, bias = -9f),
                bar(v(11, 18), v(11, 0), 2f, bias = -9f), bar(v(11, 17), v(27, 20), 1.8f, bias = -9f), bar(v(27, 20, -7), v(27, 20, 7), 4f),
            )
            add(spec("decline_oblique_crunch", Space(listOf(flat, turn, flat, turn.mirrored(Z)), yaw = 12f, pitch = 16f, at = Pt(50f, 65f), loop = true, gear = { bench }), millis = 4800).copy(bench = BenchType.DECLINE))
        }
        // Fersen-Touch: Schultern leicht gehoben, der Rumpf pendelt zur Seite, die Hand tippt an die Ferse.
        run {
            val feet = Reach(v(14, 1.5f, 6.5f), v(0.3f, 1, 0.1f)) to Reach(v(14, 1.5f, -6.5f), v(0.3f, 1, -0.1f))
            val right = Trunk(v(7, 3.6f), v(-0.78f, 0.5f, 0.42f), Z, Z.turn(Y, -24f), 4f)
                .run { stance(Reach(v(12.5f, 3, 9.5f), v(0, 0.2f, 1)), Reach(v(5, 3, -12), v(0, 0.2f, -1)), feet.first, feet.second) }
            add(spec("heel_touch", floor(listOf(right, right.mirrored(Z)), loop = true).let { Space(it.keys, yaw = 8f, pitch = 46f, at = Pt(50f, 54f), loop = true, mat = MAT) }, millis = 2400))
        }
        // Dragon Flag negativ: mit angezogenen Beinen hoch, oben strecken, gestreckt langsam ablassen.
        run {
            val chest = v(-17, 21.5f)
            fun key(up: Float, tuck: Boolean): Stance {
                val d = dir(up)
                // Gestreckt: Ziel jenseits der Reichweite, damit die Beine auch unterwegs gerade bleiben.
                val thigh = if (tuck) dir(up + 105f) else d; val shin = if (tuck) dir(up - 20f) else d
                fun Trunk.foot(side: Int, a: P3, b: P3) = if (tuck) leg(side, a, b) else Reach(hipOf(side) + d * 36f, d.turn(Z, 60f))
                return Trunk(chest + d * 22f, d * -1f, Z).run { stance(Reach(v(-35, 17, 5), v(-0.3f, 1, 0.3f)), Reach(v(-35, 17, -5), v(-0.3f, 1, -0.3f)), foot(1, thigh, shin), foot(-1, thigh, shin)) }
            }
            val bench = listOf(bar(v(-40, 16.2f), v(10, 16.2f), 3.6f, bias = -20f), bar(v(-32, 15), v(-32, 0), 2f, bias = -20f), bar(v(4, 15), v(4, 0), 2f, bias = -20f))
            add(
                spec(
                    "dragon_flag_negative",
                    Space(listOf(key(10f, true), key(52f, true), key(52f, false), key(10f, false)), loop = true, dimLeft = true, pointed = true, headAt = v(-24.5f, 22.5f), gear = { bench }), millis = 6400,
                ).copy(bench = BenchType.FLAT),
            )
        }
    }

    /** Auf der rechten Seite liegend, Blick zum Betrachter, Kopf links. */
    private fun sideLying(): List<MotionSpec> = buildList {
        fun side(hip: P3, lift: Float, roll: Float, back: Float = 0f): Trunk { val s = dir(180f - lift, -back); return Trunk(hip, s, DOWN, DOWN.turn(s, roll)) }
        // Seitlicher Crunch: Beine und Becken bleiben auf der Seite, der Oberkörper hebt sich und wringt sich Richtung Rücken ein.
        run {
            fun key(lift: Float, roll: Float, back: Float) = side(v(8, 5.5f), lift, roll, back).run {
                stance(Reach(v(3, 2, 13), v(-0.4f, 0, 1)), atHead(-1, 0.1f), leg(1, v(0.62f, -0.02f, 0.78f), v(0.72f, 0, -0.7f)), leg(-1, v(0.62f, -0.16f, 0.78f), v(0.72f, -0.05f, -0.7f)))
            }
            add(spec("side_crunch", floor(listOf(key(6f, -8f, 0f), key(38f, 82f, 0.25f)), loop = false, yaw = 0f)))
        }
        // Seitliches Klappmesser: Beine und Kopf kommen seitlich zueinander.
        run {
            fun key(lift: Float, legs: Float) = side(v(1, 5.5f), lift, 0f).run {
                stance(Reach(v(-5, 2, 14), v(-0.5f, 0, 1)), atHead(-1, 0.1f), leg(1, dir(legs, 0.28f), dir(legs, -0.1f)), leg(-1, dir(legs - 4f, 0.28f), dir(legs - 4f, -0.1f)))
            }
            add(spec("side_jackknife", floor(listOf(key(9f, 2f), key(46f, 42f)), loop = false, yaw = 0f).let { Space(it.keys, pitch = it.pitch, at = it.at, mat = it.mat, pointed = true) }))
        }
        // Seitstütz auf dem Unterarm: Halteübung ohne Bewegung.
        run {
            val chest = v(-20, 18)
            fun key(slope: Float): Stance {
                val d = dir(-slope)
                val s = d * -1f
                val hip = chest + d * 22f
                return Trunk(hip, s, DOWN).run {
                    val elbow = v(shoulderOf(1).x, 1.6f, 1)
                    val upper = elbow - shoulderOf(1)
                    stance(Reach(elbow + v(-9, 0, 6.3f), upper), Reach(hipOf(-1) + v(-1, 1.5f, 1), v(-0.1f, 1, 0.1f)), Reach(v(30.5f, 2.2f, 1), Z), Reach(v(30.8f, 5.6f, -1), Z))
                }
            }
            add(spec("side_plank", floor(listOf(key(14f), key(14f)), loop = false, yaw = 0f)))
        }
    }

    private fun seated(): List<MotionSpec> = buildList {
        // Russian Twist: zurückgelehnt auf dem Gesäß, Beine in der Luft, das Gewicht wandert neben die Hüfte.
        run {
            fun key(feet: Boolean): Stance {
                val s = dir(130f)
                return Trunk(v(-2, 3.6f), s, Z, Z.turn(s, -50f), 1.5f).run {
                    val to = chest + front * 11f - u * 15f
                    val (thigh, shin) = if (feet) dir(48f) to dir(-42f) else dir(40f) to dir(-4f)
                    stance(Reach(to + r * 1.5f, r + DOWN), Reach(to - r * 1.5f, r * -1f + DOWN), leg(1, thigh, shin), leg(-1, thigh, shin))
                }
            }
            val twist = Space(listOf(key(false), key(false).mirrored(Z)), yaw = -38f, pitch = 20f, at = Pt(47f, 60f), loop = true, hold = Hold.BOTH, mat = Pt(30f, 15f))
            add(spec("russian_twist", twist, Prop.BALL, 2600))
            add(spec("plate_twist", twist, Prop.PLATE, 2600))
        }
        // Rumpfrotation sitzend (Gym80 3024): Becken und Beine sind zwischen Polstern fixiert, der drehende Bügel liegt mit den Seitenpolstern um den Bauch, die Arme darum.
        run {
            fun key(deg: Float) = Trunk(v(0, 17), Y, Z, Z.turn(Y, deg)).run {
                stance(Reach(at(7f, 8f, -12f), r + front * -0.2f), Reach(at(-7f, 8f, -12f), r * -1f + front * -0.2f), leg(1, v(1, -0.02f, 0.2f), DOWN), leg(-1, v(1, -0.02f, -0.2f), DOWN))
            }
            val machine = { b: Body3 ->
                val belly = b.chest - Y * 11f; val back = belly - b.front * 6.5f
                val seat = listOf(
                    bar(v(-5, 13), v(6, 13), 3.6f, bias = -5f), bar(v(0, 12), v(0, 0), 2.4f, bias = -5f), bar(v(-12, 0.6f), v(14, 0.6f), 2.2f, bias = -5f), bar(v(-10, 0), v(-10, 28), 2.8f, bias = -5f),
                    bar(v(13, 18), v(13, 11), 4.6f), bar(v(13, 11), v(13, 0), 1.8f, bias = -5f),
                )
                // Zum Gewichtsturm: Bodenträger und Querrohr, das Seil läuft von der Scheibe an der Drehachse über zwei Rollen nach oben zu den Gewichten.
                fun tower(y: Float) = v(-14.2f, y, 11.1f)
                val link = listOf(
                    bar(v(-10, 0.6f), tower(0.6f), 2.2f, bias = -5f), bar(v(-10, 28), tower(28f), 2.2f, bias = -5f),
                    ball(v(-10, 24), 3f, true, -4f), bar(v(-10, 21.5f), tower(21.5f), 0.9f, true, -4f), bar(tower(21.5f), tower(53f), 0.9f, true, -4f),
                    ball(tower(21.5f), 1.6f, bias = -3f), ball(tower(53f), 1.6f, bias = -3f),
                )
                seat + link + listOf(1f, -1f).map { bar(v(-1, 14, 8.4f * it), v(-1, 19, 8.4f * it), 3.6f) } +
                    bar(v(-10, 28), back, 2.4f, true) + bar(back - b.right * 9.5f, back + b.right * 9.5f, 2.2f, true) +
                    listOf(1f, -1f).flatMap {
                        val pad = belly + b.right * (9.5f * it) + b.front * 2.5f
                        listOf(bar(back + b.right * (9.5f * it), pad, 2f, true), bar(pad + Y * 4f, pad - Y * 3.5f, 4f, true))
                    }
            }
            add(spec("rotary", Space(listOf(key(-48f), key(0f), key(48f)), yaw = -38f, pitch = 12f, at = Pt(54f, 66f), gear = machine), stackX = 29f))
        }
        // Rumpfrotation kniend (Hoist RS-2602): das Kniepolster dreht das Becken, der Oberkörper hält sich vorn an den Griffen fest.
        run {
            fun key(deg: Float): Stance {
                val h = Z.turn(Y, deg)
                return Trunk(v(0, 25.5f), Y, h, Z).run {
                    val back = belly * -1f + DOWN * 0.08f
                    stance(Reach(v(15, 33, 7), v(-0.2f, -1, 0.5f)), Reach(v(15, 33, -7), v(-0.2f, -1, -0.5f)), leg(1, DOWN + belly * 0.15f, back), leg(-1, DOWN + belly * 0.15f, back))
                }
            }
            val machine = { b: Body3 ->
                val fwd = b.belly; val side = Y.cross(fwd) * -1f; val c = v(0, 7) - fwd * 3f
                listOf(
                    bar(v(0, 5), v(0, 0), 3f, bias = -9f), bar(v(-9, 0.6f), v(26, 0.6f), 2.4f, bias = -9f),
                    bar(c - fwd * 11f - side * 4f, c + fwd * 8f - side * 4f, 3.4f, true, -6f), bar(c - fwd * 11f + side * 4f, c + fwd * 8f + side * 4f, 3.4f, true, -6f),
                    bar(v(23, 0), v(23, 44), 2.8f), bar(v(23, 42), v(7, 42), 2f), bar(v(6, 38, -5), v(6, 38, 5), 4.4f),
                    bar(v(15, 29, 7), v(15, 37, 7), 2.2f), bar(v(15, 29, -7), v(15, 37, -7), 2.2f), bar(v(15, 33, -7), v(15, 33, 7), 1.8f), bar(v(15, 33), v(23, 33), 1.8f),
                )
            }
            add(spec("rotary_kneeling", Space(listOf(key(-38f), key(38f)), yaw = -35f, pitch = 12f, at = Pt(40f, 66f), gear = machine), stackX = 76f, focus = Focus.TORSO))
        }
    }

    /** Zum Betrachter gewandt, leicht gebeugte Knie; [turn] dreht die Schultern (+ = zur rechten Bildseite). */
    private fun facing(turn: Float, hipTurn: Float = turn * 0.4f, spine: P3 = Y, curl: Float = 0f, hip: P3 = v(0, 28)) =
        Trunk(hip, spine, (X * -1f).turn(Y, hipTurn), (X * -1f).turn(Y, turn), curl)
    private fun feet(w: Float) = Reach(v(-w, 1.5f)) to Reach(v(w, 1.5f))

    private fun cables(): List<MotionSpec> = buildList {
        /** Seil von der Rolle am Turm (rechts im Bild) zu den Händen. */
        fun cable(y: Float): (Body3) -> List<Solid> = { b -> listOf(bar(v(34, y), b.hands, 0.9f, true), ball(v(34, y), 1.7f), ball(b.hands, 1.9f, true, 2f)) }
        fun both(c: P3) = Reach(c + v(-1.2f, 0)) to Reach(c + v(1.2f, 0))
        fun turning(turn: Float, spine: P3, hands: P3): Stance {
            val (l1, l2) = feet(9f); val (a, b) = both(hands)
            return facing(turn, spine = spine).stance(a, b, l1, l2)
        }
        val low = turning(52f, v(0.22f, 1, 0.3f), v(19, 27, 11)); val high = turning(-52f, v(-0.06f, 1), v(-17, 63, 8))
        add(spec("cable_lift", Space(listOf(low, turning(0f, v(0, 1, 0.1f), v(1, 46, 20)), high), pitch = 10f, at = Pt(48f, 68f), gear = cable(6f)), stackX = 91f))
        val top = turning(52f, v(0.06f, 1), v(18, 60, 8)); val bottom = turning(-52f, v(-0.22f, 1, 0.3f), v(-18, 26, 11))
        add(spec("wood_chop", Space(listOf(top, turning(0f, v(0, 1, 0.1f), v(0, 44, 20)), bottom), pitch = 10f, at = Pt(48f, 68f), gear = cable(53f)), stackX = 91f))
        // Judo Flip: das Seil liegt neben dem Kopf; eindrehen, beugen und den Bauch einrollen.
        run {
            fun key(turn: Float, spine: P3, curl: Float): Stance {
                val (l1, l2) = feet(9f)
                return facing(turn, turn * 0.3f, spine, curl).run { stance(Reach(at(-6.5f, 4f, 7f), front + DOWN), Reach(at(-8f, 2.5f, 7f), r * -1f + DOWN), l1, l2) }
            }
            add(spec("judo_flip", Space(listOf(key(35f, v(0.08f, 1), 0f), key(-50f, v(-0.45f, 0.75f, 0.6f), 4f)), pitch = 12f, at = Pt(48f, 68f), gear = cable(53f)), stackX = 91f))
        }
        // Russian Twist am Kabel: im Stand, die gestreckten Arme bleiben auf Brusthöhe, nur der Oberkörper dreht.
        fun level(turn: Float) = turning(turn, Y, v(sin(rad(turn)) * 21f, 46, cos(rad(turn)) * 21f))
        add(spec("cable_russian_twist", Space(listOf(level(55f), level(0f), level(-55f)), pitch = 10f, at = Pt(48f, 68f), gear = cable(46f)), stackX = 91f))
    }

    private fun standing(): List<MotionSpec> = buildList {
        // Landmine 180: das Stangenende wandert im hohen Bogen von Hüfte zu Hüfte, das andere Ende ist am Boden verankert.
        run {
            val anchor = v(50, 1.5f)
            fun key(hands: P3, turn: Float) = Trunk(v(-6, 28), dir(86f), Z.turn(Y, turn * 0.4f), Z.turn(Y, turn)).stance(Reach(hands + v(0, 0, 1.5f)), Reach(hands + v(0, 0, -1.5f)), Reach(v(-5, 1.5f, 10)), Reach(v(-5, 1.5f, -10)))
            val rod = { b: Body3 ->
                val d = (b.hands - anchor).unit()
                listOf(ball(anchor, 2.4f), bar(anchor, anchor + d * 71f, 1.6f, true, 3f), bar(anchor + d * 50f, anchor + d * 71f, 2.6f, true, 3f), ball(anchor + d * 49f, 5.6f, true), ball(anchor + d * 49f, 1.3f, false, 0.5f))
            }
            add(spec("landmine_180", Space(listOf(key(v(5, 30, 17), -42f), key(v(10, 61), 0f), key(v(5, 30, -17), 42f)), yaw = -48f, pitch = 14f, at = Pt(47f, 64f), scale = 0.92f, mat = Pt(48f, 22f), gear = rod)))
        }
        // Spell Caster: zwei Gewichte von unten neben dem Körper schräg nach oben zur anderen Seite, oben sind die Arme gestreckt.
        run {
            fun key(hands: P3, turn: Float, spine: P3): Stance {
                val (l1, l2) = feet(12f)
                return facing(turn, spine = spine, hip = v(0, 27)).stance(Reach(hands + v(-5, 0, 1)), Reach(hands + v(5, 0, -1)), l1, l2)
            }
            val down = key(v(15, 25, 7), 50f, v(0.25f, 1, 0.3f)); val mid = key(v(0, 46, 20), 0f, v(0.06f, 1, 0.12f)); val up = key(v(-16, 69, 6), -45f, v(-0.05f, 1))
            add(spec("spell_caster", Space(listOf(down, mid, up, down.mirrored(X), mid.mirrored(X), up.mirrored(X)), pitch = 8f, at = Pt(50f, 69f), scale = 0.94f, loop = true, flow = true, hold = Hold.EACH), Prop.DUMBBELL, 5200))
        }
        // Achterschwung: von unten zwischen den Beinen nach vorn oben schwingen, oben wechselt die Hand.
        run {
            fun key(load: P3, free: P3?, hip: P3, spine: P3) =
                Trunk(hip, spine, X * -1f).stance(Reach(load + X * -1f), Reach(free ?: (load + X)), Reach(v(-12, 1.5f), v(-0.5f, 0.2f, 1)), Reach(v(12, 1.5f), v(0.5f, 0.2f, 1)), load)
            val back = key(v(-1, 18, -3), v(14, 27, 2), v(0, 24, -8), v(0, 0.55f, 0.83f))
            val low = key(v(-1, 17, 7), v(13, 27, 10), v(0, 24.5f, -6), v(0, 0.66f, 0.75f))
            val top = key(v(0, 47, 21), null, v(0, 29.3f, 0), Y)
            val half = listOf(back, low, top, low.mirrored(X))
            add(spec("kb_between_legs", Space(half + half.map { it.mirrored(X) }, yaw = 52f, pitch = 10f, at = Pt(44f, 66f), loop = true, flow = true, hold = Hold.LOAD), Prop.KETTLEBELL, 4400))
        }
        // Seitbeugen im Stand: das Gewicht zieht eine Seite nach unten, die andere Hand liegt am Kopf.
        run {
            fun key(tilt: Float): Stance {
                val (l1, l2) = feet(7f)
                return Trunk(v(-tilt * 0.06f, 29.5f), v(sin(rad(tilt)), cos(rad(tilt))), X * -1f).run { stance(atHead(1, 0.1f), Reach(shoulderOf(-1) + v(1.5f, -21.7f)), l1, l2) }
            }
            // Mit Gewichtsball: beide Hände halten ihn über dem Kopf, abwechselnd zu beiden Seiten.
            fun overhead(tilt: Float): Stance {
                val (l1, l2) = feet(8f)
                return Trunk(v(-tilt * 0.06f, 29.3f), v(sin(rad(tilt)), cos(rad(tilt))), X * -1f).run { stance(Reach(at(4f, 1f, 18f), r), Reach(at(-4f, 1f, 18f), r * -1f), l1, l2) }
            }
            add(spec("ball_side_bend", Space(listOf(overhead(30f), overhead(0f), overhead(-30f), overhead(0f)), pitch = 4f, scale = 0.86f, loop = true, flow = true, hold = Hold.BOTH), Prop.BALL, 4200))
            add(spec("side_bend_standing", Space(listOf(key(-6f), key(38f)), pitch = 4f, hold = Hold.LEFT), Prop.DUMBBELL))
        }
        // Monster Walk: Band um die Beine, breit und in leichter Hocke Schritt für Schritt.
        run {
            fun key(rz: Float, lz: Float, ry: Float, ly: Float, sway: Float) = Trunk(v(sway, 24.5f, -2), v(-sway * 0.01f, 1, 0.3f), (X * -1f).turn(Y, (rz - lz) * 0.8f), X * -1f).run {
                stance(Reach(at(3f, 9f, -5f), r * 0.6f + DOWN), Reach(at(-3f, 9f, -5f), r * -0.6f + DOWN), Reach(v(-14, 1.5f + ry, rz)), Reach(v(14, 1.5f + ly, lz)))
            }
            val band = { b: Body3 ->
                val a = b.kneeR + (b.footR - b.kneeR) * 0.3f; val c = b.kneeL + (b.footL - b.kneeL) * 0.3f; val f = v(0, 0, 2.4f)
                listOf(bar(a + f, c + f, 1.5f, true), bar(a - f, c - f, 1.5f, true), bar(a + f - X * 1.6f, a - f - X * 1.6f, 1.5f, true, 3f), bar(c + f + X * 1.6f, c - f + X * 1.6f, 1.5f, true, 3f))
            }
            val right = listOf(key(8f, -6f, 0f, 0f, 0f), key(1f, 1f, 0f, 5f, -4f))
            add(spec("monster_walk", Space(right + right.map { it.mirrored(X) }, yaw = -24f, pitch = 12f, at = Pt(50f, 67.5f), loop = true, flow = true, gear = band), Prop.NONE, 2400, focus = Focus.LEG))
        }
    }
}
