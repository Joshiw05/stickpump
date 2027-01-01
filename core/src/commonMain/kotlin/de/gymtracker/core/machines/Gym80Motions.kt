package de.gymtracker.core.machines

/**
 * Bewegungen für Gym80 3024–5012. Eigene Zeichnungen; Winkel sind geschätzte Richtwerte, die Mechanik ist
 * nicht am Gerät geprüft. Schräge Ansichten sind als Seiten- bzw. Vorderansicht umgesetzt.
 */
internal object Gym80Motions {
    /** 6-s-Loop: 2 s hin, 0,5 s halten, 3 s zurück, 0,5 s Pause. */
    private val SLOW = Tempo(6000, 0f, 2f / 6f, 2.5f / 6f, 5.5f / 6f)

    private fun p(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())
    private fun line(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 1.6f) =
        MotionShape(ShapeKind.LINE, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), width = w.toFloat())
    private fun pad(x1: Number, y1: Number, x2: Number, y2: Number, f: Follow = Follow.NONE, w: Number = 3.2f, mirror: Boolean = false) =
        MotionShape(ShapeKind.PAD, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), f, w.toFloat(), mirror)
    private fun dot(x: Number, y: Number, f: Follow = Follow.NONE, mirror: Boolean = false) =
        MotionShape(ShapeKind.DOT, x.toFloat(), y.toFloat(), follow = f, width = 2f, mirror = mirror)
    /** Hebel vom festen Punkt zum Gelenk (plus Versatz). */
    private fun lever(x: Number, y: Number, f: Follow, ox: Number = 0, oy: Number = 0, mirror: Boolean = false) =
        MotionShape(ShapeKind.LINK, x.toFloat(), y.toFloat(), ox.toFloat(), oy.toFloat(), f, 1.8f, mirror)

    private const val FLOOR = MotionEngine.FLOOR_Y

    private fun seat(hip: Pt) = listOf(
        pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f),
        line(hip.x, hip.y + 4.5f, hip.x, FLOOR, 2.2),
        line(hip.x - 6, FLOOR, hip.x + 6, FLOOR, 2.2),
    )

    /** Sitzende Seitenansicht mit festen Füßen; Rumpf dreht um die Hüfte, Hände am Körper. */
    private fun backExtension(): MotionSpec {
        val hip = p(44, 53)
        val from = -50f
        val to = -100f
        fun shoulder(deg: Float) = MotionEngine.rotate(p(hip.x + MotionEngine.TORSO_LEN, hip.y), hip, deg)
        val a = shoulder(from)
        val b = shoulder(to)
        val dx = -5f
        return MotionSpec(
            id = "gym_back_ext", focus = Focus.TORSO, hip = hip, torso = from, torsoB = to,
            handA = p(a.x + 4, a.y + 7), handB = p(b.x + 4, b.y + 7), footA = p(59.5f, 61), footB = p(59.5f, 61), toeAnchor = p(63.5f, 58), stackX = 30f,
            shapes = seat(hip) + listOf(
                pad(a.x + dx, a.y - 1, a.x + dx, a.y + 6, Follow.SHOULDER, 4.4f),
                lever(hip.x, hip.y + 8, Follow.SHOULDER, dx, 3), dot(hip.x, hip.y + 8),
                pad(57, 65.5f, 67.5f, 57), line(63, 61, 63, FLOOR, 2.2),
            ),
        )
    }

    fun build(base: Map<String, MotionSpec>): List<MotionSpec> {
        val twister = MotionSpec(
            id = "gym_top", view = MotionView.TOP, focus = Focus.TORSO, hip = p(50, 40), torso = -40f, torsoB = 40f,
            handA = p(0, 0), handB = p(0, 0), footA = p(0, 0), footB = p(0, 0), stackX = null, topStack = p(19, 40),
        )
        // Stapel vor der Person (oben im Bild), der Rücken arbeitet mit.
        val reverseFly = twister.copy(
            id = "gym_reverse_fly", focus = Focus.ARM, torso = 0f, torsoB = 0f, sweepA = 0f, sweepB = 95f,
            torsoWorks = true, topStack = p(50, 8),
        )
        val abductor = reverseFly.copy(id = "gym_abductor", focus = Focus.LEG, sweepA = 0f, sweepB = 35f, torsoWorks = false)
        val adductor = abductor.copy(id = "gym_adductor", sweepA = 35f, sweepB = 0f)

        // Beinpresse: die Fußplatte steht fest, der Sitz fährt zurück (Knie 90° → 170°).
        val legHip = p(45, 52)
        val legPress = MotionSpec(
            id = "gym_leg_press_seated", focus = Focus.LEG, hip = legHip, hipB = p(36.3f, 52), torso = -105f,
            handA = p(48, 52), handB = p(39.3f, 52), footA = p(66, 49), footB = p(66, 49), stackX = 33f,
            shapes = listOf(
                pad(38, 55.2f, 52, 55.2f, Follow.HIP), pad(38, 50, 33, 31, Follow.HIP),
                line(37, 45, 43, 57, 1.6).copy(follow = Follow.HIP), line(45, 56.5f, 45, 63, 2.2).copy(follow = Follow.HIP),
                line(24, 63, 72, 63, 1.8), line(30, 63, 30, FLOOR, 2.2), line(70, 63, 70, FLOOR, 2.2),
                pad(72.5f, 40, 72.5f, 55), line(73, 50, 70, 63, 2.2),
            ),
        )

        // Schulterpresse: Ellbogen 80° → 170°, Griffe auf einer Kreisbahn um eine Achse hinter der Lehne.
        val hip = p(46, 53)
        val sh = p(44.1f, 31.1f)
        val press = MotionSpec(
            id = "gym_shoulder_press", hip = hip, torso = -95f,
            handA = p(sh.x + 14, sh.y - 1), handB = p(sh.x + 4, sh.y - 21.5f), handMid = p(sh.x + 13, sh.y - 14),
            footA = p(60, 67), footB = p(60, 67), stackX = 31f, shoulderWorks = true,
            shapes = seat(hip) + listOf(
                pad(41.5f, 52, 39.5f, 30), line(40, 40, 33, FLOOR, 1.6),
                lever(31, 30, Follow.HAND), dot(31, 30), dot(sh.x + 14, sh.y - 1, Follow.HAND),
            ),
        )

        // Trizeps über Kopf: Oberarm zeigt still nach oben, Ellbogen 60° → 170°.
        val triceps = MotionSpec(
            id = "gym_overhead_triceps", hip = hip, torso = -95f, pinElbow = true,
            handA = p(sh.x - 9.5f, sh.y - 5.5f), handB = p(sh.x - 1.9f, sh.y - 21.8f),
            footA = p(60, 67), footB = p(60, 67), stackX = 22f, prop = Prop.CABLE, cableAnchor = p(28.6f, 14),
            shapes = seat(hip) + listOf(pad(41.5f, 52, 39.5f, 32)),
        )

        // Latzug: der Turm steht vor der Person; starre Hebel führen die Griffe auf einem Bogen um den Drehpunkt am Turm.
        val top = p(sh.x + 10, sh.y - 19.5f)
        val pulldown = MotionSpec(
            id = "gym_pulldown_dual", hip = hip, torso = -95f, torsoWorks = true,
            handA = top, handB = p(sh.x + 8, sh.y + 1), handMid = p(48.9f, 21.6f), footA = p(60, 67), footB = p(60, 67), stackX = 86f,
            leverPivot = p(77.7f, 24.3f), stackRope = p(77.7f, 24.3f),
            shapes = seat(hip) + listOf(
                pad(53, 47.5f, 62, 47.5f), line(62, 47.5f, 72, 55, 1.8),
                line(77.7f, 24.3f, 77.7f, FLOOR, 2.2),
                MotionShape(ShapeKind.LINE, top.x - 3.5f, top.y, top.x + 3.5f, top.y, Follow.HAND, 2.2f),
            ),
        )
        val pulldownSingle = pulldown.copy(id = "gym_pulldown_single", limbMode = LimbMode.SINGLE, modeLimb = Limb.ARM, restHand = p(61, 46))

        // Stehender Glute-Kickback: Blick nach vorn, ein Bein drückt das Trittpad nach hinten.
        val standHip = p(50, 39)
        val kickback = MotionSpec(
            id = "gym_glute_kickback", focus = Focus.LEG, hip = standHip, torso = -74f,
            handA = p(68, 32), handB = p(68, 32), footA = p(53, 66), footB = p(31, 57), footMid = p(40, 68),
            farFoot = p(50, 67), stackX = 40f, stackRope = p(56, 45),
            shapes = listOf(
                pad(58, 33, 63, 26), line(61, 31, 66, FLOOR, 2.0), line(68, 29, 68, FLOOR, 2.0), dot(68, 32),
                line(38, FLOOR, 72, FLOOR, 2.4),
                pad(49.5f, 63, 49.5f, 69, Follow.FOOT), lever(56, 45, Follow.FOOT, -3.5f, 0), dot(56, 45),
            ),
        )

        // Kombigerät Bauch: Füße eingeklemmt, Griffe oben; Arme und Füße kommen zueinander.
        val crunchHip = p(46, 50)
        fun trunkShoulder(deg: Float) = MotionEngine.rotate(p(crunchHip.x + MotionEngine.TORSO_LEN, crunchHip.y), crunchHip, deg)
        val up = trunkShoulder(-98f)
        val curled = trunkShoulder(-62f)
        val crunch = MotionSpec(
            id = "gym_crunch", focus = Focus.TORSO, hip = crunchHip, torso = -98f, torsoB = -62f, torsoWorks = true,
            handA = p(up.x + 9, up.y - 11), handMid = trunkShoulder(-80f).let { p(it.x + 12, it.y - 7.7) }, handB = p(curled.x + 13.7, curled.y - 3.6),
            footA = p(65, 66), footB = p(70, 56), stackX = 22f, curlPad = true,
            stackRope = p(crunchHip.x - 6, crunchHip.y + 5),
            shapes = seat(crunchHip) + listOf(
                pad(62.5f, 63, 68.5f, 63, Follow.FOOT), lever(crunchHip.x + 4, crunchHip.y + 8, Follow.FOOT, -1, -3),
                dot(crunchHip.x + 4, crunchHip.y + 8),
            ),
        )

        // 3014 von vorn: Gerät vor der Person, Stapel links; starre Bügel führen die Griffe im Bogen nach unten zusammen.
        fun inFront(shape: MotionShape) = shape.copy(front = true)
        val crossHip = p(50, 52)
        val chestCrossover = MotionSpec(
            id = "gym_chest_crossover", view = MotionView.FRONT, hip = crossHip, torsoWorks = true,
            elbowA = p(9, -2), elbowB = p(2.5f, 11), handA = p(16, -9), handMid = p(19, 16), handB = p(-6, 17),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15), stackX = 11f, stackRope = p(50, 60),
            shapes = listOf(
                // Rahmen vom Turm zur Säule, darüber läuft das Seil zu den Gewichten.
                line(17, 63.5f, 50, 63.5f, 2.6),
                pad(38, 55.5f, 62, 55.5f),
                inFront(line(50, 37, 50, FLOOR, 1.8)), inFront(line(45, 38, 55, 38, 1.8)),
                inFront(lever(55, 38, Follow.HAND, mirror = true)), inFront(dot(55, 38, mirror = true)),
                inFront(MotionShape(ShapeKind.LINE, 74.5f, 20f, 74.5f, 26f, Follow.HAND, 2f, mirror = true)),
            ),
        )

        // 3021/3022 Butterfly: starre Griffarme von oben, Stapel hinter der Person (ersetzt die Grundfiguren gleichen Namens).
        val butterflies = listOf("fly", "fly_straight").map { base.getValue(it).copy(overheadArms = true, stackX = 50f, bigRack = true) }

        return butterflies + listOf(
            chestCrossover,
            reverseFly, abductor, adductor, legPress, press, triceps, pulldown, pulldownSingle, kickback, crunch,
            backExtension(),
            // Hammer Strength PL-AB, Hoist RPL-5601: gleiche Griffe und Bewegung, Gewichtsscheiben hinten statt Turm.
            crunch.copy(
                id = "hoist_plate_crunch", stackX = null, stackRope = null,
                shapes = crunch.shapes + listOf(
                    line(20, FLOOR, 46, FLOOR, 2.2), line(30, FLOOR, 34, 44, 2.6), lever(34, 44, Follow.HAND), MotionShape(ShapeKind.DISC, 34f, 44f, 180f, 13f, Follow.HAND, 6.2f), dot(34, 44),
                    line(14, FLOOR, 14, 50, 2.6), line(8, FLOOR, 20, FLOOR, 2.2), MotionShape(ShapeKind.DOT, 14f, 57f, width = 6.2f), MotionShape(ShapeKind.DOT, 14f, 57f, width = 1.4f),
                ),
            ),
        ).map { it.copy(tempo = SLOW) }
    }
}
