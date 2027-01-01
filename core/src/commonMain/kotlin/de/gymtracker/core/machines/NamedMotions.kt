package de.gymtracker.core.machines

import de.gymtracker.core.machines.FreeMotions.FLOOR
import de.gymtracker.core.machines.FreeMotions.STAND
import de.gymtracker.core.machines.FreeMotions.dot
import de.gymtracker.core.machines.FreeMotions.flat
import de.gymtracker.core.machines.FreeMotions.inclineSupport
import de.gymtracker.core.machines.FreeMotions.line
import de.gymtracker.core.machines.FreeMotions.p
import de.gymtracker.core.machines.FreeMotions.pad
import de.gymtracker.core.machines.FreeMotions.sh
import de.gymtracker.core.machines.FreeMotions.spec

/** Übungen, die vorher die Bewegung einer anderen Übung gezeigt haben (z. B. Good Morning als Kreuzheben, Halo als Seitheben). */
internal object NamedMotions {
    private val MAT = pad(12, 68.2f, 90, 68.2f, 1.6)
    /** Zusätzlicher Platz nach unten, damit ein Gewicht über dem Kopf ins Bild passt. */
    private const val LOW = 4.8f
    private fun via(a: Pt, m: Pt, b: Pt) = Pt(2 * m.x - (a.x + b.x) / 2f, 2 * m.y - (a.y + b.y) / 2f)
    private fun carried(x: Float, y: Float, r: Float) = MotionShape(ShapeKind.DOT, x, y, follow = Follow.HAND, width = r, front = true)

    fun build(): List<MotionSpec> = legs() + core() + arms() + pulls()

    private fun legs(): List<MotionSpec> = buildList {
        val s = sh(STAND, -90f)
        val backA = p(s.x - 1, s.y + 3)
        val down = p(36, 53); val sDown = sh(down, -58f)
        // Good Morning: die Stange liegt auf dem Rücken, der Oberkörper neigt sich aus der Hüfte.
        run {
            val hipB = p(39, 39.5f); val sB = sh(hipB, -18f)
            add(spec("good_morning", STAND, -90f, backA, p(sB.x - 2, sB.y + 1.5f), footA = p(48, 67), hipB = hipB, torsoB = -18f, focus = Focus.LEG))
        }
        // Kniebeuge mit Kurzhanteln: Arme hängen gestreckt neben dem Körper.
        add(spec("squat_db", STAND, -90f, p(s.x + 1, s.y + 21.3f), p(sDown.x + 1, sDown.y + 21.3f), footA = p(48, 67), hipB = down, torsoB = -58f, focus = Focus.LEG))
        // Kniende Kniebeuge: das Gesäß senkt sich bis zu den Fersen.
        run {
            val up = p(43, 51.1f); val low = p(33.5f, 58); val a = sh(up, -88f); val b = sh(low, -65f)
            add(spec("kneeling_squat", up, -88f, p(a.x - 1, a.y + 3), p(b.x - 1, b.y + 3), footA = p(29, 67), hipB = low, torsoB = -65f, focus = Focus.LEG, shapes = listOf(MAT)))
        }
        // Pistol Squat: ein Bein trägt, das andere bleibt gestreckt vorn in der Luft.
        run {
            val hipB = p(37, 54); val sB = sh(hipB, -58f)
            val front = spec("pistol_squat", STAND, -90f, p(s.x + 8, s.y + 8), p(sB.x + 9, sB.y + 7), footA = p(48, 67), hipB = hipB, torsoB = -58f, farFoot = p(67, 58), focus = Focus.LEG)
                .copy(farFootB = p(66.5f, 57))
            add(front)
            add(front.copy(id = "pistol_squat_bar", handA = backA, handB = p(sB.x - 1, sB.y + 3)))
        }
        // Sissy Squat: Knie schieben nach vorn, Oberkörper und Oberschenkel bleiben in einer Linie und lehnen zurück.
        run {
            val hipB = p(43, 52); val sB = sh(hipB, -112f)
            add(spec("sissy_squat", STAND, -90f, p(s.x + 4, s.y + 8), p(sB.x + 5, sB.y + 7), footA = p(45, 67), footB = p(45, 64.5f), hipB = hipB, torsoB = -112f, focus = Focus.LEG).copy(toeAnchor = p(50, 67.5f)))
        }
        // Sprungkniebeuge: aus der Hocke vom Boden abheben.
        run {
            val hipB = p(46, 32); val sB = sh(hipB, -88f)
            add(
                spec("jump_squat", down, -58f, p(sDown.x - 1, sDown.y + 3), p(sB.x - 1, sB.y + 3), footA = p(48, 67), footB = p(47, 61.5f), footMid = p(48, 69), hipB = hipB, torsoB = -88f, focus = Focus.LEG)
                    .copy(tempo = Tempo(1800, 0.2f, 0.5f, 0.54f)),
            )
        }
        // Ausfallschritt mit dem Gewicht über dem Kopf.
        add(spec("overhead_lunge", p(44, 43 + LOW), -90f, p(45, 4.5f), p(45, 15.5f), footA = p(58, 67 + LOW), hipB = p(44, 54 + LOW), farFoot = p(30, 67 + LOW), focus = Focus.LEG).copy(floorY = FLOOR + LOW))
        // Beinbeuger in der Brücke: die Hüfte bleibt oben, die Fersen ziehen den Ball bzw. die Gleiter heran.
        val curl = spec(
            "leg_curl_slide", p(54, 57), 161f, p(56, 66.5f), p(56, 66.5f), footA = p(81, 66), footB = p(67, 66), focus = Focus.LEG, elbowDir = -1,
            shapes = listOf(MAT, MotionShape(ShapeKind.PAD, 79f, 67.6f, 85f, 67.6f, Follow.FOOT, 2.6f)),
        )
        add(curl)
        add(curl.copy(id = "leg_curl_ball", hip = p(54, 54), torso = 153f, footA = p(81, 54), footB = p(66, 54), shapes = listOf(MAT, MotionShape(ShapeKind.DOT, 80f, 61.4f, follow = Follow.FOOT, width = 6.4f))))
    }

    private fun core(): List<MotionSpec> = buildList {
        // Kettlebell zwischen den Beinen durchreichen (auch als Achter): halbe Hocke, das Gewicht pendelt von vorn nach hinten.
        run {
            val hip = p(37, 47); val s = sh(hip, -38f)
            add(spec("kb_between_legs", hip, -38f, p(s.x + 7, s.y + 19), p(s.x - 11, s.y + 18.5f), handMid = p(s.x - 2, s.y + 25), footA = p(49, 67), focus = Focus.TORSO))
        }
        // Sit-up: anders als beim Crunch richtet sich der ganze Oberkörper auf.
        run {
            val hip = p(52, 64.5f); val end = 262f; val a = sh(hip, 180f); val b = sh(hip, end)
            val situp = spec("situp", hip, 180f, p(a.x - 3, a.y - 4.5f), p(b.x + 3.5f, b.y - 3), handMid = via(p(a.x - 3, a.y - 4.5f), p(33.5f, 44), p(b.x + 3.5f, b.y - 3)), torsoB = end, footA = p(69, 67), focus = Focus.TORSO, shapes = listOf(MAT))
            add(situp)
            add(situp.copy(id = "situp_press", handA = p(a.x + 5, a.y - 9), handB = p(b.x + 1, b.y - 21), handMid = null))
        }
        // Gesäß aus dem Unterarmstütz zur Decke schieben.
        add(spec("plank_pike", p(40.6f, 60), -12f, p(73, 66.5f), p(73, 66.5f), footA = p(10.5f, 67), footB = p(16, 67), hipB = p(41.5f, 47), torsoB = 22f, focus = Focus.TORSO))
        // Medizinball-Slam: von über dem Kopf auf den Boden.
        run {
            val top = p(STAND.x, STAND.y + LOW); val a = p(49, 4.6f); val b = p(60, 61 + LOW)
            add(
                spec("ball_slam", top, -90f, a, b, handMid = via(a, p(69, 33), b), footA = p(47, 67 + LOW), hipB = p(37, 47 + LOW), torsoB = -28f, focus = Focus.TORSO, shapes = listOf(carried(a.x, a.y, 3.6f)))
                    .copy(floorY = FLOOR + LOW, tempo = Tempo(2200, 0.15f, 0.4f, 0.55f)),
            )
        }
        // Windmühle: ein Arm hält die Kettlebell über dem Kopf, der andere gleitet am Bein nach unten.
        add(
            spec("windmill", p(48, 41), -66f, p(50, 20), p(56, 20.5f), torsoB = -12f, footA = p(48, 74), focus = Focus.TORSO)
                .copy(prop = Prop.KETTLEBELL, sideLying = true, footAlongShin = true, floorY = 74f),
        )
        val circle = MotionSpec(
            id = "kb_halo", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38), elbowA = p(7, -4), elbowB = p(-3, -9), handA = p(1.5f, -6), handB = p(-18.5f, -6), handMid = p(-8.5f, -23),
            kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = null, limbMode = LimbMode.ALTERNATING, modeLimb = Limb.ARM,
        )
        add(circle)
        add(circle.copy(id = "kb_pirate", elbowA = p(9.5f, 1), elbowB = p(-9, 4), handA = p(13, -4), handB = p(-30, -4), handMid = p(-8.5f, 42)))
    }

    private fun arms(): List<MotionSpec> = buildList {
        // Curl in Rückenlage: die Arme hängen neben der Bank.
        run {
            val e = p(41, 57.3f)
            add(spec("curl_lying", p(60, 47), 180f, p(e.x - 3, e.y + 10.4f), p(e.x + 7, e.y - 8.4f), handMid = via(p(e.x - 3, e.y + 10.4f), p(e.x + 10.4f, e.y + 3.2f), p(e.x + 7, e.y - 8.4f)), footA = p(71, 67), bench = BenchType.FLAT, shapes = flat(22, 64)))
        }
        // Curl zwischen zwei hohen Rollen: Oberarme waagerecht zur Seite, die Hände kommen zu den Ohren.
        add(
            MotionSpec(
                id = "cable_curl_high", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38), elbowA = p(10.8f, -1), elbowB = p(10.8f, -1), handA = p(21.5f, -3.5f), handB = p(4.5f, -9.5f), handMid = p(18, -18),
                kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = null, cableAnchor = p(91, 9),
            ),
        )
        // Einen Holzstab mit Gewicht am Seil aufrollen, Arme gestreckt nach vorn.
        add(
            spec(
                "wrist_roller", STAND, -90f, p(67, 18.5f), p(67, 17), focus = Focus.ARM,
                shapes = listOf(MotionShape(ShapeKind.LINE, 67f, 18.5f, 67f, 40f, Follow.HAND, 0.8f), MotionShape(ShapeKind.DOT, 67f, 42f, follow = Follow.HAND, width = 4.6f)),
            ).copy(tempo = Tempo(900, 0f, 0.5f, 0.5f)),
        )
        // Scheibe mit gestrecktem Arm festhalten.
        add(spec("plate_hold", STAND, -90f, p(47.5f, 37.6f), p(47.5f, 36.9f), focus = Focus.ARM, shapes = listOf(carried(47.5f, 43.5f, 6f))))
        // Thruster: Frontkniebeuge, die in einem Zug in das Überkopfdrücken übergeht.
        run {
            val hip = p(38, 53 + LOW); val s = sh(hip, -72f); val top = p(STAND.x, STAND.y + LOW); val a = p(s.x + 5, s.y + 4); val b = p(48, -0.6f)
            add(spec("thruster", hip, -72f, a, b, handMid = via(a, p(52, 24), b), footA = p(48, 67 + LOW), hipB = top, torsoB = -90f, focus = Focus.LEG).copy(floorY = FLOOR + LOW))
        }
        // Bäuchlings auf der Schrägbank: gestreckte Arme nach vorn heben bzw. das Gewicht vor den Kopf drücken.
        run {
            val hip = p(34, 43); val s = sh(hip, -40f); val bench = inclineSupport(hip, -40f)
            val a = p(s.x + 1, s.y + 21.5f); val b = p(s.x + 21, s.y - 5)
            val raise = spec("prone_front_raise", hip, -40f, a, b, handMid = via(a, p(s.x + 17.5f, s.y + 12.3f), b), footA = p(24, 67), bench = BenchType.INCLINE, shapes = bench)
            add(raise)
            add(raise.copy(id = "prone_press", handA = p(s.x + 7, s.y + 1), handB = p(s.x + 21.3f, s.y - 2), handMid = null))
            add(raise.copy(id = "prone_shrug", handA = p(s.x + 1, s.y + 21.8f), handB = p(s.x - 1, s.y + 18.6f), handMid = null))
        }
    }

    private fun pulls(): List<MotionSpec> = buildList {
        // Muscle-up: aus dem Hang über die Stange in den Stütz.
        run {
            val a = p(47, 58); val b = p(45, 37)
            add(
                spec("muscle_up", a, -88f, p(50, 22), p(50, 22), footA = p(35, 69), footB = p(38, 63), hipB = b, torsoB = -82f, shapes = listOf(line(36, 22, 66, 22, 2.4), line(64, 22, 64, 74, 2.2)))
                    .copy(floorY = 74f, hipMid = via(a, p(41, 46), b)),
            )
        }
        // Schulterblatt-Klimmzug: die Arme bleiben gestreckt, nur die Schultern ziehen den Körper ein Stück hoch.
        add(
            spec("scapular_pullup", p(47, 51), -90f, p(48, 7.3f), p(48, 7.3f), footA = p(36, 62), footB = p(36, 59), hipB = p(47, 48.2f), shapes = listOf(line(34, 6, 64, 6, 2.4), line(62, 6, 62, FLOOR, 2.2))),
        )
        add(
            spec("rope_climb", p(47, 52), -88f, p(50, 9), p(50, 9), footA = p(50, 66), footB = p(51, 57), hipB = p(44, 42), shapes = listOf(line(50, 0, 50, FLOOR, 1.8))),
        )
        // High Pull: aus dem breiten Stand bis zur Brust, die Ellbogen führen.
        run {
            val a = p(53, 57); val b = p(50, 19)
            add(spec("high_pull", p(37, 49), -42f, a, b, handMid = via(a, p(51, 38), b), footA = p(50, 67), hipB = STAND, torsoB = -90f, focus = Focus.LEG))
        }
    }
}
