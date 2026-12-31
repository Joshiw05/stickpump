package de.gymtracker.core.machines

import de.gymtracker.core.machines.FreeMotions.FLOOR
import de.gymtracker.core.machines.FreeMotions.STAND
import de.gymtracker.core.machines.FreeMotions.dot
import de.gymtracker.core.machines.FreeMotions.line
import de.gymtracker.core.machines.FreeMotions.p
import de.gymtracker.core.machines.FreeMotions.pad
import de.gymtracker.core.machines.FreeMotions.sh
import de.gymtracker.core.machines.FreeMotions.spec

/** Übungen, die lange eine nur ähnliche Animation gezeigt haben (Rumpf, Hüfte, Rotatoren, Olympisches Heben). */
internal object BodyMotions {
    /** Kontrollpunkt, damit die Bahn von [a] nach [b] in der Mitte durch [m] geht. */
    private fun via(a: Pt, m: Pt, b: Pt) = Pt(2 * m.x - (a.x + b.x) / 2f, 2 * m.y - (a.y + b.y) / 2f)
    private val MAT = pad(12, 68.2f, 90, 68.2f, 1.6)

    fun build(): List<MotionSpec> = core() + hips() + upper() + olympic()

    private fun core(): List<MotionSpec> = buildList {
        // Hängendes Beinheben: Stange ganz oben und Boden tiefer, damit die Figur gestreckt hängen kann.
        run {
            val a = p(48, 71); val b = p(74, 39)
            add(
                spec(
                    "hanging_leg_raise", p(47, 44.5f), -88f, p(48, 1.5f), p(48, 1.5f), footA = a, footB = b, footMid = via(a, p(66, 62), b), hipB = p(46, 43.5f), torsoB = -86f,
                    focus = Focus.TORSO, shapes = listOf(line(32, 1.5f, 62, 1.5f, 2.4), line(33, 1.5f, 33, 73.5f, 2.2)),
                ).copy(floorY = 73.5f),
            )
        }
        // Bauchroller kniend: Knie bleiben am Boden, der Körper streckt sich nach vorn.
        run {
            val hA = p(32, 51.2f); val hB = p(41.5f, 56.4f)
            add(
                spec(
                    "rollout", hA, -20f, p(54, 64.8f), p(83.5f, 64.8f), footA = p(15, 67), hipB = hB, torsoB = 0f, focus = Focus.TORSO,
                    shapes = listOf(MotionShape(ShapeKind.DOT, 54f, 65f, follow = Follow.HAND, width = 3.4f)),
                ).copy(hipMid = via(hA, p(37, 52.8f), hB)),
            )
        }
        // Crunch am Kabelzug: kniend, der Rumpf rollt nach unten, die Hände bleiben am Kopf.
        run {
            val a = p(54.7f, 25); val b = p(71, 50)
            add(spec("cable_crunch", p(43, 51.1f), -75f, a, b, footA = p(29, 67), torsoB = 15f, handMid = via(a, p(69, 34), b), focus = Focus.TORSO, cableAnchor = p(90, 6)))
        }
        add(
            spec(
                "reverse_crunch", p(52, 64.5f), 180f, p(51, 66.5f), p(51, 66.5f), footA = p(67, 67), footB = p(60, 40), footMid = p(76, 50),
                hipB = p(50.5f, 60), torsoB = 167.6f, focus = Focus.TORSO, shapes = listOf(MAT),
            ),
        )
        add(
            spec(
                "bicycle_crunch", p(52, 64.5f), 205f, p(26, 51), p(26, 51), footA = p(81, 60), footB = p(62, 49), focus = Focus.TORSO, shapes = listOf(MAT),
                limbMode = LimbMode.ALTERNATING,
            ),
        )
        // Käfer: gegengleich ein Bein und den anderen Arm senken.
        add(
            spec(
                "dead_bug", p(52, 64.5f), 180f, p(31, 43), p(10, 58), handMid = p(14, 44), footA = p(81, 63), footB = p(67, 49.5f), focus = Focus.TORSO, shapes = listOf(MAT),
                limbMode = LimbMode.ALTERNATING,
            ).copy(armsSwing = true, modeLimb = Limb.LEG),
        )
        add(
            spec(
                "v_up", p(50, 64.5f), 180f, p(7, 64), p(56, 43), handMid = p(18, 20), footA = p(79, 66), footB = p(70, 42), footMid = p(80, 54), torsoB = 227f,
                focus = Focus.TORSO, shapes = listOf(MAT),
            ),
        )
        add(
            spec(
                "mountain_climber", p(41, 54), -25.8f, p(61, 67), p(61, 67), footA = p(14, 67), footB = p(42, 65), footMid = p(30, 48), focus = Focus.TORSO,
                limbMode = LimbMode.ALTERNATING,
            ).copy(modeLimb = Limb.LEG),
        )
        // Rückenstrecken an der 45°-Bank: Hüfte auf dem Polster, Füße an der Rolle, Arme vor der Brust.
        run {
            val hip = p(46, 38)
            val a = p(51.3f, 52.6f); val b = p(59.4f, 30.2f)
            add(
                spec(
                    "back_ext_45", hip, 55f, a, b, torsoB = -45f, handMid = via(a, p(60.6f, 43.3f), b), footA = p(25.1f, 58.9f), focus = Focus.TORSO,
                    shapes = listOf(
                        pad(48.3f, 43, 41.8f, 49.5f, 4.2), line(44, 48, 27, 65, 2.0), line(45, 47, 54, FLOOR, 2.0), line(27, 64, 27, FLOOR, 2.0),
                        line(20, FLOOR, 60, FLOOR, 2.4), dot(21.5f, 56.5f, 2.2), line(21.5f, 56.5f, 28, 64, 1.6),
                    ),
                ).copy(elbowOut = true),
            )
        }
        add(spec("superman", p(48, 64.5f), 0f, p(91, 65), p(89.3f, 51.5f), footA = p(18.5f, 65), footB = p(19.5f, 56), torsoB = -14f, focus = Focus.TORSO, shapes = listOf(MAT)).copy(footAlongShin = true))
        // Seitbeugen im Stand: Vorderansicht, der Rumpf neigt sich zur Seite mit der Hantel.
        add(
            spec("side_bend_standing", p(50, 33), -90f, p(50, 19), p(56, 20.5f), torsoB = -62f, footA = p(50, 68), focus = Focus.TORSO)
                .copy(prop = Prop.DUMBBELL, sideLying = true, footAlongShin = true),
        )
        // Drehung mit beiden Händen zusammen: Weil die ferne Hand gespiegelt wird, bewegt sie sich gegengleich ([LimbMode.ALTERNATING]).
        val twist = MotionSpec(
            id = "russian_twist", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 62), rock = Rock(p(50, 62), 25f, 25f),
            elbowA = p(4, 8), elbowB = p(-7, 9), handA = p(3, 12), handB = p(-20, 12), kneeA = p(2.5f, -9), footA = p(2.5f, 4), footB = p(2.5f, 4),
            stackX = null, limbMode = LimbMode.ALTERNATING, modeLimb = Limb.ARM, shapes = listOf(MAT),
        )
        add(twist)
        val standing = twist.copy(id = "standing_twist", hip = p(50, 38), rock = null, kneeA = p(2, 15), footA = p(4, 29.5f), footB = p(4, 29.5f), shapes = emptyList())
        add(standing)
        add(standing.copy(id = "standing_twist_cable", stackX = 91f, shapes = listOf(MotionShape(ShapeKind.LINK, 84.4f, 30f, follow = Follow.HAND, width = 0.8f), dot(84.4f, 30, 1.6))))
    }

    private fun hips(): List<MotionSpec> = buildList {
        val post = listOf(line(67, 28, 67, FLOOR, 2.2), line(60, FLOOR, 74, FLOOR, 2.4))
        val kick = spec("glute_kick_standing", STAND, -78f, p(66, 30), p(66, 30), footA = p(47, 67), footB = p(24, 57), farFoot = p(47, 67), focus = Focus.LEG, shapes = post)
        add(kick)
        add(kick.copy(id = "glute_kick_cable", shapes = post + listOf(MotionShape(ShapeKind.LINK, 67f, 65f, follow = Follow.FOOT, width = 0.9f), dot(67, 65, 1.6))))
        add(
            spec(
                "hip_flexion_standing", STAND, -90f, p(47, 37), p(47, 37), footA = p(47, 67), footB = p(60, 50), farFoot = p(47, 67), focus = Focus.LEG,
                shapes = listOf(MotionShape(ShapeKind.LINK, 14f, 65f, follow = Follow.FOOT, width = 0.9f), dot(14, 65, 1.6)),
            ),
        )
        add(
            MotionSpec(
                id = "hip_adduction_standing", view = MotionView.FRONT, focus = Focus.LEG, hip = p(50, 38), elbowA = p(4, 10), handA = p(7, 19), handB = p(7, 19),
                kneeA = p(5, 14.2f), kneeB = p(-5, 14.2f), footA = p(9, 28.5f), footB = p(-11, 27.5f), stackX = null, limbMode = LimbMode.SINGLE, modeLimb = Limb.LEG,
                shapes = listOf(MotionShape(ShapeKind.LINK, 90f, 65f, follow = Follow.FOOT, width = 0.9f), dot(90, 65, 1.6)),
            ),
        )
        // Pull Through: Kabel oder Band kommt von hinten zwischen den Beinen durch.
        add(spec("pull_through", STAND, -90f, p(48, 37.5f), p(46, 47), footA = p(48, 67), hipB = p(40, 39), torsoB = -20f, focus = Focus.LEG, cableAnchor = p(8, 60)))
    }

    private fun upper(): List<MotionSpec> = buildList {
        // Handstand-Liegestütz: Fersen an der Wand, Knie leicht gebeugt, damit die Figur ins Bild passt.
        add(
            spec(
                "handstand_pushup", p(50, 28.5f), 90f, p(51, 71), p(51, 71), footA = p(59, 5), hipB = p(50, 37), footB = p(59, 12),
                shapes = listOf(line(66, -1, 66, 72, 2.4)),
            ).copy(floorY = 72f, footAlongShin = true),
        )
        add(spec("renegade_row", p(41, 54), -25.8f, p(61, 66), p(52, 51), footA = p(14, 67), limbMode = LimbMode.ALTERNATING))
        run {
            val s = sh(p(44, 38), -75f)
            val a = p(s.x + 20, s.y - 7); val b = p(s.x + 3.5f, s.y + 21.3f)
            add(spec("straight_arm_pulldown", p(44, 38), -75f, a, b, handMid = via(a, p(s.x + 17.7f, s.y + 12.4f), b), footA = p(46, 67), cableAnchor = p(92, 6)))
        }
        // Spider Curl: Brust auf der Schrägbank, Oberarme hängen senkrecht.
        run {
            val hip = p(34, 43); val s = sh(hip, -40f); val e = p(s.x + 0.3f, s.y + 11)
            val bench = FreeMotions.inclineSupport(hip, -40f)
            add(spec("spider_curl", hip, -40f, p(e.x + 0.2f, e.y + 11), p(e.x + 7.1f, e.y - 8.4f), handMid = p(e.x + 17.2f, e.y + 6.5f), footA = p(24, 67), bench = BenchType.INCLINE, shapes = bench))
        }
        // Vorgebeugtes Reverse Fly von vorn: Der Rumpf ist weit nach vorn geneigt und wirkt deshalb kurz.
        add(
            MotionSpec(
                id = "reverse_fly_bent", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 40), rock = Rock(p(50, 40), 65f, 65f),
                elbowA = p(0.5f, 10.5f), elbowB = p(10.5f, 0.5f), handA = p(-3, 20.5f), handB = p(20.5f, -2), handMid = p(19, 17),
                kneeA = p(2.5f, 13), footA = p(3, 27.5f), footB = p(3, 27.5f), stackX = null, cableAnchor = p(92, 62),
            ),
        )
        // Außen- und Innenrotation: Ellbogen bleibt am Körper, nur der Unterarm dreht.
        val rotation = MotionSpec(
            id = "external_rotation", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38), elbowA = p(2, 10.8f), elbowB = p(2, 10.8f),
            handA = p(-8, 12), handB = p(12.5f, 11), handMid = p(3, 17), restHand = p(4, 20), limbMode = LimbMode.SINGLE,
            kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = null, cableAnchor = p(8, 30),
        )
        add(rotation)
        add(rotation.copy(id = "internal_rotation", handA = rotation.handB, handB = rotation.handA, cableAnchor = p(92, 29)))
    }

    private fun olympic(): List<MotionSpec> = buildList {
        // Umsetzen: vom Boden bis auf die Schultern.
        run {
            val a = p(55, 58); val b = p(51.5f, 19)
            add(spec("clean", p(36, 50), -35f, a, b, handMid = via(a, p(52, 38), b), footA = p(50, 67), hipB = STAND, torsoB = -90f, focus = Focus.LEG))
        }
        // Reißen und Überkopf-Kniebeuge: Boden tiefer, damit die Stange über dem Kopf ins Bild passt.
        val low = 4.8f
        val top = p(STAND.x, STAND.y + low)
        run {
            val a = p(55, 58 + low); val b = p(48, -0.6f)
            add(spec("snatch", p(36, 50 + low), -35f, a, b, handMid = via(a, p(53, 33), b), footA = p(50, 67 + low), hipB = top, torsoB = -90f, focus = Focus.LEG).copy(floorY = FLOOR + low))
        }
        add(spec("overhead_squat", top, -90f, p(47, -0.6f), p(47, 16.2f), footA = p(48, 67 + low), hipB = p(36, 53 + low), torsoB = -65f, focus = Focus.LEG).copy(floorY = FLOOR + low))
    }
}
