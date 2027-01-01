package de.gymtracker.core.machines

import de.gymtracker.core.catalog.GripHold
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bewegungsmuster für freie Gewichte, Kabel, Körpergewicht und Cardio (selbst entworfen).
 * Das Gewicht in der Hand ([Prop]) setzt [MotionResolver] passend zum Equipment.
 */
internal object FreeMotions {
    fun p(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())
    fun line(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 1.8f) =
        MotionShape(ShapeKind.LINE, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), Follow.NONE, w.toFloat())
    fun pad(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 3.2f) =
        MotionShape(ShapeKind.PAD, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), Follow.NONE, w.toFloat())

    fun dot(x: Number, y: Number, r: Number = 1.8f) =
        MotionShape(ShapeKind.DOT, x.toFloat(), y.toFloat(), 0f, 0f, Follow.NONE, r.toFloat())

    private fun rad(d: Float) = d * PI.toFloat() / 180f
    fun sh(hip: Pt, torso: Float) =
        Pt(hip.x + MotionEngine.TORSO_LEN * cos(rad(torso)), hip.y + MotionEngine.TORSO_LEN * sin(rad(torso)))

    private const val BENCH_ELBOW = 1
    private const val KICKBACK_ELBOW = 1
    val STAND = p(46, 38)
    private val FOOT = p(47, 67)
    val FLOOR = MotionEngine.FLOOR_Y

    /** Flachbank, Oberkante y = 50. */
    private val bench = listOf(pad(22, 50.5f, 64, 50.5f), line(26, 52, 26, FLOOR), line(60, 52, 60, FLOOR))
    /** Hocker ohne Lehne. */
    private fun stool(hip: Pt) = listOf(pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f), line(hip.x, hip.y + 4.5f, hip.x, FLOOR, 2.2))

    /** Sitzbank mit Rückenlehne parallel zum Rumpf (z. B. Kurzhantel-Schulterdrücken sitzend). */
    private fun seatBench(hip: Pt, torso: Float, backLen: Float = 20f): List<MotionShape> {
        val ux = cos(rad(torso))
        val uy = sin(rad(torso))
        val nx = uy
        val ny = -ux // senkrecht zum Rumpf, nach hinten
        val a = Pt(hip.x + nx * 3.8f + ux, hip.y + ny * 3.8f + uy)
        val b = Pt(a.x + ux * backLen, a.y + uy * backLen)
        return listOf(
            pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f),
            line(hip.x - 5, hip.y + 4.5f, hip.x - 5, FLOOR), line(hip.x + 5, hip.y + 4.5f, hip.x + 5, FLOOR),
            pad(a.x, a.y, b.x, b.y), line(a.x + ux * 3, a.y + uy * 3, hip.x - 5, hip.y + 4.5f, 1.6),
        )
    }

    /** Schrägbank unter der Brust (bauchlings). */
    fun inclineSupport(hip: Pt, torso: Float): List<MotionShape> {
        val s = sh(hip, torso)
        val nx = 0.643f; val ny = 0.766f
        val o = 6.2f
        return listOf(
            pad(hip.x + nx * o - 1f, hip.y + ny * o, s.x + nx * o - 1f, s.y + ny * o),
            pad(hip.x - 2, hip.y + 9, hip.x + 8, hip.y + 9),
            line(hip.x + 3, hip.y + 10, hip.x + 3, FLOOR), line(hip.x + 14, hip.y + 4, hip.x + 20, FLOOR),
        )
    }

    /** Flache Bank mit Oberkante [top] von [x1] bis [x2]. */
    fun flat(x1: Number, x2: Number, top: Number = 50f): List<MotionShape> {
        val a = x1.toFloat(); val b = x2.toFloat(); val t = top.toFloat()
        return listOf(pad(a, t + 0.5f, b, t + 0.5f), line(a + 4, t + 2, a + 4, FLOOR), line(b - 4, t + 2, b - 4, FLOOR))
    }

    /** Kasten (Step-up, Box Squat), Oberkante [top]. */
    private fun box(x1: Number, x2: Number, top: Number): List<MotionShape> {
        val a = x1.toFloat(); val b = x2.toFloat(); val t = top.toFloat()
        return listOf(pad(a, t + 0.6f, b, t + 0.6f, 2.4), line(a + 0.6f, t + 1.5f, a + 0.6f, FLOOR, 1.6), line(b - 0.6f, t + 1.5f, b - 0.6f, FLOOR, 1.6),
            line(a + 0.6f, FLOOR - 0.6f, b - 0.6f, FLOOR - 0.6f, 1.2))
    }

    fun spec(
        id: String, hip: Pt, torso: Float, handA: Pt, handB: Pt, footA: Pt = FOOT, footB: Pt = footA,
        hipB: Pt? = null, torsoB: Float? = null, handMid: Pt? = null, footMid: Pt? = null, farFoot: Pt? = null,
        elbowDir: Int = 1, kneeDir: Int = -1, focus: Focus = Focus.ARM, shapes: List<MotionShape> = emptyList(),
        cableAnchor: Pt? = null, propAtHip: Boolean = false, bench: BenchType = BenchType.NONE,
        limbMode: LimbMode = LimbMode.BOTH, restHand: Pt? = null, restFoot: Pt? = null,
    ) = MotionSpec(
        id = id, hip = hip, hipB = hipB, torso = torso, torsoB = torsoB, handA = handA, handB = handB, handMid = handMid,
        footA = footA, footB = footB, footMid = footMid, farFoot = farFoot, elbowDir = elbowDir, kneeDir = kneeDir,
        focus = focus, stackX = null, shapes = shapes, cableAnchor = cableAnchor, propAtHip = propAtHip, bench = bench,
        limbMode = limbMode, restHand = restHand, restFoot = restFoot,
    )

    fun build(): List<MotionSpec> {
        val l = mutableListOf<MotionSpec>()
        // --- Beine/Hüfte ---
        run {
            val hipB = p(36, 53); val tB = -58f
            val sA = sh(STAND, -90f); val sB = sh(hipB, tB)
            l += spec("squat", STAND, -90f, p(sA.x - 1, sA.y + 3), p(sB.x - 1, sB.y + 3), footA = p(48, 67), hipB = hipB, torsoB = tB, focus = Focus.LEG)
            val tF = -72f; val hipF = p(38, 53); val sF = sh(hipF, tF)
            l += spec("front_squat", STAND, -90f, p(sA.x + 5, sA.y + 4), p(sF.x + 5, sF.y + 4), footA = p(48, 67), hipB = hipF, torsoB = tF, focus = Focus.LEG)
        }
        l += spec("deadlift", p(36, 50), -35f, p(55, 58), p(47, 37.5f), footA = p(50, 67), hipB = STAND, torsoB = -90f, focus = Focus.LEG)
        l += spec("rdl", STAND, -90f, p(47, 37.5f), p(62, 53), footA = p(48, 67), hipB = p(40, 39), torsoB = -20f, focus = Focus.LEG)
        l += spec("kb_swing", p(38, 44), -35f, p(50, 57), p(68, 24), footA = p(49, 67), hipB = STAND, torsoB = -95f, focus = Focus.LEG)
        // Hüfte so tief, dass beide Füße in jeder Pose am Boden bleiben (die Beine reichen sonst nicht und der Fuß würde hüpfen).
        l += spec("lunge", p(44, 43), -90f, p(45, 43), p(45, 54), footA = p(58, 67), hipB = p(44, 54), farFoot = p(30, 67), focus = Focus.LEG)
        l += spec(
            // Schultern auf der Bank, Hüfte aus der Tiefe bis in die Waagrechte.
            "hip_thrust", p(54, 62), -158f, p(53, 60), p(54, 50.5f), footA = p(70, 67), hipB = p(55, 53), torsoB = -185f,
            focus = Focus.LEG, propAtHip = true, bench = BenchType.FLAT,
            shapes = listOf(pad(18, 57.5f, 38, 57.5f), line(22, 59, 22, FLOOR), line(35, 59, 35, FLOOR)),
        )
        l += spec(
            "leg_raise", p(52, 64.5f), 180f, p(51, 66.5f), p(51, 66.5f), elbowDir = -1, footA = p(81, 66), footB = p(56, 36), kneeDir = 1, focus = Focus.TORSO,
            shapes = listOf(pad(18, 68.2f, 84, 68.2f, 1.6)),
        )
        l += spec(
            "floor_crunch", p(52, 64.5f), 180f, p(27, 60), p(38, 46), footA = p(67, 67), torsoB = 225f, focus = Focus.TORSO,
            shapes = listOf(pad(18, 68.2f, 84, 68.2f, 1.6)),
        )
        // Mit Zusatzgewicht: eine Scheibe vor der Brust.
        l += l.last().copy(
            id = "floor_crunch_plate", handA = p(37, 56.5f), handB = p(46.5f, 47), prop = Prop.PLATE,
        )
        // --- Brust/Schulter/Trizeps ---
        // Bankdrücken: Stange startet über der unteren Brust (Ellbogen Richtung Hüfte, unter Brusthöhe), endet senkrecht über der Schulter.
        l += spec("bench", p(60, 47), 180f, p(45, 37.5f), p(38.5f, 25), footA = p(71, 67), elbowDir = BENCH_ELBOW, shapes = bench, bench = BenchType.FLAT)
        // Guillotine: die Stange senkt sich zum Hals, die Ellbogen stehen weit ab.
        l += spec("bench_guillotine", p(60, 47), 180f, p(37.5f, 40.8f), p(38.5f, 25), footA = p(71, 67), elbowDir = BENCH_ELBOW, shapes = bench, bench = BenchType.FLAT)
        // Pin Press: die Stange wird unten abgelegt und bleibt dort stehen, bevor es wieder hochgeht.
        l += spec("bench_pin", p(60, 47), 180f, p(45, 37.5f), p(38.5f, 25), footA = p(71, 67), elbowDir = BENCH_ELBOW, shapes = bench, bench = BenchType.FLAT)
            .copy(tempo = Tempo(4200, 0.36f, 0.62f, 0.69f))
        // Bankdrücken mit Ketten: wie die Langhantel-Bank, die Ketten hängen an der Stange und liegen am Boden; je höher die Stange,
        // desto mehr Kettenglieder heben vom Boden ab (Widerstand steigt nach oben).
        l += spec(
            "bench_chains", p(60, 47), 180f, p(45, 37.5f), p(38.5f, 25), footA = p(71, 67), elbowDir = BENCH_ELBOW,
            shapes = bench + listOf(
                MotionShape(ShapeKind.LINK, 42f, FLOOR - 0.8f, 0f, 0f, Follow.HAND, 1.7f, chain = true),
                dot(42, FLOOR - 1.2f, 1.7), dot(39.5f, FLOOR - 0.9f, 1.3),
            ),
            bench = BenchType.FLAT,
        )
        // Stehendes Kabeldrücken (Brustdrücken): Kabel von hinten, Hände drücken vor der Brust nach vorn.
        run {
            val ss = sh(STAND, -90f)
            l += spec(
                "cable_press_standing", STAND, -90f, p(ss.x + 4, ss.y + 9), p(ss.x + 21, ss.y + 5), footA = p(48, 67),
                cableAnchor = p(8, ss.y + 8), shapes = listOf(line(8, 8, 8, FLOOR, 2.0), line(8, ss.y + 8, 9, ss.y + 8, 2.4)),
            )
        }
        run {
            val hip = p(60, 51); val t = -150f; val s = sh(hip, t)
            l += spec(
                "incline_bench", hip, t, p(s.x + 3, s.y - 6), p(s.x + 8, s.y - 21), footA = p(73, 67), bench = BenchType.INCLINE,
                shapes = listOf(pad(s.x - 2, s.y + 5, hip.x + 2, hip.y + 4), line(hip.x - 4, hip.y + 4, hip.x - 4, FLOOR), line(s.x + 2, s.y + 7, s.x + 2, FLOOR)),
            )
        }
        // Schrägbankdrücken am Kabelzug: Die Bank steht mit dem Rücken zum Turm, das Kabel kommt von hinten unten.
        run {
            val hip = p(66, 51); val t = -145f; val s = sh(hip, t)
            l += spec(
                "incline_cable_press", hip, t, p(s.x + 4, s.y - 6), p(s.x + 12, s.y - 17), footA = p(79, 67), bench = BenchType.INCLINE, cableAnchor = p(8, 60),
                shapes = listOf(pad(s.x - 2, s.y + 5, hip.x + 2, hip.y + 4), line(hip.x - 4, hip.y + 4, hip.x - 4, FLOOR), line(s.x + 2, s.y + 7, s.x + 2, FLOOR)),
            )
        }
        // Umgekehrtes Rudern (Inverted/Suspended Row): Rückenlage unter der Stange, Fersen am Boden, Körper gestreckt;
        // die Brust wird zur Stange gezogen.
        l += spec(
            "inverted_row", p(41.3f, 60.1f), -12.3f, p(60, 34), p(60, 34), footA = p(12, 66.5f), hipB = p(37.4f, 50.5f), torsoB = -32.2f,
            kneeDir = 1, shapes = listOf(line(55, 34, 66, 34, 2.4), line(66, 34, 66, FLOOR, 2.2), line(55, 34, 55, 38, 1.6)),
        ).copy(elbowOut = true)
        // Liegestütz schräg von oben, im selben Stil wie die Griffweiten (GripMotions); ohne Griffwahl mittlere Weite.
        fun prone(id: String, prone: Prone) = MotionSpec(
            id = id, view = MotionView.FRONT, hip = p(50, 46), handA = p(0, 20), handB = p(0, 8), footA = p(0, 18), footB = p(0, 18),
            stackX = null, prone = prone,
        )
        l += prone("pushup", Prone(width = 9.5f))
        l += prone("pushup_hands_up", Prone(width = 9.5f, hands = 14f))
        l += prone("pushup_feet_up", Prone(width = 9.5f, feet = 14f))
        l += prone("pushup_dumbbell", Prone(width = 9.5f, dumbbells = true))
        l += prone("pushup_one_arm", Prone(width = 5f))
        // Füße auf dem Ball, von der Seite: Der Körper bleibt eine gerade Linie und dreht um die Füße.
        run {
            val ankle = p(18, 48.5f); val hand = p(65, 67)
            val leg = MotionEngine.THIGH + MotionEngine.SHIN
            val length = leg + MotionEngine.TORSO_LEN
            fun on(deg: Float, r: Float) = Pt(ankle.x + r * cos(rad(deg)), ankle.y + r * sin(rad(deg)))
            // Steilster Winkel, bei dem die Hand noch in Reichweite ist.
            fun tilt(reach: Float) = generateSequence(-60f) { it + 0.25f }.takeWhile { it < 30f }
                .first { d -> on(d, length).let { hypot(it.x - hand.x, it.y - hand.y) } <= reach }
            val a = tilt(21.7f); val b = tilt(12f)
            l += spec("pushup_ball", on(a, leg), a, hand, hand, footA = ankle, hipB = on(b, leg), torsoB = b, elbowDir = 1, kneeDir = 1, shapes = listOf(dot(17, 58.8f, 9)))
        }
        l += spec(
            // Unterarmstütz: Ellbogen unter der Schulter, der Körper bleibt gerade und hebt sich nur beim Atmen etwas.
            "plank", p(40.6f, 60.4f), -12.8f, p(73, 66.5f), p(73, 66.5f), footA = p(10.5f, 67), hipB = p(40.6f, 59.2f), torsoB = -10.6f, focus = Focus.TORSO,
        )
        l += spec(
            // Barren-Dips: frei hängend, Unterschenkel nach hinten angewinkelt, Füße nie am Boden.
            "dip_bars", p(47, 33), -84f, p(50, 33.5f), p(50, 33.5f), footA = p(42, 60), footB = p(43, 65), hipB = p(48, 41), torsoB = -76f, kneeDir = -1,
            shapes = listOf(line(40, 34, 64, 34, 2.4), line(61, 34, 61, FLOOR, 2.2), line(43, 34, 43, 45, 2.2)),
        )
        // Kabelcurl liegend mit SZ-Stange: Rückenlage auf der Bank, Füße zum Kabelturm, Oberarme bleiben am Körper.
        l += spec(
            "cable_curl_lying", p(60, 47), 180f, p(59.5f, 43.5f), p(40, 40.5f), handMid = p(49, 35), footA = p(71, 67), elbowDir = 1,
            cableAnchor = p(84, 52), bench = BenchType.FLAT, shapes = bench + listOf(line(86, 8, 86, FLOOR, 2.2), line(78, 8, 90, 8, 2.2), line(84, 50, 88, 50, 1.6)),
        )
        // Kabelcurl liegend am hohen Kabelzug: Kopf zum Turm, Oberarme senkrecht, Unterarme beugen Richtung Stirn.
        l += spec(
            "cable_curl_lying_high", p(60, 47), 180f, p(38.5f, 25), p(28, 40), handMid = p(30.5f, 28.5f), footA = p(71, 67), elbowDir = 1,
            cableAnchor = p(12, 9), bench = BenchType.FLAT, shapes = bench + listOf(line(10, 6, 10, FLOOR, 2.2), line(6, 6, 16, 6, 2.2), line(10, 9, 14, 9, 1.6)),
        )
        // Bank-Dips: Hände hinter dem Körper auf der Bank, Beine gestreckt nach vorn, Fersen am Boden.
        l += spec(
            "bench_dip", p(40, 44), -88f, p(35, 45), p(35, 45), footA = p(72, 67), hipB = p(41, 55), torsoB = -84f, elbowDir = 1, kneeDir = -1,
            bench = BenchType.FLAT,
            shapes = listOf(pad(18, 46.5f, 35, 46.5f), line(21, 48, 21, FLOOR), line(32, 48, 32, FLOOR)),
        )
        run {
            // Sitzend auf der Bank mit Rückenlehne.
            val hip = p(46, 53); val s = sh(hip, -92f)
            l += spec("overhead_press", hip, -92f, p(s.x + 5, s.y - 1), p(s.x + 3, s.y - 21), footA = p(60, 67), shapes = seatBench(hip, -92f), bench = BenchType.SEATED)
            l += spec("triceps_overhead", hip, -92f, p(s.x - 5, s.y - 5), p(s.x + 2, s.y - 21), footA = p(60, 67), shapes = seatBench(hip, -92f), bench = BenchType.SEATED)
            // Stehend ohne Bank. Damit die Stange über dem Kopf ins Bild passt, liegt der Boden hier tiefer.
            val low = 4.8f
            val st = p(STAND.x, STAND.y + low)
            val ss = sh(st, -90f)
            l += spec("overhead_press_standing", st, -90f, p(ss.x + 5, ss.y - 1), p(ss.x + 2.5f, ss.y - 21.4f), footA = p(47, 67 + low))
                .copy(floorY = FLOOR + low)
            l += spec("triceps_overhead_standing", st, -90f, p(ss.x - 5, ss.y - 5), p(ss.x + 2, ss.y - 21.4f), footA = p(47, 67 + low))
                .copy(floorY = FLOOR + low)
            // Sitzender Curl auf der Bank mit Lehne: wie der stehende Curl, Ellbogen bleibt am Körper.
            val c = sh(hip, -92f)
            l += spec(
                "curl_seated", hip, -92f, p(c.x + 1.5f, c.y + 21.8f), p(c.x + 7.1f, c.y + 2.6f), handMid = p(c.x + 17.3f, c.y + 13.8f),
                footA = p(60, 67), shapes = seatBench(hip, -92f), bench = BenchType.SEATED,
            )
        }
        // Frontheben: Arm fast gestreckt, Hand auf einem Kreisbogen um die Schulter bis auf Schulterhöhe.
        l += spec("front_raise", STAND, -90f, p(47.5f, 38.2f), p(68.3f, 15.5f), handMid = p(65.7f, 36.75f))
        // Aufrechtrudern: die Ellbogen führen nach oben und zeigen dabei nach hinten außen; am Kabelturm läuft die Rolle ganz unten.
        l += spec("upright_row", STAND, -90f, p(48, 37), p(50, 19), cableAnchor = p(92, 62))
        // Rear-Delt-Row mit Seil / Row to Neck: stehend am Kabelturm auf Schulterhöhe, Seil zum Gesicht, Ellbogen hoch und außen.
        l += spec("cable_row_rear_delt", STAND, -90f, p(67, 19), p(55, 17.5f), cableAnchor = p(92, 19)).copy(elbowOut = true)
        // Trizepsdrücken am Kabel: Ellbogen bleibt seitlich am Körper, nur der Unterarm bewegt sich.
        l += spec(
            "pushdown", STAND, -90f, p(53.1f, 18.6f), p(47.5f, 37.8f), handMid = p(63.3f, 29.8f), elbowDir = 1,
            cableAnchor = p(60, 3), shapes = listOf(line(60, 3, 60, FLOOR, 2.0)),
        )
        // Kickback: Oberarm parallel zum Rumpf nach hinten, der Unterarm streckt sich vom Hängen nach hinten.
        l += spec("kickback", p(40, 38), -22f, p(50.2f, 44.9f), p(40, 38), handMid = p(43, 44.5f), footA = p(46, 67), elbowDir = KICKBACK_ELBOW)
        l += MotionSpec(
            id = "lateral_raise_standing", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38),
            elbowA = p(2.5f, 10.5f), elbowB = p(10.5f, -1.5f), handA = p(4, 20), handB = p(20, -1),
            kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = null,
        )
        l += MotionSpec(
            id = "stretch", view = MotionView.FRONT, focus = Focus.TORSO, hip = p(50, 38),
            elbowA = p(2.5f, 10.5f), elbowB = p(4f, -9f), handA = p(4, 20), handB = p(-1, -16),
            kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = null,
        )
        benchVariants(l)
        // --- Rücken/Bizeps ---
        l += spec("bent_row", p(40, 38), -25f, p(61, 50), p(54, 40), footA = p(47, 67))
        // Curl: Ellbogen bleibt seitlich am Körper (x 46, y 27), die Hand beschreibt einen Kreisbogen um ihn.
        l += spec("curl", STAND, -90f, p(47.5f, 37.8f), p(53.1f, 18.6f), handMid = p(63.3f, 29.8f), elbowDir = 1)
        l += spec("face_pull", STAND, -90f, p(67, 18), p(52, 14), cableAnchor = p(94, 17), shapes = listOf(line(94, 6, 94, FLOOR, 2.0))).copy(elbowOut = true)
        l += spec(
            "pullup", p(47, 49.5f), -88f, p(48, 6), p(48, 6), footA = p(36, 62), footB = p(36, 50), hipB = p(46, 40), kneeDir = 1,
            shapes = listOf(line(34, 5, 64, 5, 2.4), line(62, 5, 62, FLOOR, 2.2)),
        )
        // --- Cardio ---
        val alternating = LimbMode.ALTERNATING
        // Laufen und Gehen: Standbein am Boden nach hinten, Schwungbein angehoben mit gebeugtem Knie nach vorn; Arme gegengleich.
        fun gait(id: String, hip: Pt, torso: Float, back: Pt, front: Pt, steps: List<Pt>, bob: Float, ms: Int, shapes: List<MotionShape>) =
            spec(id, hip, torso, back, front, footA = steps[0], footB = steps[steps.size / 2], limbMode = alternating, focus = Focus.LEG, shapes = shapes)
                .copy(footCycle = steps, armsSwing = true, hipBob = bob, footRoll = true, tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = ms))
        val runSteps = listOf(p(54, 65.5f), p(46, 66.5f), p(37, 66), p(28.5f, 61), p(26, 52), p(37, 50), p(50, 52), p(58, 58))
        val walkSteps = listOf(p(56, 65.5f), p(52, 66.7f), p(48, 66.7f), p(44, 66.7f), p(40, 66.3f), p(36, 64.5f), p(34.5f, 60.5f), p(40, 60), p(48, 62), p(54, 63))
        fun runner(id: String, shapes: List<MotionShape>) = gait(id, p(45, 39), -80f, p(42.5f, 32), p(61, 25), runSteps, 0.9f, 1100, shapes)
        fun walker(id: String, shapes: List<MotionShape>) = gait(id, p(45, 38.4f), -87f, p(38, 36), p(55, 34), walkSteps, 0.4f, 1500, shapes)
        val treadmill = listOf(pad(20, 69f, 80, 69f, 2.4), line(80, 68, 85, 32, 2.2), line(85, 32, 75, 34, 2.4))
        l += runner("run", emptyList())
        l += walker("walk", emptyList())
        l += runner("treadmill_run", treadmill)
        l += walker("treadmill_walk", treadmill)
        /** Pedalkreis bzw. -ellipse: oben nach vorn, unten nach hinten. */
        fun pedals(c: Pt, rx: Float, ry: Float) = List(8) { i -> rad(45f * i + 90f).let { p(c.x + rx * sin(it), c.y - ry * cos(it)) } }
        fun MotionSpec.pedaling(c: Pt, rx: Float, ry: Float, hub: Pt, ms: Int) = pedals(c, rx, ry).let { path ->
            val cranks = listOf(Follow.FOOT, Follow.FAR_FOOT).flatMap { f ->
                val a = path[if (f == Follow.FOOT) 0 else 4]
                listOf(MotionShape(ShapeKind.LINK, hub.x, hub.y, 1f, 1.8f, f, 1.6f), MotionShape(ShapeKind.LINE, a.x - 1.5f, a.y + 2.2f, a.x + 5.5f, a.y + 2.2f, f, 1.6f))
            }
            copy(footA = path[0], footB = path[4], footMid = null, footCycle = path, shapes = shapes + cranks, tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = ms))
        }
        l += spec(
            "elliptical", STAND, -88f, p(57, 28), p(67, 27), limbMode = alternating, focus = Focus.LEG,
            shapes = listOf(line(28, FLOOR, 86, FLOOR, 2.4), line(74, FLOOR, 74, 24, 2.2), line(74, 24, 70, 24, 2.4), dot(74, 60, 7)),
        ).copy(armsSwing = true).pedaling(p(47, 60.5f), 11f, 4f, p(74, 60), 1600)
        l += spec(
            "stepper", STAND, -78f, p(65, 34), p(65, 34), footA = p(49, 65), footB = p(53, 55), limbMode = alternating, focus = Focus.LEG,
            shapes = listOf(line(36, FLOOR, 76, FLOOR, 2.4), line(72, FLOOR, 68, 28, 2.2), line(68, 34, 62, 34, 2.4)) +
                listOf(Follow.FOOT to p(49, 65), Follow.FAR_FOOT to p(53, 55)).flatMap { (f, a) ->
                    listOf(MotionShape(ShapeKind.PAD, a.x - 2f, a.y + 2.4f, a.x + 7f, a.y + 2.4f, f, 2.6f), MotionShape(ShapeKind.LINK, 71f, 60f, 6f, 2.4f, f, 1.6f))
                },
        )
        // Treppe: Der Fuß tritt oben auf und fährt mit der Stufe nach unten, das andere Bein steigt nach.
        val climb = listOf(p(57, 55.5f), p(53.75f, 58), p(50.5f, 60.5f), p(47.25f, 63), p(44, 65.5f), p(43, 58), p(49, 51), p(56, 51))
        l += spec(
            "step_mill", p(46, 37), -80f, p(64, 33), p(64, 33), footA = climb[0], footB = climb[4], limbMode = alternating, focus = Focus.LEG,
            shapes = listOf(line(58, 33, 84, 33, 2.0), line(84, 33, 84, FLOOR, 2.2), line(30, FLOOR, 84, FLOOR, 2.2)),
        ).copy(footCycle = climb, treads = p(-13, 10), tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = 2200))
        l += spec(
            "jump_rope", p(46, 39), -90f, p(56, 35), p(55, 29), footA = p(47, 67), footB = p(47, 61), hipB = p(46, 33), focus = Focus.LEG,
        ).copy(jumpRope = true, tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = 1000))
        // Kraulen in Bauchlage: Hand zieht unter Wasser nach hinten und schwingt über Wasser nach vorn, Beine schlagen dreimal je Armzug.
        val stroke = listOf(p(83, 39), p(78, 53), p(66, 61), p(50, 56), p(43, 44), p(50, 27), p(64, 20), p(78, 27))
        val flutter = List(6) { p(11.5f, if (it % 2 == 0) 37 else 43) }
        l += spec(
            "swim", p(40, 40), 0f, stroke[0], stroke[4], footA = flutter[0], footB = flutter[1], limbMode = alternating,
            shapes = listOf(line(96, 35, 86, 33.5f, 1.2), line(86, 33.5f, 76, 35, 1.2), line(30, 33.5f, 18, 35, 1.2), line(18, 35, 6, 33.5f, 1.2)),
        ).copy(armsSwing = true, footAlongShin = true, modeLimb = Limb.LEG, handCycle = stroke, footCycle = flutter, tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = 2000))
        l += spec(
            "carry", p(45, 38.4f), -90f, p(46, 37.5f), p(46, 37.5f), footA = walkSteps[0], footB = walkSteps[5], focus = Focus.LEG,
        ).copy(footCycle = walkSteps, hipBob = 0.4f, footRoll = true, tempo = MotionEngine.DEFAULT_TEMPO.copy(millis = 1600))
        l += spec(
            "bike", p(42, 44), -62f, p(64, 33), p(64, 33), limbMode = alternating, focus = Focus.LEG,
            shapes = listOf(pad(37, 46.5f, 46, 46.5f, 2.4), line(42, 48, 52, 62, 2.0), line(52, 62, 66, 34, 2.0), line(62, 32, 68, 32, 2.0), line(52, 62, 52, FLOOR, 2.0), line(44, FLOOR, 64, FLOOR, 2.4)),
        ).pedaling(p(50.5f, 58.5f), 5.5f, 5.5f, p(52, 60.5f), 1100)
        l += l.single { it.id == "bike" }.let { b ->
            b.copy(id = "fan_bike", handA = p(60, 30), handB = p(68, 32), armsSwing = true, shapes = b.shapes + listOf(line(52, 62, 72, 59, 2.0), dot(72, 59, 7)))
        }
        l += spec(
            "recumbent_bike", p(28, 54), -112f, p(34, 55), p(34, 55), limbMode = alternating, focus = Focus.LEG,
            shapes = listOf(
                pad(22, 57.5f, 36, 57.5f), pad(18, 55, 11, 34), line(29, 59, 29, FLOOR, 2.2), line(18, FLOOR, 74, FLOOR, 2.4),
                dot(62, 58, 6), line(62, 58, 72, 34, 2.0), line(72, 34, 68, 32, 2.2),
            ),
        ).pedaling(p(51, 52), 5f, 5f, p(52, 54), 1200)
        l += spec(
            "row_erg", p(34, 60), -60f, p(62, 54), p(46, 46), footA = p(55, 64), hipB = p(22, 60), torsoB = -105f, focus = Focus.LEG,
            cableAnchor = p(84, 60), shapes = listOf(line(8, 65.5f, 86, 65.5f, 2.2), pad(55, 60, 58, 67, 2.4)),
        )
        l += BodyMotions.build()
        l += NamedMotions.build()
        // Mit einer Stange liegt das Gewicht auf dem Rücken statt in den hängenden Händen.
        for (id in listOf("lunge", "step_up", "split_squat_bench")) l += l.single { it.id == id }.let { s ->
            val a = sh(s.hip, s.torso); val b = sh(s.hipB ?: s.hip, s.torsoB ?: s.torso)
            s.copy(id = "${id}_bar", handA = p(a.x - 1, a.y + 3), handB = p(b.x - 1, b.y + 3))
        }
        return l
    }

    /** Übungen mit Bank, Kasten oder Schrägbank (Phase 18a). */
    private fun benchVariants(l: MutableList<MotionSpec>) {
        // Stirndrücken (Skull Crusher): Rückenlage auf der Flachbank, Oberarme fast senkrecht, Unterarme senken zur Stirn.
        l += spec(
            "skull_crusher", p(60, 47), 180f, p(26.1f, 40.6f), p(34.5f, 25.3f), handMid = p(22.3f, 28.6f), footA = p(71, 67),
            elbowDir = 1, shapes = bench, bench = BenchType.FLAT,
        )
        // Negativ-Bankdrücken: Kopf tiefer als Hüfte, Beine unter der Rolle eingehakt.
        run {
            val hip = p(60, 43); val t = 165f; val s = sh(hip, t)
            l += spec(
                "bench_decline", hip, t, p(s.x + 7, s.y - 9.5f), p(s.x + 2.5f, s.y - 21.5f), footA = p(78, 51), kneeDir = 1,
                bench = BenchType.DECLINE,
                shapes = listOf(pad(20, 55.5f, 64, 44.5f), line(26, 55, 26, FLOOR), line(58, 47, 58, FLOOR), line(58, 47, 76, 45, 1.8), dot(77, 46, 2.4)),
            )
        }
        // Bodendrücken: Rückenlage am Boden, Oberarme setzen am Boden auf.
        run {
            val s = p(38, 64.5f)
            l += spec("floor_press", p(60, 64.5f), 180f, p(s.x + 4.5f, s.y - 13), p(s.x + 0.5f, s.y - 22), footA = p(71, 67), kneeDir = -1, elbowDir = BENCH_ELBOW)
        }
        // Schrägbank-Curl: Rücken an der Schrägbank, Arme hängen hinter dem Rumpf, Ellbogen bleibt hinten.
        run {
            val hip = p(56, 51); val t = -130f; val s = sh(hip, t)
            val elbow = p(s.x - 0.3f, s.y + 11)
            l += spec(
                "incline_curl", hip, t, p(elbow.x - 0.2f, elbow.y + 11), p(elbow.x + 7.1f, elbow.y - 8.4f), handMid = p(elbow.x + 17.2f, elbow.y + 6.5f),
                footA = p(70, 67), bench = BenchType.INCLINE, shapes = seatBench(hip, t, 24f),
            )
        }
        // Scott-Curl am Preacher-Pult: Oberarme auf dem schrägen Polster.
        run {
            val hip = p(46, 53); val t = -80f; val s = sh(hip, t)
            l += spec(
                "preacher_curl", hip, t, p(s.x + 18, s.y + 13), p(s.x + 6, s.y - 4), footA = p(60, 67), bench = BenchType.PREACHER,
                shapes = stool(hip) + listOf(pad(s.x + 4, s.y + 5, s.x + 13, s.y + 11), line(s.x + 9, s.y + 10, s.x + 9, FLOOR, 1.8), line(s.x + 4, FLOOR, s.x + 14, FLOOR, 2.0)),
            )
        }
        // Konzentrationscurl: auf der Bank sitzend, vorgebeugt, Ellbogen innen am Oberschenkel; einarmig.
        run {
            val hip = p(42, 53); val t = -52f; val s = sh(hip, t)
            val elbow = p(s.x + 0.6f, s.y + 11)
            l += spec(
                "concentration_curl", hip, t, p(elbow.x + 0.5f, elbow.y + 11), p(elbow.x + 2.5f, elbow.y - 10.7f), handMid = p(elbow.x + 18.5f, elbow.y + 2.5f),
                footA = p(60, 67), bench = BenchType.FLAT, shapes = flat(26, 54, 56f),
                limbMode = LimbMode.SINGLE, restHand = p(55, 52),
            )
        }
        // Einarmiges Kurzhantelrudern: fernes Knie und ferne Hand auf der Bank, nahes Bein steht.
        run {
            val hip = p(38, 39); val t = -10f; val s = sh(hip, t)
            l += spec(
                "row_bench", hip, t, p(s.x + 1, s.y + 21.3f), p(s.x - 6, s.y + 11.3f), footA = p(45, 67), farFoot = p(18, 51.5f),
                bench = BenchType.FLAT, shapes = flat(12, 66, 52f),
                limbMode = LimbMode.SINGLE, restHand = p(s.x + 1, 51.5f),
            )
        }
        // Rudern bauchlings auf der Schrägbank (Brust gestützt), Füße auf den Zehen dahinter.
        run {
            val hip = p(34, 43); val t = -40f; val s = sh(hip, t)
            l += spec(
                "row_incline_bench", hip, t, p(s.x + 2, s.y + 21.3f), p(s.x - 5.5f, s.y + 11), footA = p(24, 67), kneeDir = -1,
                bench = BenchType.INCLINE, shapes = inclineSupport(hip, t),
            )
        }
        // Überzüge quer... hier längs auf der Flachbank: Arme gestreckt von über der Brust bis hinter den Kopf.
        l += spec(
            "pullover_bench", p(60, 47), 180f, p(39.5f, 25.5f), p(17.5f, 50), handMid = p(16.1f, 26.6f), footA = p(71, 67),
            elbowDir = -1, focus = Focus.ARM, bench = BenchType.FLAT, shapes = flat(20, 64),
        )
        // Wadenheben sitzend mit Gewicht auf den Knien.
        run {
            val hip = p(42, 50); val fA = p(57, 64); val fB = p(57, 59.5f)
            val kA = MotionEngine.ik(hip, fA, MotionEngine.THIGH, MotionEngine.SHIN, -1).first
            val kB = MotionEngine.ik(hip, fB, MotionEngine.THIGH, MotionEngine.SHIN, -1).first
            l += spec(
                "calf_seated_free", hip, -92f, p(kA.x - 1, kA.y - 3), p(kB.x - 1, kB.y - 3), footA = fA, footB = fB, focus = Focus.LEG,
                bench = BenchType.FLAT, shapes = flat(24, 50, 52.5f) + listOf(pad(59.5f, 66.3f, 66, 66.3f, 2.6)),
            ).copy(toeAnchor = p(61.7f, 63.8f))
        }
        // Step-up auf den Kasten: nahes Bein steigt, das hintere Bein folgt.
        run {
            val hipA = p(46, 45); val hipB = p(55.5f, 31.5f); val t = -82f
            val sA = sh(hipA, t); val sB = sh(hipB, t)
            l += spec(
                "step_up", hipA, t, p(sA.x + 1, sA.y + 21.5f), p(sB.x + 1, sB.y + 21.5f), footA = p(57, 60), hipB = hipB,
                farFoot = p(38, 67), focus = Focus.LEG, bench = BenchType.BOX, shapes = box(51, 72, 60.5f),
            )
        }
        // Bulgarische Kniebeuge: hinterer Fuß auf der Bank.
        run {
            val hipA = p(46, 38); val hipB = p(44, 51); val t = -86f
            val sA = sh(hipA, t); val sB = sh(hipB, t)
            l += spec(
                "split_squat_bench", hipA, t, p(sA.x + 1, sA.y + 21.5f), p(sB.x + 1, sB.y + 21.5f), footA = p(60, 67), hipB = hipB,
                farFoot = p(24, 51), focus = Focus.LEG, bench = BenchType.FLAT, shapes = flat(8, 30, 52f),
            )
        }
        // Box Squat (Kasten) und Kniebeuge zur Bank (Flachbank mit Beinen). Der Kasten ist ein Kasten, die Bank eine Bank.
        run {
            val hipB = p(36, 53); val tB = -58f
            val sA = sh(STAND, -90f); val sB = sh(hipB, tB)
            val back = p(sA.x - 1, sA.y + 3) to p(sB.x - 1, sB.y + 3)
            val boxShapes = box(24, 40, 56.5f)
            val benchShapes = flat(14, 42, 56.5f)
            l += spec("box_squat", STAND, -90f, back.first, back.second, footA = p(48, 67), hipB = hipB, torsoB = tB,
                focus = Focus.LEG, bench = BenchType.BOX, shapes = boxShapes)
            // Mit Ketten: die Ketten hängen an der Stange und liegen am Boden, je tiefer die Stange, desto mehr liegt auf dem Boden.
            l += spec("box_squat_chains", STAND, -90f, back.first, back.second, footA = p(48, 67), hipB = hipB, torsoB = tB,
                focus = Focus.LEG, bench = BenchType.BOX,
                shapes = boxShapes + listOf(
                    MotionShape(ShapeKind.LINK, back.first.x + 2f, FLOOR - 0.8f, 0f, 0f, Follow.HAND, 1.7f, chain = true, front = true),
                    dot(back.first.x + 2f, FLOOR - 1.2f, 1.7), dot(back.first.x - 0.5f, FLOOR - 0.9f, 1.3),
                ))
            l += spec("bench_squat", STAND, -90f, back.first, back.second, footA = p(48, 67), hipB = hipB, torsoB = tB,
                focus = Focus.LEG, bench = BenchType.FLAT, shapes = benchShapes)
            // Vorne (Frontkniebeuge zur Bank): Stange auf den Schultern vor dem Hals.
            val tF = -72f; val hipF = p(38, 53); val sF = sh(hipF, tF)
            l += spec("bench_squat_front", STAND, -90f, p(sA.x + 5, sA.y + 4), p(sF.x + 5, sF.y + 4), footA = p(48, 67), hipB = hipF, torsoB = tF,
                focus = Focus.LEG, bench = BenchType.FLAT, shapes = benchShapes)
            // Kurzhanteln: die Arme hängen gestreckt nach unten, die Hanteln neben den Beinen.
            l += spec("bench_squat_db", STAND, -90f, p(sA.x + 1, sA.y + 21.3f), p(sB.x + 1, sB.y + 21.3f), footA = p(48, 67), hipB = hipB, torsoB = tB,
                focus = Focus.LEG, bench = BenchType.FLAT, shapes = benchShapes)
            // Goblet: eine Kurzhantel senkrecht vor der Brust.
            val gA = p(sA.x + 6, sA.y + 8); val gB = p(sB.x + 6, sB.y + 8)
            fun gobletBell(c: Pt) = listOf(
                MotionShape(ShapeKind.LINE, c.x, c.y - 3.6f, c.x, c.y + 3.6f, Follow.HAND, 1.1f, front = true),
                MotionShape(ShapeKind.DOT, c.x, c.y - 3.6f, 0f, 0f, Follow.HAND, 1.9f, front = true),
                MotionShape(ShapeKind.DOT, c.x, c.y + 3.6f, 0f, 0f, Follow.HAND, 1.9f, front = true),
            )
            l += spec("bench_squat_goblet", STAND, -90f, gA, gB, footA = p(48, 67), hipB = hipB, torsoB = tB, elbowDir = 1,
                focus = Focus.LEG, bench = BenchType.FLAT, shapes = benchShapes + gobletBell(gA))
        }
        // Glute Bridge am Boden (ohne Bank).
        l += spec(
            "glute_bridge", p(54, 64.5f), 180f, p(56, 66.5f), p(56, 66.5f), footA = p(68, 67), hipB = p(54, 56), torsoB = 158.9f,
            focus = Focus.LEG, propAtHip = true, elbowDir = -1, shapes = listOf(pad(18, 68.2f, 84, 68.2f, 1.6)),
        )
        // Beinheben auf der Flachbank: Hände greifen hinter dem Kopf, gestreckte Beine bis senkrecht.
        l += spec(
            "leg_raise_bench", p(54, 47), 180f, p(25, 50), p(25, 50), footA = p(83, 48), footB = p(57, 18), kneeDir = 1, elbowDir = -1,
            focus = Focus.TORSO, bench = BenchType.FLAT, shapes = flat(22, 58),
        ).copy(footRoll = true)
        // Crunch auf der Negativbank: Füße unter der Rolle, Oberkörper rollt auf.
        run {
            val hip = p(60, 44); val tA = 163f; val tB = 250f
            val sA = sh(hip, tA); val sB = sh(hip, tB)
            l += spec(
                "decline_crunch", hip, tA, p(sA.x + 2, sA.y - 3), p(sB.x + 3, sB.y - 1), torsoB = tB, footA = p(78, 51), kneeDir = 1,
                focus = Focus.TORSO, bench = BenchType.DECLINE,
                shapes = listOf(pad(20, 57.5f, 64, 46.5f), line(26, 57, 26, FLOOR), line(58, 49, 58, FLOOR), line(58, 49, 76, 45, 1.8), dot(77, 46, 2.4)),
            )
        }
        // Handgelenkscurl: auf der Bank sitzend, Unterarme auf den Oberschenkeln, nur die Hände bewegen sich.
        l += spec(
            "wrist_curl", p(40, 52), -42f, p(63, 53), p(63.5f, 48.5f), footA = p(58, 67), elbowDir = -1,
            bench = BenchType.FLAT, shapes = flat(20, 48, 55f),
        )
        // Flys auf der Flachbank (Vorderansicht vom Fußende): Arme fast gestreckt im Bogen über die Brust.
        val lyingBench = listOf(pad(41, 50.5f, 59, 50.5f), line(43, 52, 43, FLOOR, 1.8), line(57, 52, 57, FLOOR, 1.8))
        l += MotionSpec(
            id = "fly_bench", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 46), lying = true,
            elbowA = p(10.5f, 3), elbowB = p(-1, -10.5f), handA = p(20.5f, 6), handB = p(-5.5f, -20), handMid = p(22, -23),
            kneeA = p(9, -3), footA = p(13, 19), footB = p(13, 19), stackX = null, bench = BenchType.FLAT, shapes = lyingBench,
            cableAnchor = p(88, 66),
        ).also { flat ->
            // Schrägbank in Dreiviertelansicht, damit Lehne und Armbahn (schräg nach vorne oben) zu sehen sind.
            val incline = flat.copy(
                id = "fly_incline", lying = false, oblique = true, hip = p(50, 52), bench = BenchType.INCLINE,
                shapes = listOf(
                    pad(38, 31, 48, 49, w = 12), pad(46, 56.5f, 59, 56.5f), line(52, 58, 52, FLOOR, 2.2), line(41, 42, 38, FLOOR, 2.0), line(34, FLOOR, 60, FLOOR, 2.2),
                ),
            )
            l += incline
            l += incline.copy(id = "fly_incline_twist", twist = true)
            // Negativbank vom Kopfende: Kopf unten, Hüfte oben, Füße unter der Rolle.
            l += flat.copy(
                id = "fly_decline", hold = GripHold.NEUTRAL, lying = false, hip = p(50, 35), lean = 120f, kneeA = p(5, -7), footA = p(7, 4), footB = p(7, 4), bench = BenchType.DECLINE,
                shapes = listOf(
                    pad(50, 34, 50, 50, w = 15), pad(39, 31, 61, 31), pad(37, 41, 63, 41), line(50, 31, 50, 41, 2.0),
                    line(44, 54, 42, FLOOR, 2.0), line(56, 54, 58, FLOOR, 2.0), line(38, FLOOR, 62, FLOOR, 2.0),
                ),
            )
        }
        // Around the Worlds: auf der Bank liegend, Blick von oben. Die Hanteln kreisen in Bankhöhe von den Hüften über die Seiten hinter den Kopf.
        l += MotionSpec(
            id = "around_worlds", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 46),
            elbowA = p(3.5f, 10), elbowB = p(3.5f, -10), elbowMid = p(17.5f, 0), handA = p(3, 20), handB = p(1, -20.5f), handMid = p(41, 0),
            kneeA = p(6, 9), footA = p(7, 20), footB = p(7, 20), stackX = null, bench = BenchType.FLAT, floorY = 90f,
            shapes = listOf(pad(50, 15, 50, 46, 13.0)),
        )
        // Seitheben sitzend auf der Bank (Vorderansicht).
        l += MotionSpec(
            id = "lateral_raise_seated", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 52),
            elbowA = p(2.5f, 10.5f), elbowB = p(10.5f, -1.5f), handA = p(4, 20), handB = p(20, -1),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15), stackX = null, bench = BenchType.FLAT,
            shapes = listOf(pad(42, 55.5f, 58, 55.5f), line(44, 57, 44, FLOOR, 1.8), line(56, 57, 56, FLOOR, 1.8)),
        )

        // Seitliches Rumpfheben an der 45°-Bank (Hyperextension-Bank, seitlich liegend): Hüfte auf dem Polster, Füße an der Rolle,
        // der Oberkörper beugt sich seitlich nach unten und hebt sich bis in die Verlängerung der Beine. Gewicht: keins, Scheibe vor der
        // Brust oder Kurzhantel am gestreckten Arm (Hand über dem Kopf in der Verlängerung des Rumpfes).
        for ((id, load) in listOf("side_bend_45" to Prop.NONE, "side_bend_45_plate" to Prop.PLATE, "side_bend_45_db" to Prop.DUMBBELL)) {
            val hip = p(50, 34)
            val tA = 10f; val tB = -56f
            val inv = 0.70710678f
            val d = p(-inv, inv) // vom Hüftgelenk zu den Füßen
            val n = p(inv, inv)  // senkrecht dazu, zur Bankseite
            val ankle = p(hip.x + d.x * 29.9f, hip.y + d.y * 29.9f)
            val reachT = p(hip.x + d.x * 34f, hip.y + d.y * 34f) // Ziel jenseits der Reichweite: Beine bleiben gestreckt
            fun reach(deg: Float): Pt {
                val u = p(cos(rad(deg)), sin(rad(deg)))
                val s0 = sh(hip, deg)
                return when (load) {
                    // Scheibe an die Brust gedrückt
                    Prop.PLATE -> p(hip.x + u.x * 14f, hip.y + u.y * 14f)
                    // (Arme werden in drawSideLying gezeichnet: oberer Arm am Körper, unterer hängt mit der Hantel nach unten)
                    Prop.DUMBBELL -> p(s0.x + u.x * 21.5f + u.y * 4f, s0.y + u.y * 21.5f - u.x * 4f)
                    // Ohne Gewicht: Hände vor der Brust verschränkt
                    else -> p(hip.x + u.x * 15f, hip.y + u.y * 15f)
                }
            }
            val hA = reach(tA); val hB = reach(tB); val hM = reach((tA + tB) / 2f)
            val ctrl = p(2 * hM.x - (hA.x + hB.x) / 2f, 2 * hM.y - (hA.y + hB.y) / 2f)
            fun at(o: Pt, k: Float, dd: Pt = d) = p(o.x + dd.x * k, o.y + dd.y * k)
            // Großes Hüftpolster direkt unter dem seitlich liegenden Körper, Fußrolle über den Knöcheln, Rahmen parallel zu den Beinen.
            val padA = at(at(hip, 10.2f, n), 1f); val padB = at(at(hip, 10.2f, n), 16f)
            val under = at(ankle, 12f, n)
            val frameTop = at(at(hip, 15f, n), 17f)
            val plateC = at(ankle, 7f); val rollA = at(plateC, 10f, n); val rollB = at(plateC, -10f, n)
            val holdA = at(at(ankle, -8.5f, n), -1f); val holdB = at(at(ankle, -8.5f, n), 7f)
            val bench = listOf(
                pad(padA.x, padA.y, padB.x, padB.y, 7f),
                line(frameTop.x, frameTop.y, under.x, under.y, 2.0),
                line((padA.x + padB.x) / 2 + 3, (padA.y + padB.y) / 2 + 3, 66, FLOOR, 2.0),
                line(under.x, under.y, 38, FLOOR, 1.8),
                line(38, FLOOR, 68, FLOOR, 2.2),
                pad(holdA.x, holdA.y, holdB.x, holdB.y, 3.4f),
                line(rollA.x, rollA.y, rollB.x, rollB.y, 2.0),
            )
            l += spec(
                id, hip, tA, hA, hB, torsoB = tB, handMid = ctrl, footA = reachT, farFoot = p(reachT.x, reachT.y + 2.6f),
                focus = Focus.TORSO, shapes = bench,
            ).copy(prop = load, sideLying = true, footAlongShin = true)
        }

        // Dragon Flag auf der Flachbank: Schultern liegen fest auf der Bank, die Hände halten hinter dem Kopf, der Körper bleibt eine gerade Linie
        // (Tuck: Knie angezogen) und senkt sich von der Diagonalen bis knapp über die Bank. Stufen: Tuck, ein Bein gestreckt, voll gestreckt.
        for ((id, legs) in listOf("dragon_flag_tuck" to 0, "dragon_flag_one_leg" to 1, "dragon_flag" to 2)) {
            val sPiv = p(34, 50)
            val thA = 60f; val thB = 15f
            fun dirOf(th: Float) = p(cos(rad(th)), -sin(rad(th)))
            fun hipOf(th: Float) = dirOf(th).let { p(sPiv.x + 22f * it.x, sPiv.y + 22f * it.y) }
            fun foot(th: Float, tucked: Boolean): Pt {
                val h = hipOf(th); val d = dirOf(th)
                val k = if (tucked) 4f else 34f
                return p(h.x + d.x * k, h.y + d.y * k)
            }
            val thM = (thA + thB) / 2f
            fun ctrl(a: Pt, b: Pt, m: Pt) = p(2 * m.x - (a.x + b.x) / 2f, 2 * m.y - (a.y + b.y) / 2f)
            val hip = hipOf(thA); val hipB = hipOf(thB)
            val hipMid = ctrl(hip, hipB, hipOf(thM))
            val nearTuck = legs == 0
            val farTuck = legs <= 1
            val nA = foot(thA, nearTuck); val nB = foot(thB, nearTuck); val nM = ctrl(nA, nB, foot(thM, nearTuck))
            val fA = foot(thA, farTuck); val fB = foot(thB, farTuck); val fM = ctrl(fA, fB, foot(thM, farTuck))
            val hands = p(13, 58.1f)
            val bench = listOf(
                pad(8, 58.1f, 60, 58.1f), line(18, 59.5f, 18, FLOOR, 1.8), line(54, 59.5f, 54, FLOOR, 1.8),
            )
            l += spec(
                id, hip, 180f - thA, hands, hands, hipB = hipB, torsoB = 180f - thB, footA = nA, footB = nB, footMid = nM,
                farFoot = fA, focus = Focus.TORSO, shapes = bench, bench = BenchType.FLAT,
            ).copy(hipMid = hipMid, farFootB = fB, farFootMid = fM, headOffset = p(-7f, 1.8f), footAlongShin = true)
        }
    }
}
