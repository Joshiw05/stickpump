package de.gymtracker.core.machines

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Gerätespezifische Bewegungsmuster aus dem Abgleich mit den Herstellerangaben (Hammer Strength, Hoist ROC-IT, Gym80),
 * siehe docs/DATA_SOURCES.md. Alle Zeichnungen sind selbst entworfen; übernommen werden nur Fakten
 * (Körperlage, Bewegungsrichtung, Lage der Drehpunkte, Schaukelrichtung).
 */
internal object MachineMotions {
    private fun p(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())
    private fun line(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 1.6f, f: Follow = Follow.NONE, mirror: Boolean = false) =
        MotionShape(ShapeKind.LINE, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), f, w.toFloat(), mirror)
    private fun pad(x1: Number, y1: Number, x2: Number, y2: Number, f: Follow = Follow.NONE, w: Number = 3.2f, mirror: Boolean = false) =
        MotionShape(ShapeKind.PAD, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), f, w.toFloat(), mirror)
    private fun dot(x: Number, y: Number, r: Number = 1.8f, f: Follow = Follow.NONE, mirror: Boolean = false) =
        MotionShape(ShapeKind.DOT, x.toFloat(), y.toFloat(), 0f, 0f, f, r.toFloat(), mirror)
    private fun link(x: Number, y: Number, f: Follow, w: Number = 1.4f, ox: Number = 0f, oy: Number = 0f, mirror: Boolean = false) =
        MotionShape(ShapeKind.LINK, x.toFloat(), y.toFloat(), ox.toFloat(), oy.toFloat(), f, w.toFloat(), mirror)

    private val FLOOR = MotionEngine.FLOOR_Y
    private fun rad(d: Float) = d * PI.toFloat() / 180f
    private fun shoulderOf(hip: Pt, torso: Float) =
        Pt(hip.x + MotionEngine.TORSO_LEN * cos(rad(torso)), hip.y + MotionEngine.TORSO_LEN * sin(rad(torso)))
    /** Punkt im Rumpf-Koordinatensystem: [along] entlang des Rumpfes nach oben, [fwd] senkrecht nach vorn. */
    private fun body(hip: Pt, torso: Float, along: Float, fwd: Float): Pt {
        val ux = cos(rad(torso)); val uy = sin(rad(torso))
        return Pt(hip.x + ux * along - uy * fwd, hip.y + uy * along + ux * fwd)
    }

    /** Sitz, Pfosten und Rückenpolster (wie in [MotionLibrary]). */
    private fun seat(hip: Pt, torso: Float, back: Boolean = true, backLen: Float = 21f): List<MotionShape> {
        val out = mutableListOf(
            pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f),
            line(hip.x, hip.y + 4.5f, hip.x, FLOOR, 2.2),
            line(hip.x - 6, FLOOR, hip.x + 6, FLOOR, 2.2),
        )
        if (back) {
            val a = body(hip, torso, 1f, -3.8f)
            val b = body(hip, torso, 1f + backLen, -3.8f)
            out += pad(a.x, a.y, b.x, b.y)
            out += line(body(hip, torso, 3f, -5.3f).x, body(hip, torso, 3f, -5.3f).y, hip.x - 2, FLOOR, 1.6)
        }
        return out
    }

    /** Drehpunkt auf der Mittelsenkrechten von [a] und [b] (gleiche Hebellänge am Start und am Ende), festgelegt über [x] oder [y]. */
    private fun onBisector(a: Pt, b: Pt, x: Float? = null, y: Float? = null): Pt {
        val mx = (a.x + b.x) / 2; val my = (a.y + b.y) / 2
        val dx = -(b.y - a.y); val dy = b.x - a.x
        val k = if (x != null) (x - mx) / dx else (y!! - my) / dy
        return Pt(mx + k * dx, my + k * dy)
    }

    /** Turm eines Scheibengeräts bei [x] bis zur Höhe [top], mit gelagerten Scheiben. */
    private fun plateTower(x: Float, top: Float): List<MotionShape> = listOf(
        line(x, FLOOR, x, top, 2.6), line(x - 6, FLOOR, x + 6, FLOOR, 2.2),
        dot(x, 59f, 6.2f), dot(x, 59f, 1.4f), dot(x, 46f, 6.2f), dot(x, 46f, 1.4f),
    )

    /** Belastete Scheibe an einem beweglichen Arm, der am Rahmen bei ([x], [y]) gelagert ist und beim Heben mit hochschwenkt. */
    private fun workPlate(x: Float, y: Float, side: Float = 1f): List<MotionShape> =
        listOf(line(x, y, x + side * 10, y - 7, 2.2), dot(x + side * 10, y - 7, 5.8f), dot(x + side * 10, y - 7, 1.4f), dot(x, y, 1.8f)).map { it.copy(rocks = true, rockPivot = p(x, y)) }

    /** Gegengewicht am hinteren Ende eines Griffhebels mit Drehpunkt [pv], schwenkt mit dem Hebel. */
    private fun counterweight(pv: Pt) = MotionShape(ShapeKind.DISC, pv.x, pv.y, 180f, 8f, Follow.HAND, 3.8f)

    private const val UPPER = 11f
    private const val FORE = 11f
    private val SEAT_HIP = p(46, 53)
    /** Drehpunkt des ROC-IT-Schlittens: unter dem Sitz. */
    private val SEAT_PIVOT = p(46, 61)

    /** Kopie eines Grundmusters mit Schaukelschlitten; Polster ohne Gelenkbindung schaukeln mit. */
    private fun rocked(
        base: MotionSpec, id: String, rock: Rock,
        carriage: (MotionShape) -> Boolean = { it.kind == ShapeKind.PAD && it.follow == Follow.NONE },
        tweak: (MotionSpec) -> MotionSpec = { it },
    ): MotionSpec = tweak(base.copy(id = id, rock = rock, shapes = base.shapes.map { if (carriage(it)) it.copy(rocks = true) else it }))

    /** Schulter am Ende der Schaukelbewegung (für erreichbare Griffpositionen). */
    private fun rockedShoulder(hip: Pt, torso: Float, rock: Rock, t: Float = 1f): Pt {
        val deg = -(rock.startDeg + (rock.endDeg - rock.startDeg) * t)
        return MotionEngine.rotate(shoulderOf(hip, torso), rock.pivot, deg)
    }

    fun build(base: Map<String, MotionSpec>): List<MotionSpec> {
        val l = mutableListOf<MotionSpec>()
        hammer(l)
        gym80(l, base)
        hoist(l, base)
        return l
    }

    private fun hammer(l: MutableList<MotionSpec>) {
        // MTS Iso-Lateral Biceps Curl (MTSBC): aufrecht sitzend, die Oberarme liegen auf schrägen Polstern vor der Brust,
        // die Griffe schwingen von gestreckten Armen (Hände vorn oben) zu den Schultern. Gewichtsblock seitlich vorn.
        run {
            val hip = SEAT_HIP; val sh = shoulderOf(hip, -90f)
            val dir = rad(-38f)
            val elbow = p(sh.x + UPPER * cos(dir), sh.y + UPPER * sin(dir))
            val handA = p(sh.x + (UPPER + FORE) * cos(dir), sh.y + (UPPER + FORE) * sin(dir))
            val handB = p(sh.x + 1.5f, sh.y - 12f)
            l += MotionSpec(
                id = "hammer_mts_biceps", focus = Focus.ARM, hip = hip, torso = -90f,
                handA = handA, handB = handB, footA = p(60, 67), footB = p(60, 67), stackX = 86f,
                shapes = seat(hip, -90f, back = false) + listOf(
                    // schräges Oberarmpolster auf einer Säule, Hebelarm vom Drehpunkt am Ellbogen zum Griff
                    pad(sh.x + 0.7f, sh.y + 3.3f, sh.x + 17.2f, sh.y - 9.6f), line(sh.x + 10, sh.y - 4f, sh.x + 10, FLOOR, 2.4),
                    line(sh.x + 4, FLOOR, sh.x + 18, FLOOR, 2.4),
                    link(elbow.x, elbow.y, Follow.HAND, 2.2), dot(elbow.x, elbow.y, 1.8), dot(handA.x, handA.y, 2.3, Follow.HAND),
                    // Gehäuse des Gewichtsblocks
                    pad(86, 10, 86, 33, w = 13f),
                ),
            )
        }
        // MTS Abdominal Crunch: Oberkörper rollt ein, gleichzeitig heben sich die Oberschenkel (Doppelbewegung).
        run {
            val hip = SEAT_HIP
            val sA = shoulderOf(hip, -95f); val sB = shoulderOf(hip, -60f)
            l += MotionSpec(
                id = "crunch_dual", focus = Focus.TORSO, hip = hip, torso = -95f, torsoB = -60f,
                handA = p(sA.x + 3, sA.y - 3), handB = p(sB.x + 3, sB.y - 3), footA = p(60, 67), footB = p(63, 60.5f),
                shapes = seat(hip, -95f, back = false) + listOf(
                    link(sA.x - 8, sA.y - 8, Follow.HAND, 1.6), dot(sA.x - 8, sA.y - 8, 1.6),
                    pad(58, 64, 63, 64, Follow.FOOT), link(52, 60, Follow.FOOT, 1.4, 4, -2),
                ),
            )
        }
        // Kneeling Leg Curl (MTSKC/IL-KLC): aufrecht kniend, Knie auf dem Polster in Höhe der Hebelachse,
        // Unterarme vorn aufgestützt; der Unterschenkel beugt von fast gestreckt bis zur Ferse Richtung Gesäß.
        run {
            val knee = p(50.3f, 50)
            val hip = p(44, 36.4f)
            fun foot(deg: Float) = p(knee.x + 15 * cos(rad(deg)), knee.y + 15 * sin(rad(deg)))
            val a = foot(100f); val b = foot(190f); val m = foot(145f)
            l += MotionSpec(
                id = "leg_curl_kneeling", focus = Focus.LEG, hip = hip, torso = -50f,
                handA = p(71, 28), handB = p(71, 28), elbowDir = -1,
                footA = a, footB = b, footMid = p(2 * m.x - (a.x + b.x) / 2, 2 * m.y - (a.y + b.y) / 2), farFoot = p(36, 58),
                stackX = 90f,
                shapes = listOf(
                    pad(42, 53.2f, 56, 53.2f), line(49, 54.5f, 49, FLOOR, 2.0), line(42, FLOOR, 56, FLOOR, 2.0),
                    pad(58, 31.5f, 72, 29.5f), line(70, 30, 74, FLOOR, 2.0), dot(71, 28, 1.6),
                    pad(a.x - 2.4f, a.y - 1, a.x - 2.4f, a.y + 3, Follow.FOOT), link(knee.x, knee.y, Follow.FOOT, 1.6), dot(knee.x, knee.y, 1.4),
                ),
            )
        }
        // T-Bar Row ohne Brustpolster (PL-TBR-01) bzw. Gym80 4318: vorgebeugt auf Fußplattformen,
        // Hebel mit Bodendrehpunkt hinter den Füßen, Scheiben vorn.
        run {
            val hip = p(38, 37); val t = -42f
            val s = shoulderOf(hip, t)
            l += MotionSpec(
                id = "tbar_unsupported", hip = hip, torso = t,
                handA = p(s.x + 1, s.y + 21.3f), handB = p(s.x - 5, s.y + 11.5f), footA = p(45, 62.5f), footB = p(45, 62.5f),
                elbowDir = 1, stackX = null,
                shapes = listOf(
                    pad(36, 64.5f, 54, 64.5f, w = 2.6), line(38, 65.5f, 38, FLOOR, 1.6), line(52, 65.5f, 52, FLOOR, 1.6),
                    link(14, 67, Follow.HAND, 1.8), dot(14, 67, 1.6), line(s.x - 1, s.y + 21.3f, s.x + 10, s.y + 23.8f, 1.8, Follow.HAND),
                    dot(s.x + 1 + 10, s.y + 21.3f + 3, 5.0, Follow.HAND),
                ),
            )
        }
        // Iso-Lateral Horizontal Bench Press (IL-HBP): Rückenlage wie beim Bankdrücken. Der Hebel beginnt erst über dem Kopf, die Scheiben sitzen längs auf dem Hebel nahe am Gelenk.
        l += MotionSpec(
            id = "machine_bench_lying", hip = p(60, 46.5f), torso = 178f,
            handA = p(45, 37.5f), handB = p(41.6f, 26.6f), handMid = p(44.9f, 31.7f), footA = p(71, 67), footB = p(71, 67), elbowDir = 1, stackX = null,
            shapes = listOf(
                pad(22, 50.5f, 66, 49.8f), line(26, 52, 26, FLOOR, 2.0), line(62, 51, 62, FLOOR, 2.0),
                line(12, FLOOR, 12, 38, 2.6), line(12, 38, 24, 38, 2.6), line(6, FLOOR, 26, FLOOR, 2.2),
                link(24, 38, Follow.HAND, 2.0), dot(45, 37.5f, 2.0, Follow.HAND), dot(24, 38, 2.0),
                MotionShape(ShapeKind.DISC, 24f, 38f, 0f, 8.5f, Follow.HAND, 4.6f),
            ),
        )
        // Super Fly (PL-FLY): in Rückenlage auf der Bank, lange Hebel mit Drehpunkt seitlich unter der Schulter
        // (Vorderansicht vom Fußende), Füße auf der erhöhten Ablage.
        run {
            val sx = 50f + 8.5f
            l += MotionSpec(
                id = "fly_lying", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 46), lying = true,
                elbowA = p(10.5f, 3), elbowB = p(-1, -10.5f), handA = p(20.5f, 6), handB = p(-5.5f, -20), handMid = p(22, -23),
                kneeA = p(9, -6), footA = p(12, 10), footB = p(12, 10), stackX = null,
                shapes = listOf(
                    pad(41, 50.5f, 59, 50.5f), line(43, 52, 43, FLOOR, 1.8), line(57, 52, 57, FLOOR, 1.8),
                    pad(60, 60.2f, 72, 60.2f, w = 2.2, mirror = true), line(68, 61, 68, FLOOR, 1.6, mirror = true),
                    link(sx + 2, 53, Follow.HAND, 1.8, mirror = true), dot(sx + 2, 53, 1.6, mirror = true),
                    dot(sx + 20.5f, 52, 1.8, Follow.HAND, mirror = true),
                ),
            )
        }
        // Super Fly (PL-FLY) am Gerät: weit zurückgelehnt, Blick vom Fußende. So ist der Bogen der Arme zu sehen: von weit außen nach oben
        // über die Brust. Die Hebel sind hinter der Lehne gelagert und führen die Griffe von hinten, die Scheiben sitzen am Hebel.
        run {
            val pivot = p(62, 46)
            l += MotionSpec(
                id = "hammer_super_fly", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 53), lean = 60f,
                elbowA = p(10.5f, 3), elbowB = p(-1, -10.5f), handA = p(20.5f, 5), handB = p(-5.5f, -20), handMid = p(22, -23),
                kneeA = p(4, 4), footA = p(5, 14), footB = p(5, 14), stackX = null,
                shapes = listOf(
                    pad(50, 40, 50, 52, w = 14), pad(40, 56.5f, 60, 56.5f), line(50, 58, 50, FLOOR, 2.2),
                    line(36, FLOOR, 64, FLOOR, 2.2), line(pivot.x, pivot.y, pivot.x, FLOOR, 2.0, mirror = true),
                    link(pivot.x, pivot.y, Follow.HAND, 2.0, mirror = true), dot(pivot.x, pivot.y, 2.0, mirror = true),
                    MotionShape(ShapeKind.DISC, pivot.x, pivot.y, 30f, 13f, Follow.HAND, 5f, mirror = true),
                    dot(79, 48, 2.0, Follow.HAND, mirror = true),
                ),
            )
        }
        // Glute-Ham-Raise (zweite Übung am PL-GHRH): Oberschenkel am Polster, Füße hinten fixiert;
        // Rumpf und Oberschenkel richten sich als Linie um das Knie auf.
        run {
            val knee = p(40, 45)
            fun hipAt(deg: Float) = p(knee.x + 15 * cos(rad(deg)), knee.y + 15 * sin(rad(deg)))
            val hA = hipAt(0f); val hB = hipAt(-90f); val hM = hipAt(-45f)
            val sA = shoulderOf(hA, 0f); val sB = shoulderOf(hB, -90f); val sM = shoulderOf(hM, -45f)
            val handA = p(sA.x - 4, sA.y + 2.5f); val handB = p(sB.x + 2.5f, sB.y + 4); val handM = p(sM.x - 1, sM.y + 4)
            l += MotionSpec(
                id = "ghr", focus = Focus.LEG, hip = hA, hipB = hB, hipMid = p(2 * hM.x - (hA.x + hB.x) / 2, 2 * hM.y - (hA.y + hB.y) / 2),
                torso = 0f, torsoB = -90f,
                handA = handA, handB = handB, handMid = p(2 * handM.x - (handA.x + handB.x) / 2, 2 * handM.y - (handA.y + handB.y) / 2),
                elbowDir = 1, footA = p(25.5f, 45.5f), footB = p(25.5f, 45.5f), kneeDir = -1, stackX = null,
                shapes = listOf(
                    pad(39, 48.2f, 50, 48.2f, w = 3.6), line(44, 50, 44, FLOOR, 2.2), line(22, 49, 22, FLOOR, 2.0),
                    pad(21.5f, 42, 21.5f, 49), dot(26, 42.2f, 1.8), line(16, FLOOR, 52, FLOOR, 2.2),
                ),
            )
        }
        // Glute Drive (PL-GLD): Hip-Thrust-Maschine. Schulterblätter am Rückenpolster, Hüftpolster am Hebel
        // (Drehpunkt vor den Füßen), Fußplattform 15° geneigt.
        l += MotionSpec(
            id = "hip_thrust_machine", focus = Focus.LEG, hip = p(54, 62), hipB = p(55, 53), torso = -158f, torsoB = -185f,
            handA = p(50, 57), handB = p(50, 48), footA = p(70, 64.5f), footB = p(70, 64.5f), stackX = null,
            shapes = listOf(
                pad(27, 56.5f, 36, 58.5f, w = 3.6), line(31, 59, 31, FLOOR, 2.0),
                pad(66, 67, 80, 63.5f, w = 2.4), line(78, 64, 80, FLOOR, 1.8),
                pad(50, 58.5f, 58, 58.5f, Follow.HIP, w = 3.4), link(86, 60, Follow.HIP, 2.0, 2, -3.5), dot(86, 60, 1.8),
                dot(74, 59, 4.0, Follow.HIP),
            ),
        )
        // Pendulum-X Squat (PL-XSQ): Pendelhebel mit Drehpunkt hinter/über dem Kopf; Schulter- und Rückenpolster
        // laufen auf einem Bogen, die Hüfte geht tief und etwas zurück, die Knie weit nach vorn.
        run {
            val t = -100f; val tB = -96f
            val hA = p(45, 38); val hB = p(41, 54)
            val sA = shoulderOf(hA, t); val sB = shoulderOf(hB, tB)
            l += MotionSpec(
                id = "pendulum_squat", focus = Focus.LEG, hip = hA, hipB = hB, torso = t, torsoB = tB,
                handA = p(sA.x + 3, sA.y - 1), handB = p(sB.x + 3, sB.y - 1), footA = p(53, 64.8f), footB = p(53, 64.8f),
                stackX = null,
                shapes = listOf(
                    pad(sA.x - 4, sA.y + 2, hA.x - 4, hA.y - 4, Follow.HIP), pad(sA.x - 1, sA.y - 1.2f, sA.x + 4, sA.y + 0.6f, Follow.SHOULDER, 2.6),
                    link(12, 6, Follow.SHOULDER, 2.2, -4, 1), dot(12, 6, 1.8), line(6, FLOOR, 12, 6, 2.2), line(12, 6, 30, 3, 2.2),
                    pad(46, 67.5f, 62, 63.5f, w = 2.4),
                ),
            )
        }
        // Super Squat Press (PL-SSP): zurückgelehnt am festen Rückenpolster, Fußplatten an Hebeln
        // bewegen sich auf einem flachen Bogen nach vorn oben, ihr Winkel bleibt (Viergelenk).
        run {
            val hip = p(40, 55); val t = -135f
            l += MotionSpec(
                id = "squat_press_lever", focus = Focus.LEG, hip = hip, torso = t,
                handA = p(43, 58), handB = p(43, 58), footA = p(51, 47), footB = p(65.5f, 40), footMid = p(59, 41),
                stackX = null,
                shapes = seat(hip, t, backLen = 24f) + listOf(
                    line(55, 43, 57, 52, 2.6, Follow.FOOT), link(62, 64, Follow.FOOT, 1.8, 3, 3), dot(62, 64, 1.8), line(58, FLOOR, 62, 64, 2.0),
                ),
            )
        }
        // Reverse V-Squat (PL-RVSQ, Reverse-Modus): Gesicht zur Maschine, Brust am Polster, Schulterpolster oben,
        // Hebeldrehpunkt tief vorn; die Hüfte geht nach hinten unten.
        run {
            val hA = p(45, 38); val hB = p(37, 52); val tA = -78f; val tB = -66f
            val sA = shoulderOf(hA, tA); val sB = shoulderOf(hB, tB)
            val c1 = body(hA, tA, 8f, 4.6f); val c2 = body(hA, tA, 21f, 4.6f)
            l += MotionSpec(
                id = "reverse_v_squat", focus = Focus.LEG, hip = hA, hipB = hB, torso = tA, torsoB = tB,
                handA = p(sA.x + 5, sA.y + 4), handB = p(sB.x + 5, sB.y + 4), footA = p(51, 66), footB = p(51, 66), stackX = null,
                shapes = listOf(
                    pad(c1.x, c1.y, c2.x, c2.y, Follow.SHOULDER), pad(sA.x - 2, sA.y - 2.2f, sA.x + 4, sA.y - 2.2f, Follow.SHOULDER, 2.6),
                    link(84, 60, Follow.SHOULDER, 2.2, 5, 2), dot(84, 60, 1.8), line(80, FLOOR, 84, 60, 2.0),
                    pad(40, 67.6f, 62, 67.6f, w = 2.0),
                ),
            )
        }
        // Belt Squat (PL-BSQ): stehend auf der Plattform, Hüftgurt an Kette und Hebel unter der Plattform,
        // Hände am Haltebügel; keine Schulter- oder Rückenpolster.
        l += MotionSpec(
            id = "belt_squat", focus = Focus.LEG, hip = p(46, 35.5f), hipB = p(43, 50), torso = -90f, torsoB = -78f,
            handA = p(60, 32), handB = p(60, 32), footA = p(47, 64.5f), footB = p(47, 64.5f), elbowDir = 1, stackX = null,
            // Einbeinig: das freie Bein steht auf der hinteren Stufe der Plattform statt in der Luft.
            restFoot = p(39, 64.5f),
            shapes = listOf(
                // flache Doppelstufe (vorn tiefer, hinten höher) auf Füßen
                pad(28, 65.8f, 52, 65.8f, w = 2.6), pad(34, 63.3f, 44, 63.3f, w = 2.2), line(30, 66.5f, 30, FLOOR, 1.8), line(50, 66.5f, 50, FLOOR, 1.8),
                // Säule mit senkrechtem Haltegriff auf Brusthöhe
                line(68, 12, 68, FLOOR, 3.0), line(62, 12, 68, 12, 2.4), line(60, 26, 60, 38, 2.0), line(60, 32, 68, 32, 1.8),
                // Hebel unter der Plattform, Gurtkette zum Becken, Scheiben auf den Dornen rechts
                line(46, 67, 80, 66, 2.4), link(56, 66.5f, Follow.HIP, 2.0, 4.6f, -3.9f).copy(chain = true), dot(56, 66.5f, 1.5f),
                dot(80, 66, 2.0), dot(86, 54, 7.2f), dot(86, 54, 1.2f), dot(88, 64, 6.4f), dot(88, 64, 1.2f), line(80, 66, 86, 54, 2.2),
                pad(43.2f, 31.6f, 49f, 31.6f, Follow.HIP, w = 3.6f).copy(front = true), dot(50.6f, 31.6f, 1.2f, Follow.HIP).copy(front = true),
            ),
        )
    }

    private fun gym80(l: MutableList<MotionSpec>, base: Map<String, MotionSpec>) {
        // 3041 Chest Press Dual: zwei lange Hebelarme, unten in Bodennähe neben dem Sitz gelagert und fast senkrecht, die Griffe sitzen oben
        // auf Brusthöhe. Beim Drücken schwenkt das obere Ende nach vorn; die Hand läuft auf einem Kreisbogen, die Länge des Hebels bleibt gleich.
        run {
            val cp = base.getValue("chest_press")
            val pivot = p(47, 64)
            val r = 28.1f
            fun grip(deg: Float) = p(pivot.x + r * sin(rad(deg)), pivot.y - r * cos(rad(deg)))
            val a = grip(5.1f); val b = grip(32f); val m = grip(18.55f)
            val seatOnly = cp.shapes.filter { minOf(it.y1, it.y2) > 12f && it.follow == Follow.NONE }
            l += cp.copy(
                id = "chest_press_dual", handA = a, handB = b, handMid = p(2 * m.x - (a.x + b.x) / 2f, 2 * m.y - (a.y + b.y) / 2f),
                shapes = seatOnly + listOf(
                    dot(pivot.x, pivot.y, 2.2f), link(pivot.x, pivot.y, Follow.HAND, 2.0), dot(a.x, a.y, 2.0f, Follow.HAND),
                    line(pivot.x, pivot.y, 38f, pivot.y, 2.0),
                ),
                stackX = 38f,
            )
        }
        // 3036 Dip Machine: der Hebel ist hinter der Lehne gelagert und führt seitlich nach vorn zu den Griffen neben der Hüfte;
        // die Griffe laufen beim Drücken auf einem Kreisbogen nach unten, die Hebellänge bleibt gleich.
        run {
            val dp = base.getValue("dip")
            val pivot = p(36, 46)
            val a = dp.handA; val b = dp.handB
            val r = hypot(a.x - pivot.x, a.y - pivot.y)
            val m = p(pivot.x + r, (a.y + b.y) / 2f)
            val seatOnly = dp.shapes.filter { it.follow == Follow.NONE }
            l += dp.copy(
                id = "dip_rear", handMid = p(2 * m.x - (a.x + b.x) / 2f, 2 * m.y - (a.y + b.y) / 2f),
                shapes = seatOnly + listOf(
                    dot(pivot.x, pivot.y, 2.2f), link(pivot.x, pivot.y, Follow.HAND, 2.0), dot(a.x, a.y, 2.0f, Follow.HAND),
                    line(pivot.x, pivot.y, 27f, pivot.y, 2.0),
                ),
                stackX = 20f, stackRope = p(27, pivot.y),
            )
        }
        // 3005 Gluteus Kick Radial: stehend, Brust am Polster, Hebelpolster hinter dem Oberschenkel, Drehpunkt auf Hüfthöhe.
        run {
            val hip = p(46, 38)
            fun leg(thighDeg: Float): Pt {
                val k = p(hip.x + 15 * sin(rad(thighDeg)), hip.y + 15 * cos(rad(thighDeg)))
                val sd = thighDeg - 90f
                return p(k.x + 15 * sin(rad(sd)), k.y + 15 * cos(rad(sd)))
            }
            val a = leg(30f); val b = leg(-20f); val m = leg(5f)
            val s = shoulderOf(hip, -70f)
            l += MotionSpec(
                id = "glute_standing_radial", focus = Focus.LEG, hip = hip, torso = -70f,
                handA = p(63, 25), handB = p(63, 25), elbowDir = -1,
                footA = a, footB = b, footMid = p(2 * m.x - (a.x + b.x) / 2, 2 * m.y - (a.y + b.y) / 2), farFoot = p(47, 67),
                stackX = 88f,
                shapes = listOf(
                    pad(s.x + 1.5f, s.y + 5, s.x + 5.5f, s.y + 14), line(s.x + 5, s.y + 12, 66, 30, 1.8), line(66, 20, 66, FLOOR, 2.2), dot(63, 25, 1.6),
                    pad(hip.x + 15 * sin(rad(30f)) - 3.2f, hip.y + 15 * cos(rad(30f)) - 3, hip.x + 15 * sin(rad(30f)) - 3.2f, hip.y + 15 * cos(rad(30f)) + 1, Follow.KNEE),
                    link(43, 37, Follow.KNEE, 1.6, -3, -1), dot(43, 37, 1.4),
                    pad(40, 67.6f, 56, 67.6f, w = 2.0),
                ),
            )
        }
        // 3006 Total Hip Machine (Vorderansicht): stehend, Polster außen über dem Knie, das Arbeitsbein spreizt bis ~40° ab.
        l += MotionSpec(
            id = "multi_hip_standing", view = MotionView.FRONT, focus = Focus.LEG, hip = p(50, 38),
            elbowA = p(4, 9), handA = p(9, 15), handB = p(9, 15),
            kneeA = p(1.5f, 15), kneeB = p(9.6f, 11.5f), footA = p(2.5f, 29.5f), footB = p(19, 22.6f), stackX = 88f,
            limbMode = LimbMode.SINGLE, modeLimb = Limb.LEG,
            shapes = listOf(
                pad(57.5f, 48, 57.5f, 53, Follow.KNEE), link(54.5f, 38, Follow.KNEE, 1.6, 3, -1), dot(54.5f, 38, 1.4),
                line(67.5f, 53, 80, 53, 1.8), line(80, 20, 80, FLOOR, 2.2),
                pad(38, 67.6f, 62, 67.6f, w = 2.0),
            ),
        )
        // 4307 Lying Abdominal: Rückenlage, Hebelpolster auf der oberen Brust, Drehpunkt seitlich auf Rippenhöhe.
        run {
            val hip = p(40, 50); val sA = shoulderOf(hip, 0f); val sB = shoulderOf(hip, -32f)
            l += MotionSpec(
                id = "crunch_lying", focus = Focus.TORSO, hip = hip, torso = 0f, torsoB = -32f,
                handA = p(sA.x - 4, sA.y - 3), handB = p(sB.x - 3, sB.y - 4), elbowDir = 1,
                footA = p(12, 50.5f), footB = p(12, 50.5f), kneeDir = 1, stackX = null,
                shapes = listOf(
                    pad(10, 53.6f, 72, 53.6f), line(14, 55, 14, FLOOR, 2.0), line(68, 55, 68, FLOOR, 2.0),
                    pad(sA.x - 6, sA.y - 3.4f, sA.x - 1, sA.y - 3.4f, Follow.SHOULDER), link(50, 51, Follow.SHOULDER, 1.6, -3, -3.5), dot(50, 51, 1.6),
                ),
            )
        }
        // 4317 Ab Swing (Gym80 Pure Kraft): kniend mit den Knien auf dem Polster der Pendelplattform, Rumpf bleibt aufrecht,
        // Griffe vor der Brust, die Unterschenkel hängen frei. Beim Crunch schwingen Oberschenkel und Plattform von
        // senkrecht auf waagrecht nach vorn, der Oberkörper bleibt stabil.
        run {
            val hip = p(40, 36)
            val pivot = p(37, 36)
            fun kneeOf(deg: Float) = p(hip.x + 15 * cos(rad(deg)), hip.y + 15 * sin(rad(deg)))
            fun ankleOf(deg: Float) = kneeOf(deg).let { p(it.x - 9, it.y + 12f) }
            val kA = kneeOf(80f)
            val grip = p(54, 22)
            l += MotionSpec(
                id = "ab_swing", focus = Focus.TORSO, hip = hip, torso = -88f,
                handA = grip, handB = grip, elbowDir = 1,
                footA = ankleOf(80f), footB = ankleOf(8f), footMid = ankleOf(44f), kneeDir = -1, stackX = null,
                shapes = listOf(
                    // Rahmen: Standfuß, Pendelachse, Kopfbalken, Vorderstrebe, Griffbügel vor der Brust
                    line(18, FLOOR, 84, FLOOR, 2.4), line(20, FLOOR, 28, 40, 2.4), line(38, FLOOR, 28, 40, 2.4),
                    line(28, 40, 28, 28, 2.4), line(28, 28, 72, 28, 2.6), line(72, 28, 79, FLOOR, 2.4),
                    line(54, 18, 54, 28, 2.0), pad(51, 18, 57, 18, w = 2.6f),
                    // Pendelplattform: Arm vom Drehpunkt, Polster unter den Knien, Scheibe am freien Ende
                    link(37, 36, Follow.KNEE, 2.8, 4, 6), pad(kA.x - 4, kA.y + 2.8f, kA.x + 4, kA.y + 2.8f, Follow.KNEE),
                    dot(kA.x + 4, kA.y + 6, 4.8f, Follow.KNEE), dot(37, 36, 1.8),
                ),
            )
        }
        // 4324 45° Pivot Leg Press: Fußplatte an einem Hebel (Drehpunkt tief vorn), Bahn erst steil, dann flacher.
        run {
            val hip = p(40, 52); val t = -125f
            l += MotionSpec(
                id = "leg_press_lever", focus = Focus.LEG, hip = hip, torso = t,
                handA = p(42, 55), handB = p(42, 55), footA = p(53, 42), footB = p(66, 33), footMid = p(58.5f, 35.9f),
                stackX = null,
                shapes = seat(hip, t, backLen = 22f) + listOf(
                    line(53, 35, 59, 49, 2.6, Follow.FOOT), link(77.8f, 64, Follow.FOOT, 1.8, 3, 1), dot(77.8f, 64, 1.8), line(74, FLOOR, 77.8f, 64, 2.0),
                ),
            )
        }
        // 4314 Seated Leg Press Dual: aufrechter Sitz (~25° zurück), fast waagrechter Druck, Fußplatten an Hebeln von unten vorn.
        run {
            val hip = p(36, 54); val t = -115f
            l += MotionSpec(
                id = "leg_press_seated_lever", focus = Focus.LEG, hip = hip, torso = t,
                handA = p(39, 57), handB = p(39, 57), footA = p(50, 51), footB = p(64.5f, 50), footMid = p(57, 49),
                stackX = null,
                shapes = seat(hip, t) + listOf(
                    line(54, 45, 55, 56, 2.6, Follow.FOOT), link(60, 70, Follow.FOOT, 1.8, 4, 4), dot(60, 70, 1.8),
                ),
            )
        }
    }

    private fun hoist(l: MutableList<MotionSpec>, base: Map<String, MotionSpec>) {
        fun b(id: String) = base.getValue(id)
        val sh = shoulderOf(SEAT_HIP, -95f)

        // Brustpresse RS-2301: Griffe vor der Brust, der Schlitten schaukelt nach hinten, am Ende Griffe auf Kinnhöhe.
        run {
            val r = Rock(SEAT_PIVOT, 0f, 15f)
            val sB = rockedShoulder(SEAT_HIP, -95f, r)
            l += rocked(b("chest_press"), "hoist_chest_press", r) { it.copy(handB = p(sB.x + 20.5f, sB.y - 2)) }
            val rc = l.last()
            val foot = rc.footA
            val grip = dot(rc.handA.x, rc.handA.y, 2.0f, Follow.HAND)
            val carriage = rc.shapes.filter { it.follow != Follow.HAND && maxOf(it.y1, it.y2) > 12f } + listOf(
                // Fußstützen vorn am Schlitten, schaukeln mit
                line(44f, 62f, foot.x - 3f, foot.y + 2.5f, 2.0).copy(rocks = true),
                pad(foot.x - 4f, foot.y + 2.5f, foot.x + 5f, foot.y + 2.5f, w = 2.4f).copy(rocks = true),
            )
            // Die Pressarme sind unten vor dem Sitz gelagert, der Gewichtsturm steht seitlich neben dem Sitz, im Bild also hinter den Beinen.
            val low = onBisector(rc.handA, rc.handB, y = 64f)
            l[l.lastIndex] = rc.copy(
                stackX = 57f,
                shapes = carriage + listOf(line(40f, FLOOR, 72f, FLOOR, 2.2), link(low.x, low.y, Follow.HAND, 2.2f), dot(low.x, low.y, 2.2f), grip),
            )
            // Plate-Loaded RPL-5301A: Pressarm oben hinten am Turm gelagert mit Gegengewicht, zwei gelagerte Scheiben am Turm,
            // die Arbeitsscheibe steckt am beweglichen Arm unter dem Sitz.
            val pv = onBisector(rc.handA, rc.handB, y = 9f)
            l += rc.copy(
                id = "hoist_chest_press_plate", stackX = null,
                shapes = carriage + plateTower(16f, 36f) + workPlate(27f, 64f) + listOf(
                    line(16f, 36f, pv.x, pv.y + 1f, 2.6), line(12f, FLOOR, 46f, FLOOR, 2.2), link(pv.x, pv.y, Follow.HAND, 2.2f), counterweight(pv), dot(pv.x, pv.y, 2.2f), grip,
                ),
            )
        }
        // Schulterpresse RS-2501: rückwärts schaukelnd, Griffe enden über der Rumpfmitte.
        run {
            val r = Rock(SEAT_PIVOT, 0f, 15f)
            val sB = rockedShoulder(SEAT_HIP, -92f, r)
            l += rocked(b("shoulder_press"), "hoist_shoulder_press", r) { it.copy(handB = p(sB.x + 3, sB.y - 21)) }
        }
        // Plate-Loaded RPL-5501A: wie RS-2501, die Pressarme sind hinten am Turm gelagert, die Scheiben stecken unten hinten.
        run {
            val sp = l.last()
            val pv = onBisector(sp.handA, sp.handB, x = 20f)
            val foot = sp.footA
            l += sp.copy(
                id = "hoist_shoulder_press_plate", stackX = null,
                shapes = sp.shapes.filter { it.follow != Follow.HAND && maxOf(it.y1, it.y2) > 12f } + plateTower(20f, pv.y) + workPlate(29f, 64f) + listOf(
                    line(20f, FLOOR, 46f, FLOOR, 2.2),
                    link(pv.x, pv.y, Follow.HAND, 2.2f), dot(pv.x, pv.y, 2.2f), dot(sp.handA.x, sp.handA.y, 2.0f, Follow.HAND),
                    counterweight(pv),
                    line(44f, 62f, foot.x - 3f, foot.y + 2.5f, 2.0).copy(rocks = true),
                    pad(foot.x - 4f, foot.y + 2.5f, foot.x + 5f, foot.y + 2.5f, w = 2.4f).copy(rocks = true),
                ),
            )
        }
        // Dip RS-2101: leicht vorgeneigt starten, Schlitten schaukelt nach hinten in eine aufrechte Lage.
        l += rocked(b("dip"), "hoist_dip", Rock(SEAT_PIVOT, -10f, 5f))
        // Latzug RS-2201: Start leicht vorgeneigt (Dehnung), dann aufrecht.
        l += rocked(b("pulldown"), "hoist_pulldown", Rock(SEAT_PIVOT, -12f, 0f, feet = false))
        // Low Back RS-2204: Sitz kippt mit nach hinten.
        l += rocked(b("low_back"), "hoist_low_back", Rock(SEAT_PIVOT, 0f, 15f), carriage = { it.kind == ShapeKind.PAD })
        // Beinstrecker RS-2401 und Beinbeuger RS-2402: aufrecht starten, nach hinten schaukeln (Hände an den Sitzgriffen).
        l += rocked(b("leg_ext"), "hoist_leg_ext", Rock(SEAT_PIVOT, 0f, 15f, feet = false, hands = true))
        l += rocked(b("leg_curl_seated"), "hoist_leg_curl", Rock(SEAT_PIVOT, 0f, 12f, feet = false, hands = true), carriage = {
            it.kind == ShapeKind.PAD && it.follow == Follow.NONE
        })
        // Beinpresse RS-2403: Fußplatte bewegt sich, die Rückenlehne kippt nach hinten (Drehpunkt an der Hüfte).
        run {
            val lp = b("leg_press")
            l += rocked(lp, "hoist_leg_press", Rock(lp.hip, 0f, 12f, feet = false, hands = true))
        }
        // Plate-Loaded Hack Squat RPL-5356: kein Schlitten auf Schiene. Die Person startet sitzend, der Rücken liegt an einem steilen Polster
        // an Hebelarmen, gehoben wird an Griffen neben der Hüfte. Der Sitz bleibt unten, das Fußbrett steigt nach vorn an.
        run {
            val t = -97f
            val hip = p(39, 53.5f); val hipB = p(46.2f, 36.6f)
            val pv = onBisector(hip, hipB, x = 18f)
            val rad = hypot(hip.x - pv.x, hip.y - pv.y)
            val mx = (hip.x + hipB.x) / 2; val my = (hip.y + hipB.y) / 2
            val d = hypot(mx - pv.x, my - pv.y)
            val arc = p(pv.x + (mx - pv.x) / d * rad, pv.y + (my - pv.y) / d * rad)
            fun hand(h: Pt) = shoulderOf(h, t).let { p(it.x + 5, it.y + 21) }
            val a = body(hip, t, 0f, -4f); val b = body(hip, t, 24f, -4f); val grip = hand(hip)
            l += MotionSpec(
                id = "hoist_hack_squat_plate", focus = Focus.LEG, hip = hip, hipB = hipB, hipMid = p(2 * arc.x - mx, 2 * arc.y - my), torso = t,
                handA = grip, handB = hand(hipB), handMid = hand(p(2 * arc.x - mx, 2 * arc.y - my)),
                footA = p(57, 64.5f), footB = p(57, 64.5f), stackX = null,
                shapes = plateTower(18f, pv.y) + listOf(
                    pad(a.x, a.y, b.x, b.y, Follow.HIP), link(pv.x, pv.y, Follow.HIP, 2.2, -4, -4), dot(pv.x, pv.y, 2.2),
                    // Die Arbeitsscheibe steckt am Hebel neben dem Sitz, das Gegengewicht dahinter.
                    MotionShape(ShapeKind.DISC, pv.x, pv.y, 180f, 8f, Follow.HIP, 3.8f), dot(hip.x - 8, hip.y - 2, 5.8f, Follow.HIP), dot(hip.x - 8, hip.y - 2, 1.4f, Follow.HIP),
                    pad(33, 57.5f, 44, 57.5f), line(38, 58.5f, 38, FLOOR, 2.0),
                    line(grip.x - 3, grip.y, grip.x + 3, grip.y, 2.0, Follow.HAND), dot(grip.x, grip.y, 1.9, Follow.HAND),
                    pad(50, 67.4f, 74, 61.5f, w = 2.4), line(73, 62, 74, FLOOR, 2.0), line(12, FLOOR, 78, FLOOR, 2.2),
                ),
            )
        }
        // Plate-Loaded RPL-5201 (Latzug mit Griffauswahl): Griffe an einem Bogen über dem Kopf, Gewichtsscheiben hinten.
        run {
            val pd = b("pulldown_front")
            val pivot = p(30, 8)
            l += pd.copy(
                id = "hoist_plate_pulldown", stackX = null,
                shapes = pd.shapes.filterNot { it.kind == ShapeKind.LINK } + listOf(
                    link(pivot.x, pivot.y, Follow.HAND, 2.0), dot(pivot.x, pivot.y, 1.8), line(pivot.x, pivot.y, 20, FLOOR, 2.2),
                    dot(15, 56, 6.5), dot(15, 44, 6.5),
                ),
            )
        }
        // Plate-Loaded RPL-5601 (Bauchcrunch sitzend): wie die Bauchmaschine, Gewichtsscheiben seitlich hinter dem Sitz.
        l += b("crunch").let { c -> c.copy(id = "hoist_plate_crunch", stackX = null, shapes = c.shapes + listOf(line(16, 52, 40, 58, 2.0), line(22, 62, 40, 60, 2.0), dot(16, 52, 6.5), dot(22, 62, 5.5))) }
        // Vorderansicht: Schaukeln wirkt als leichte Verkürzung des Rumpfes.
        // Pec Fly RS-2302: Beim Zudrücken lehnt sich die Person leicht zurück; Sitz, Fußablage und Griffarme heben sich mit, nur der Turm steht.
        l += rocked(b("fly_straight"), "hoist_pec_fly", Rock(SEAT_PIVOT, 8f, 28f)) {
            val lift = 8f
            it.copy(
                overheadArms = true, stackX = 50f, bigRack = true,
                hipB = p(it.hip.x, it.hip.y - lift), kneeB = p(3, 4), footA = p(2, 12), footB = p(2, 12),
                shapes = listOf(
                    pad(50, 34, 50, 50, Follow.HIP, 12), line(50, 62, 50, FLOOR, 2.6), line(40, FLOOR, 60, FLOOR, 2.2),
                    pad(38, 55.5f, 62, 55.5f, Follow.HIP), line(50, 55.5f, 50, 66, 2.0, Follow.HIP), pad(41, 66, 59, 66, Follow.HIP, 2.6f),
                ),
            )
        }
        l += rocked(b("lateral_raise"), "hoist_lateral_raise", Rock(SEAT_PIVOT, 0f, -10f))
        l += rocked(b("adductor"), "hoist_inner_thigh", Rock(SEAT_PIVOT, 12f, 0f))
        l += rocked(b("abductor"), "hoist_outer_thigh", Rock(SEAT_PIVOT, -10f, 8f))
        // Glute Master RS-2412: Fuß auf der Fußplatte, der Oberkörper taucht beim Kick ab.
        run {
            val g = b("glute_kick")
            l += rocked(g, "hoist_glute_master", Rock(g.hip, 0f, -10f, feet = false, hands = true), carriage = { it.kind == ShapeKind.PAD && it.follow == Follow.NONE }) {
                it.copy(shapes = it.shapes + listOf(line(it.footA.x + 1, it.footA.y + 1.5f, it.footA.x + 6, it.footA.y + 1.5f, 2.2, Follow.FOOT)))
            }
        }
        // Trizepsstrecken RS-1103: ohne Ellbogenpolster, Griffe neben dem Kopf werden nach vorn oben gestreckt.
        run {
            val r = Rock(SEAT_PIVOT, -8f, 10f)
            val sA = rockedShoulder(SEAT_HIP, -95f, r, 0f)
            val sB = rockedShoulder(SEAT_HIP, -95f, r, 1f)
            val handA = p(sA.x + 4, sA.y - 9.5f)
            val handB = p(sB.x + 20.5f, sB.y - 6.5f)
            val mid = p(sA.x + 16, sA.y - 15)
            l += MotionSpec(
                id = "hoist_triceps_press", focus = Focus.ARM, hip = SEAT_HIP, torso = -95f, rock = r,
                handA = handA, handB = handB, handMid = p(2 * mid.x - (handA.x + handB.x) / 2, 2 * mid.y - (handA.y + handB.y) / 2),
                elbowDir = -1, footA = p(60, 67), footB = p(60, 67),
                shapes = seat(SEAT_HIP, -95f).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + listOf(
                    link(sh.x - 6, 6, Follow.HAND, 1.6), dot(sh.x - 6, 6, 1.6), line(sh.x - 6, 6, 18, 6, 2.2), dot(handA.x, handA.y, 1.9, Follow.HAND),
                    line(60, 60, 66, 60, 1.8),
                ),
            )
        }
        // Bizepscurl RS-2102: Rücken an der Lehne, Oberarme am Körper, Kabelgriffe von vorn unten; nach hinten schaukelnd.
        run {
            val r = Rock(SEAT_PIVOT, 0f, 15f)
            val t = -92f
            val sA = shoulderOf(SEAT_HIP, t)
            val handA = p(sA.x + 4, sA.y + 21.3f)
            // Am Ende: Unterarm nach vorn oben, Ellbogen bleibt am (zurückgelehnten) Rumpf.
            val hipB = MotionEngine.rotate(SEAT_HIP, r.pivot, -15f)
            val tB = t - 15f
            val elbowB = body(hipB, tB, 11f, 0.6f)
            val handB = p(elbowB.x + 11 * cos(rad(-60f)), elbowB.y + 11 * sin(rad(-60f)))
            val elbowM = body(MotionEngine.rotate(SEAT_HIP, r.pivot, -7.5f), t - 7.5f, 11f, 0.6f)
            val mid = p(elbowM.x + 11 * cos(rad(15f)), elbowM.y + 11 * sin(rad(15f)))
            l += MotionSpec(
                id = "hoist_biceps_curl", focus = Focus.ARM, hip = SEAT_HIP, torso = t, rock = r,
                handA = handA, handB = handB, handMid = p(2 * mid.x - (handA.x + handB.x) / 2, 2 * mid.y - (handA.y + handB.y) / 2),
                elbowDir = 1, footA = p(60, 67), footB = p(60, 67), prop = Prop.CABLE, cableAnchor = p(68, 60),
                shapes = seat(SEAT_HIP, t).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + listOf(
                    pad(66, 57, 70, 63, w = 3.0), line(68, 63, 68, FLOOR, 1.8),
                ),
            )
        }
        // Seated Mid Row RS-2203: ohne Brustpolster, Hebel von oben vorn, Griffe enden am Bauch; Sitz hebt und kippt nach hinten.
        run {
            val r = Rock(p(46, 63), -5f, 15f)
            val t = -90f
            val sA = rockedShoulder(SEAT_HIP, t, r, 0f)
            val hipB = MotionEngine.rotate(SEAT_HIP, r.pivot, -15f)
            val navel = body(hipB, t - 15f, 7f, 5.5f)
            l += MotionSpec(
                id = "hoist_mid_row", focus = Focus.ARM, hip = SEAT_HIP, torso = t, rock = r,
                handA = p(sA.x + 21.3f, sA.y + 1.5f), handB = navel, elbowDir = 1, footA = p(64, 63), footB = p(64, 63),
                shapes = seat(SEAT_HIP, t, back = false).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + listOf(
                    link(sA.x + 27, 6, Follow.HAND, 1.6), dot(sA.x + 27, 6, 1.6), line(sA.x + 27, 6, sA.x + 27, 2, 2.2), line(sA.x + 27, 2, 18, 2, 2.2),
                    dot(sA.x + 21.3f, sA.y + 1.5f, 1.9, Follow.HAND), pad(62, 65.2f, 69, 65.2f, w = 2.2),
                ),
            )
        }
        // Plate-Loaded Mid Row RPL-5203A: Brustpolster am Schlitten, die Zugarme sind unten vorn gelagert und schwenken zur Person.
        run {
            val r = Rock(p(46, 63), -5f, 12f)
            val t = -88f
            val sA = rockedShoulder(SEAT_HIP, t, r, 0f)
            val sB = rockedShoulder(SEAT_HIP, t, r)
            val handA = p(sA.x + 21, sA.y + 3); val handB = p(sB.x + 7, sB.y + 11)
            val pv = onBisector(handA, handB, y = 63f)
            val s = shoulderOf(SEAT_HIP, t)
            l += MotionSpec(
                id = "hoist_mid_row_plate", focus = Focus.ARM, hip = SEAT_HIP, torso = t, rock = r,
                handA = handA, handB = handB, elbowDir = 1, footA = p(64, 63), footB = p(64, 63), stackX = null,
                shapes = seat(SEAT_HIP, t, back = false).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + plateTower(88f, 34f) + workPlate(69f, 65f) + listOf(
                    line(46, FLOOR, 88, FLOOR, 2.2),
                    pad(s.x + 6, s.y + 3, s.x + 6, s.y + 13).copy(rocks = true), line(s.x + 7, s.y + 9, s.x + 20, s.y + 11, 2.0).copy(rocks = true),
                    line(s.x + 20, s.y + 11, 58, 60, 2.2).copy(rocks = true), line(46, 60, 58, 60, 2.2).copy(rocks = true),
                    link(pv.x, pv.y, Follow.HAND, 2.0), dot(pv.x, pv.y, 2.0), dot(handA.x, handA.y, 2.0, Follow.HAND),
                    pad(61, 65.5f, 69, 65.5f, w = 2.2).copy(rocks = true),
                ),
            )
        }
        // Prone Leg Curl RS-2408: schräg bäuchlings (Kopf höher als Hüfte), Knie an der Drehachse;
        // beim Beugen taucht der Oberkörper mit dem Brustpolster ab.
        run {
            val hip = p(40, 44)
            val knee = p(25.5f, 47.9f)
            fun foot(deg: Float) = p(knee.x + 15 * cos(rad(deg)), knee.y + 15 * sin(rad(deg)))
            val a = foot(170f); val bb = foot(290f); val m = foot(230f)
            val s = shoulderOf(hip, -35f)
            l += MotionSpec(
                id = "hoist_prone_leg_curl", focus = Focus.LEG, hip = hip, torso = -35f, rock = Rock(hip, 0f, -20f, feet = false, hands = true),
                handA = p(s.x + 6, s.y + 9), handB = p(s.x + 6, s.y + 9), elbowDir = 1,
                footA = a, footB = bb, footMid = p(2 * m.x - (a.x + bb.x) / 2, 2 * m.y - (a.y + bb.y) / 2), kneeDir = 1, stackX = 90f,
                shapes = listOf(
                    pad(body(hip, -35f, 3f, 4.6f).x, body(hip, -35f, 3f, 4.6f).y, body(hip, -35f, 19f, 4.6f).x, body(hip, -35f, 19f, 4.6f).y).copy(rocks = true),
                    pad(knee.x + 2, knee.y + 3.4f, hip.x + 1, hip.y + 4.6f), line(34, 50, 34, FLOOR, 2.2), line(24, FLOOR, 60, FLOOR, 2.2),
                    line(s.x + 6, s.y + 11, s.x + 6, s.y + 7, 1.8).copy(rocks = true), line(52, 44, 60, FLOOR, 2.0),
                    pad(a.x - 1, a.y - 3.2f, a.x + 3, a.y - 3.2f, Follow.FOOT), link(knee.x, knee.y, Follow.FOOT, 1.6), dot(knee.x, knee.y, 1.4),
                ),
            )
        }
        // Rotary Calf RS-2415: Sitz wie an der Beinpresse, Beine fast gestreckt, nur das Sprunggelenk arbeitet;
        // die Fußplatte dreht um eine Achse nahe dem Knöchel, der Schlitten schaukelt mit.
        run {
            val hip = p(36, 55); val t = -115f
            val r = Rock(hip, 0f, 8f, feet = false, hands = true)
            l += MotionSpec(
                id = "hoist_rotary_calf", focus = Focus.LEG, hip = hip, torso = t, rock = r,
                handA = p(39, 58), handB = p(39, 58), footA = p(63.5f, 52.5f), footB = p(61.8f, 54.8f),
                shapes = seat(hip, t, backLen = 22f).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + listOf(
                    link(67.5f, 59, Follow.FOOT, 2.4, 5.5f, -6.5f), dot(67.5f, 59, 1.6), line(67.5f, 59, 70, FLOOR, 2.0),
                ),
            )
        }
        // Abdominals RS-2601: Griffe über dem Kopf, Oberkörper rollt ein, die Knie heben sich hinter den Rollen
        // (Klappmesser), der Sitz kippt nach hinten.
        run {
            val r = Rock(SEAT_PIVOT, 0f, 15f, feet = false)
            val sA = shoulderOf(SEAT_HIP, -95f)
            val hipB = MotionEngine.rotate(SEAT_HIP, r.pivot, -15f)
            val sB = shoulderOf(hipB, -75f)
            l += MotionSpec(
                id = "hoist_abdominals", focus = Focus.TORSO, hip = SEAT_HIP, torso = -95f, torsoB = -60f, rock = r,
                handA = p(sA.x + 4, sA.y - 19), handB = p(sB.x + 9, sB.y + 1), elbowDir = -1,
                footA = p(60, 67), footB = p(61, 57),
                shapes = seat(SEAT_HIP, -95f).map { if (it.kind == ShapeKind.PAD) it.copy(rocks = true) else it } + listOf(
                    link(sA.x - 8, 3, Follow.HAND, 1.6), dot(sA.x - 8, 3, 1.6), line(sA.x - 8, 3, 18, 3, 2.2), dot(sA.x + 4, sA.y - 19, 1.9, Follow.HAND),
                    pad(62.5f, 60, 62.5f, 65, Follow.FOOT), link(54, 62, Follow.FOOT, 1.6, 3.5f, -1),
                ),
            )
        }
        // Rotary Torso RS-2602 (Vorderansicht): kniend, Brust am Polster; die Kniebank dreht das Becken
        // gegen den festgehaltenen Oberkörper. Darstellung: beide Knie wandern zur Seite.
        l += MotionSpec(
            id = "rotary_kneeling", view = MotionView.FRONT, focus = Focus.TORSO, hip = p(50, 46),
            elbowA = p(3, 9), handA = p(-1, 15), handB = p(-1, 15),
            kneeA = p(7, 14), kneeB = p(-1, 14), footA = p(7.5f, 19), footB = p(-0.5f, 19),
            limbMode = LimbMode.ALTERNATING, modeLimb = Limb.LEG,
            shapes = listOf(
                pad(43, 31, 57, 31, w = 3.4), line(50, 32, 50, 40, 1.8), line(64, 26, 64, FLOOR, 2.2, mirror = true),
                pad(39, 63.2f, 61, 63.2f, w = 2.6), line(50, 64.5f, 50, FLOOR, 2.2),
            ),
        )
    }
}
