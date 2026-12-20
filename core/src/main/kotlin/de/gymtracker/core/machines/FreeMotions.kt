package de.gymtracker.core.machines

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bewegungsmuster für freie Gewichte, Kabel, Körpergewicht und Cardio (selbst entworfen).
 * Das Gewicht in der Hand ([Prop]) setzt [MotionResolver] passend zum Equipment.
 */
internal object FreeMotions {
    private fun p(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())
    private fun line(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 1.8f) =
        MotionShape(ShapeKind.LINE, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), Follow.NONE, w.toFloat())
    private fun pad(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 3.2f) =
        MotionShape(ShapeKind.PAD, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), Follow.NONE, w.toFloat())

    private fun rad(d: Float) = d * PI.toFloat() / 180f
    private fun sh(hip: Pt, torso: Float) =
        Pt(hip.x + MotionEngine.TORSO_LEN * cos(rad(torso)), hip.y + MotionEngine.TORSO_LEN * sin(rad(torso)))

    private const val BENCH_ELBOW = 1
    private const val KICKBACK_ELBOW = 1
    private val STAND = p(46, 38)
    private val FOOT = p(47, 67)
    private val FLOOR = MotionEngine.FLOOR_Y

    /** Flachbank, Oberkante y = 50. */
    private val bench = listOf(pad(22, 50.5f, 64, 50.5f), line(26, 52, 26, FLOOR), line(60, 52, 60, FLOOR))
    /** Hocker ohne Lehne. */
    private fun stool(hip: Pt) = listOf(pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f), line(hip.x, hip.y + 4.5f, hip.x, FLOOR, 2.2))

    private fun spec(
        id: String, hip: Pt, torso: Float, handA: Pt, handB: Pt, footA: Pt = FOOT, footB: Pt = footA,
        hipB: Pt? = null, torsoB: Float? = null, handMid: Pt? = null, footMid: Pt? = null, farFoot: Pt? = null,
        elbowDir: Int = 1, kneeDir: Int = -1, focus: Focus = Focus.ARM, shapes: List<MotionShape> = emptyList(),
        cableAnchor: Pt? = null, propAtHip: Boolean = false,
    ) = MotionSpec(
        id = id, hip = hip, hipB = hipB, torso = torso, torsoB = torsoB, handA = handA, handB = handB, handMid = handMid,
        footA = footA, footB = footB, footMid = footMid, farFoot = farFoot, elbowDir = elbowDir, kneeDir = kneeDir,
        focus = focus, stackX = null, shapes = shapes, cableAnchor = cableAnchor, propAtHip = propAtHip,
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
        l += spec("lunge", p(44, 38), -90f, p(45, 38), p(45, 51), footA = p(60, 67), hipB = p(44, 51), farFoot = p(26, 67), focus = Focus.LEG)
        l += spec(
            // Schultern auf der Bank, Hüfte aus der Tiefe bis in die Waagrechte.
            "hip_thrust", p(54, 62), -158f, p(53, 60), p(54, 50.5f), footA = p(70, 67), hipB = p(55, 53), torsoB = -185f,
            focus = Focus.LEG, propAtHip = true,
            shapes = listOf(pad(18, 57.5f, 38, 57.5f), line(22, 59, 22, FLOOR), line(35, 59, 35, FLOOR)),
        )
        l += spec(
            "leg_raise", p(52, 64.5f), 180f, p(45, 66), p(45, 66), elbowDir = -1, footA = p(81, 66), footB = p(56, 36), kneeDir = 1, focus = Focus.TORSO,
            shapes = listOf(pad(18, 68.2f, 84, 68.2f, 1.6)),
        )
        l += spec(
            "floor_crunch", p(52, 64.5f), 180f, p(27, 60), p(32, 49), footA = p(67, 67), torsoB = 218f, focus = Focus.TORSO,
            shapes = listOf(pad(18, 68.2f, 84, 68.2f, 1.6)),
        )
        // --- Brust/Schulter/Trizeps ---
        // Bankdrücken: Stange startet über der unteren Brust (Ellbogen Richtung Hüfte, unter Brusthöhe), endet senkrecht über der Schulter.
        l += spec("bench", p(60, 47), 180f, p(45, 37.5f), p(38.5f, 25), footA = p(71, 67), elbowDir = BENCH_ELBOW, shapes = bench)
        run {
            val hip = p(60, 51); val t = -150f; val s = sh(hip, t)
            l += spec(
                "incline_bench", hip, t, p(s.x + 3, s.y - 6), p(s.x + 8, s.y - 21), footA = p(73, 67),
                shapes = listOf(pad(s.x - 2, s.y + 5, hip.x + 2, hip.y + 4), line(hip.x - 4, hip.y + 4, hip.x - 4, FLOOR), line(s.x + 2, s.y + 7, s.x + 2, FLOOR)),
            )
        }
        l += spec(
            "pushup", p(41, 54), -25f, p(61, 67), p(61, 67), footA = p(17, 67), hipB = p(41, 60), torsoB = -12f, elbowDir = 1, kneeDir = 1,
        )
        l += spec(
            "plank", p(40, 56.5f), -14f, p(71, 66.5f), p(71, 66.5f), footA = p(16, 67), hipB = p(40, 54.5f), elbowDir = 1, kneeDir = 1, focus = Focus.TORSO,
        )
        l += spec(
            // Barren-Dips: frei hängend, Unterschenkel nach hinten angewinkelt, Füße nie am Boden.
            "dip_bars", p(47, 33), -84f, p(50, 33.5f), p(50, 33.5f), footA = p(42, 60), footB = p(43, 65), hipB = p(48, 41), torsoB = -76f, kneeDir = -1,
            shapes = listOf(line(40, 34, 64, 34, 2.4), line(61, 34, 61, FLOOR, 2.2), line(43, 34, 43, 45, 2.2)),
        )
        // Kabelcurl liegend mit SZ-Stange: Rückenlage auf der Bank, Füße zum Kabelturm, Oberarme bleiben am Körper.
        l += spec(
            "cable_curl_lying", p(60, 47), 180f, p(59.5f, 43.5f), p(40, 40.5f), handMid = p(49, 35), footA = p(71, 67), elbowDir = 1,
            cableAnchor = p(84, 52), shapes = bench + listOf(line(86, 8, 86, FLOOR, 2.2), line(78, 8, 90, 8, 2.2), line(84, 50, 88, 50, 1.6)),
        )
        // Kabelcurl liegend am hohen Kabelzug: Kopf zum Turm, Oberarme senkrecht, Unterarme beugen Richtung Stirn.
        l += spec(
            "cable_curl_lying_high", p(60, 47), 180f, p(38.5f, 25), p(28, 40), handMid = p(30.5f, 28.5f), footA = p(71, 67), elbowDir = 1,
            cableAnchor = p(12, 9), shapes = bench + listOf(line(10, 6, 10, FLOOR, 2.2), line(6, 6, 16, 6, 2.2), line(10, 9, 14, 9, 1.6)),
        )
        // Bank-Dips: Hände hinter dem Körper auf der Bank, Beine gestreckt nach vorn, Fersen am Boden.
        l += spec(
            "bench_dip", p(40, 44), -88f, p(35, 45), p(35, 45), footA = p(72, 67), hipB = p(41, 55), torsoB = -84f, elbowDir = 1, kneeDir = -1,
            shapes = listOf(pad(18, 46.5f, 35, 46.5f), line(21, 48, 21, FLOOR), line(32, 48, 32, FLOOR)),
        )
        run {
            val hip = p(46, 53); val s = sh(hip, -92f)
            l += spec("overhead_press", hip, -92f, p(s.x + 5, s.y - 1), p(s.x + 3, s.y - 21), footA = p(60, 67), shapes = stool(hip))
            l += spec("triceps_overhead", hip, -92f, p(s.x - 5, s.y - 5), p(s.x + 2, s.y - 21), footA = p(60, 67), shapes = stool(hip))
        }
        // Frontheben: Arm fast gestreckt, Hand auf einem Kreisbogen um die Schulter bis auf Schulterhöhe.
        l += spec("front_raise", STAND, -90f, p(47.5f, 38.2f), p(68.3f, 15.5f), handMid = p(65.7f, 36.75f))
        l += spec("upright_row", STAND, -90f, p(48, 37), p(50, 19), elbowDir = -1)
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
        // --- Rücken/Bizeps ---
        l += spec("bent_row", p(40, 38), -25f, p(61, 50), p(54, 40), footA = p(47, 67))
        // Curl: Ellbogen bleibt seitlich am Körper (x 46, y 27), die Hand beschreibt einen Kreisbogen um ihn.
        l += spec("curl", STAND, -90f, p(47.5f, 37.8f), p(53.1f, 18.6f), handMid = p(63.3f, 29.8f), elbowDir = 1)
        l += spec("face_pull", STAND, -90f, p(67, 18), p(52, 14), elbowDir = -1, cableAnchor = p(94, 17), shapes = listOf(line(94, 6, 94, FLOOR, 2.0)))
        l += spec(
            "pullup", p(47, 52), -88f, p(48, 6), p(48, 6), footA = p(36, 62), footB = p(36, 50), hipB = p(46, 40), kneeDir = 1,
            shapes = listOf(line(34, 5, 64, 5, 2.4), line(62, 5, 62, FLOOR, 2.2)),
        )
        // --- Cardio ---
        l += spec(
            "run", STAND, -84f, p(40, 35), p(56, 30), footA = p(62, 64), footB = p(32, 62), footMid = p(47, 58), farFoot = p(47, 67), elbowDir = 1,
            focus = Focus.LEG, shapes = listOf(pad(22, 68.6f, 76, 68.6f, 1.8)),
        )
        l += spec(
            "carry", STAND, -90f, p(47, 37.5f), p(47, 37.5f), footA = p(56, 67), footB = p(40, 67), footMid = p(48, 61), farFoot = p(47, 67),
            focus = Focus.LEG,
        )
        l += spec(
            "bike", p(42, 44), -62f, p(64, 33), p(64, 33), footA = p(46, 64), footB = p(58, 52), footMid = p(66, 64), focus = Focus.LEG,
            shapes = listOf(pad(37, 46.5f, 46, 46.5f, 2.4), line(42, 48, 52, 62, 2.0), line(52, 62, 66, 34, 2.0), line(62, 32, 68, 32, 2.0), line(52, 62, 52, FLOOR, 2.0), line(44, FLOOR, 64, FLOOR, 2.4)),
        )
        l += spec(
            "row_erg", p(34, 60), -60f, p(62, 54), p(46, 46), footA = p(55, 64), hipB = p(22, 60), torsoB = -105f, focus = Focus.LEG,
            cableAnchor = p(84, 60), shapes = listOf(line(8, 65.5f, 86, 65.5f, 2.2), pad(55, 60, 58, 67, 2.4)),
        )
        return l
    }
}
