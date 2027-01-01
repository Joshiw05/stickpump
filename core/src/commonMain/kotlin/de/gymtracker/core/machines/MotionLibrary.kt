package de.gymtracker.core.machines

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bewegungsmuster der Geräte (Schlüssel = `pattern` in `assets/machines.json`).
 * Jede Animation ist selbst entworfen: Pose A (Start) und Pose B (Endposition) plus vereinfachtes Gerät.
 */
object MotionLibrary {

    private fun p(x: Number, y: Number) = Pt(x.toFloat(), y.toFloat())
    private fun line(x1: Number, y1: Number, x2: Number, y2: Number, w: Number = 1.6f, f: Follow = Follow.NONE, mirror: Boolean = false) =
        MotionShape(ShapeKind.LINE, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), f, w.toFloat(), mirror)
    private fun pad(x1: Number, y1: Number, x2: Number, y2: Number, f: Follow = Follow.NONE, w: Number = 3.2f, mirror: Boolean = false) =
        MotionShape(ShapeKind.PAD, x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), f, w.toFloat(), mirror)
    private fun dot(x: Number, y: Number, r: Number = 1.8f, f: Follow = Follow.NONE, mirror: Boolean = false) =
        MotionShape(ShapeKind.DOT, x.toFloat(), y.toFloat(), 0f, 0f, f, r.toFloat(), mirror)
    private fun link(x: Number, y: Number, f: Follow, w: Number = 1.4f) =
        MotionShape(ShapeKind.LINK, x.toFloat(), y.toFloat(), 0f, 0f, f, w.toFloat())

    /** Links und rechts vertauscht. */
    private fun MotionSpec.mirrored(): MotionSpec {
        fun m(q: Pt) = Pt(100f - q.x, q.y)
        return copy(
            hip = m(hip), torso = 180f - torso, handA = m(handA), handB = m(handB), footA = m(footA), footB = m(footB), footMid = footMid?.let(::m),
            stackX = stackX?.let { 100f - it }, shapes = shapes.map { it.copy(x1 = 100f - it.x1, x2 = if (it.kind == ShapeKind.LINK) -it.x2 else 100f - it.x2) },
        )
    }

    private fun rad(d: Float) = d * PI.toFloat() / 180f
    private fun shoulderOf(hip: Pt, torso: Float) =
        Pt(hip.x + MotionEngine.TORSO_LEN * cos(rad(torso)), hip.y + MotionEngine.TORSO_LEN * sin(rad(torso)))

    /** Sitz, Sitzpfosten und Rückenpolster hinter dem Rumpf. */
    private fun seat(hip: Pt, torso: Float, back: Boolean = true, backLen: Float = 21f): List<MotionShape> {
        val out = mutableListOf(
            pad(hip.x - 7, hip.y + 3.2f, hip.x + 7, hip.y + 3.2f),
            line(hip.x, hip.y + 4.5f, hip.x, MotionEngine.FLOOR_Y, 2.2f),
            line(hip.x - 6, MotionEngine.FLOOR_Y, hip.x + 6, MotionEngine.FLOOR_Y, 2.2f),
        )
        if (back) {
            // Polster parallel zum Rumpf, um 3,6 Einheiten nach hinten versetzt.
            val ux = cos(rad(torso))
            val uy = sin(rad(torso))
            val nx = uy
            val ny = -ux // senkrecht, zeigt nach hinten
            val o = 3.8f
            val a = Pt(hip.x + nx * o + ux * 1f, hip.y + ny * o + uy * 1f)
            val b = Pt(a.x + ux * backLen, a.y + uy * backLen)
            out += pad(a.x, a.y, b.x, b.y)
            out += line(a.x + ux * 2 + nx * 1.5f, a.y + uy * 2 + ny * 1.5f, hip.x - 2, MotionEngine.FLOOR_Y, 1.6f)
        }
        return out
    }

    private val SEAT_HIP = p(46, 53)
    private const val SEAT_TORSO = -95f
    private val SEAT_FOOT = p(60, 67)

    private fun seated(
        id: String,
        handA: Pt, handB: Pt,
        torso: Float = SEAT_TORSO,
        hip: Pt = SEAT_HIP,
        foot: Pt = SEAT_FOOT,
        handMid: Pt? = null,
        elbowDir: Int = 1,
        focus: Focus = Focus.ARM,
        extra: List<MotionShape> = emptyList(),
        back: Boolean = true,
    ) = MotionSpec(
        id = id, focus = focus, hip = hip, torso = torso,
        handA = handA, handB = handB, handMid = handMid, footA = foot, footB = foot,
        elbowDir = elbowDir, shapes = seat(hip, torso, back) + extra,
    )

    /** Bizeps-Curls: der Oberarm steht still, nur der Unterarm bewegt sich. */
    private val PIN_ELBOW = setOf(
        "curl", "curl_seated", "curl_lying", "incline_curl", "concentration_curl", "preacher_curl", "cable_curl_lying", "cable_curl_lying_high",
        "biceps", "hoist_biceps_curl", "hammer_mts_biceps",
    )

    val all: Map<String, MotionSpec> by lazy { build().map { if (it.id in PIN_ELBOW) it.copy(pinElbow = true) else it }.associateBy { it.id } }

    /** Frühere Muster, die in einem anderen aufgegangen sind; eigene Übungen auf dem Gerät tragen sie noch. */
    private val REPLACED = mapOf(
        "hoist_outer_thigh" to "gym_abductor", "hoist_inner_thigh" to "gym_adductor", "crunch_dual" to "crunch", "hoist_abdominals" to "crunch", "gym_twister" to "rotary",
    )

    fun forPattern(pattern: String?): MotionSpec? = pattern?.let { all[REPLACED[it] ?: it] }

    private fun build(): List<MotionSpec> {
        val list = mutableListOf<MotionSpec>()
        val sh = shoulderOf(SEAT_HIP, SEAT_TORSO)

        // --- Drücken ---
        /**
         * Presse mit Hebel von oben: [id] mit Gewichtsstapel direkt hinter der Lehne (das Seil läuft vom Drehpunkt über die Umlenkrolle zu
         * den Gewichten), [plateId] mit Gestell und Scheiben am Hebel (Hammer Strength Plate-Loaded).
         */
        fun leverPress(
            id: String, plateId: String, torso: Float, handA: Pt, handB: Pt, pivot: Pt,
            hip: Pt = SEAT_HIP, foot: Pt = SEAT_FOOT, handMid: Pt? = null,
        ): List<MotionSpec> {
            val lever = listOf(link(pivot.x, pivot.y, Follow.HAND), dot(handA.x, handA.y, 2.0, Follow.HAND), dot(pivot.x, pivot.y, 2.4))
            val press = seated(
                id, torso = torso, hip = hip, foot = foot, handA = handA, handB = handB, handMid = handMid,
                extra = lever + listOf(line(29, 5, pivot.x, 5, 2.2), line(pivot.x, 5, pivot.x, pivot.y, 2.2), line(29, 5, 29, 12, 2.2), line(29, 7.8, pivot.x, 7.8, 0.8), dot(29, 7.8, 1.6)),
            ).copy(stackX = 29f)
            return listOf(press, press.copy(
                id = plateId, stackX = null,
                shapes = seat(hip, torso) + listOf(
                    line(24, 5, pivot.x, 5, 2.6), line(pivot.x, 5, pivot.x, pivot.y, 2.6), line(24, 5, 24, MotionEngine.FLOOR_Y, 2.6), line(18, MotionEngine.FLOOR_Y, 46, MotionEngine.FLOOR_Y, 2.2),
                    dot(24, 56, 6.2), dot(24, 56, 1.4), dot(24, 42, 6.2), dot(24, 42, 1.4),
                    MotionShape(ShapeKind.DISC, pivot.x, pivot.y, -32f, 13f, Follow.HAND, 5.4f),
                ) + lever,
            ))
        }
        list += leverPress("chest_press", "hammer_chest_press", SEAT_TORSO, p(sh.x + 5, sh.y + 5), p(sh.x + 21, sh.y + 3), p(sh.x + 6, 10))
        /** Griff am Ende eines starren Hebels: [deg] Grad vor der Senkrechten unter dem Drehpunkt. */
        fun onLever(pivot: Pt, r: Float, deg: Float) = p(pivot.x + r * sin(rad(deg)), pivot.y + r * cos(rad(deg)))
        /** Hände auf dem Kreisbogen des Hebels von [handA] bis [endDeg]: Endpunkt und Kontrollpunkt. */
        fun leverArc(pivot: Pt, handA: Pt, endDeg: Float): Pair<Pt, Pt> {
            val r = hypot(handA.x - pivot.x, handA.y - pivot.y)
            val startDeg = atan2(handA.x - pivot.x, handA.y - pivot.y) * 180f / PI.toFloat()
            val b = onLever(pivot, r, endDeg)
            val m = onLever(pivot, r, (startDeg + endDeg) / 2f)
            return b to p(2 * m.x - (handA.x + b.x) / 2f, 2 * m.y - (handA.y + b.y) / 2f)
        }
        run {
            val hip = p(54, 53)
            val foot = p(68, 67)
            val t = -115f
            val s = shoulderOf(hip, t)
            val a = p(s.x + 5, s.y - 1)
            val pivot = p(s.x - 4, 8)
            val (b, mid) = leverArc(pivot, a, 55f)
            val press = leverPress("incline_press", "hammer_incline_press", t, a, b, pivot, hip, foot, mid)
            list += press
            // Hammer Super Incline (IL-FMP) sieht aus wie die normale Schrägbankpresse.
            list += press[1].copy(id = "hammer_incline_press_steep")
            // Gym80 3023N: Der Turm steht neben der Person, der Hebel mit dem Griff hängt oben daran.
            val top = p(s.x + 0.5f, 11)
            val (gb, gm) = leverArc(top, a, 54f)
            list += seated(
                "gym_incline_press", hip = hip, torso = t, foot = foot, handA = a, handB = gb, handMid = gm,
                extra = listOf(link(top.x, top.y, Follow.HAND), dot(a.x, a.y, 2.0, Follow.HAND), dot(top.x, top.y, 2.4)),
            ).copy(stackX = top.x)
        }
        run {
            val t = -85f
            val s = shoulderOf(SEAT_HIP, t)
            list += leverPress("decline_press", "", t, p(s.x + 5, s.y + 6), p(s.x + 19, s.y + 11), p(s.x + 11, 10)).first()
            // Hammer Strength: Lehne leicht nach hinten geneigt, gedrückt wird weiter nach unten.
            val hip = p(50, 53)
            val r = shoulderOf(hip, -107f)
            list += leverPress("hammer_mts_decline_press", "hammer_decline_press", -107f, p(r.x + 6, r.y + 7), p(r.x + 18, r.y + 10.5f), p(r.x + 14, 10), hip, p(64, 67))
        }
        list += seated(
            "shoulder_press", torso = -92f,
            handA = p(sh.x + 5, sh.y - 1), handB = p(sh.x + 4, sh.y - 21),
            extra = listOf(dot(sh.x + 5, sh.y - 1, 2.0, Follow.HAND), line(sh.x - 1, sh.y - 1, sh.x + 9, sh.y - 1, 1.8, Follow.HAND)),
        )
        list += seated(
            "dip", torso = -92f, elbowDir = -1,
            handA = p(sh.x + 3, sh.y + 9), handB = p(sh.x + 3, sh.y + 21),
            extra = listOf(dot(sh.x + 3, sh.y + 9, 2.0, Follow.HAND), link(sh.x + 14, sh.y + 9, Follow.HAND)),
        )
        // --- Ziehen ---
        run {
            val t = -88f
            val s = shoulderOf(SEAT_HIP, t)
            val chest = listOf(pad(s.x + 6, s.y + 2, s.x + 6, s.y + 14))
            // Rudermaschine mit Brustpolster: der Stapel steht vorn (rechts), die Griffe zeigen zum Gerät.
            list += seated(
                "row_seated", torso = t, back = false,
                handA = p(s.x + 21, s.y + 4), handB = p(s.x + 4, s.y + 8),
                extra = chest + listOf(link(84, s.y + 4, Follow.HAND), dot(s.x + 21, s.y + 4, 2.0, Follow.HAND)),
            ).copy(stackX = 88f)
            list += seated(
                "iso_row", torso = -82f, back = false,
                handA = p(s.x + 22, s.y + 6), handB = p(s.x + 5, s.y + 9),
                extra = chest + listOf(link(s.x + 22, 60, Follow.HAND), dot(s.x + 22, s.y + 6, 2.0, Follow.HAND)),
            )
            // Rudern sitzend am Kabelzug: Bank, Füße auf der Fußplatte, Turm vorn. Start vorgebeugt mit gestreckten Armen,
            // Zug zum Bauch bis der Oberkörper leicht zurückliegt; das Kabel bleibt waagrecht. Griffart (V-Griff, Stange, Seil) ist Sache der Übung.
            run {
                val hip = p(32, 53)
                val foot = p(58, 60)
                val rowBench = listOf(
                    pad(14, 56.4f, 40, 56.4f), line(18, 57.5f, 18, MotionEngine.FLOOR_Y, 2.0), line(36, 57.5f, 36, MotionEngine.FLOOR_Y, 2.0),
                    pad(61, 51, 61, 65), line(61, 65, 71, MotionEngine.FLOOR_Y, 1.8), line(14, MotionEngine.FLOOR_Y, 72, MotionEngine.FLOOR_Y, 1.8),
                )
                list += MotionSpec(
                    id = "cable_row", focus = Focus.ARM, hip = hip, torso = -70f, torsoB = -96f,
                    handA = p(58, 42), handB = p(37, 45), footA = foot, footB = foot, stackX = 88f, stackRope = p(82, 44),
                    shapes = rowBench + listOf(link(82, 44, Follow.HAND, 1.0), dot(58, 42, 1.9, Follow.HAND)),
                )
                // Kniend am hohen Kabel: beide Knie auf der Matte, Zug von oben vorn zur Brust, Ellbogen nach hinten.
                val kHip = p(44, 51.5f)
                list += MotionSpec(
                    id = "cable_row_high_kneeling", focus = Focus.ARM, hip = kHip, torso = -90f,
                    handA = p(61, 21), handB = p(48, 38), footA = p(31.5f, 66.5f), footB = p(31.5f, 66.5f), stackX = 88f, stackRope = p(82, 14),
                    shapes = listOf(
                        pad(26, 68.2f, 52, 68.2f, w = 2.4f),
                        link(82, 14, Follow.HAND, 1.0), dot(61, 21, 1.9, Follow.HAND),
                    ),
                )
            }
            // Hammer High Row: Sitz und Oberschenkelpolster, kein Brustpolster; Griffe hoch vorn, Zug nach unten/hinten.
            val thighPad = pad(SEAT_HIP.x + 8, SEAT_HIP.y - 4.5f, SEAT_HIP.x + 15, SEAT_HIP.y - 4.5f)
            list += seated(
                "high_row", torso = -84f, back = false,
                handA = p(s.x + 16, s.y - 14), handB = p(s.x + 2, s.y + 7),
                extra = listOf(thighPad, link(s.x + 24, 4, Follow.HAND), dot(s.x + 16, s.y - 14, 2.0, Follow.HAND), line(s.x + 24, 4, s.x + 24, 0, 2.2)),
            )
            // Hammer D.Y. Row: Brust am Polster, Untergriff von vorn oben bis zur Taille.
            list += seated(
                "dy_row", torso = -84f, back = false,
                handA = p(s.x + 15, s.y - 12), handB = p(s.x + 3, s.y + 13),
                extra = chest + listOf(link(s.x + 24, 4, Follow.HAND), dot(s.x + 15, s.y - 12, 2.0, Follow.HAND), line(s.x + 24, 4, s.x + 24, 0, 2.2)),
            )
        }
        run {
            val t = -75f
            val s = shoulderOf(SEAT_HIP, t)
            list += seated(
                "low_row", torso = t, back = false,
                handA = p(s.x + 16, s.y + 17), handB = p(s.x + 1, s.y + 12),
                extra = listOf(pad(s.x + 5, s.y + 3, s.x + 4, s.y + 15), link(s.x + 18, 66, Follow.HAND), dot(s.x + 16, s.y + 17, 2.0, Follow.HAND)),
            )
        }
        run {
            val t = -100f
            val hip = SEAT_HIP
            val s = shoulderOf(hip, t)
            val bar = { y: Float -> line(s.x - 6, y, s.x + 12, y, 1.8, Follow.HAND) }
            val thigh = pad(hip.x + 8, hip.y - 4.5f, hip.x + 15, hip.y - 4.5f)
            list += seated(
                "pulldown", torso = t, back = false,
                handA = p(s.x + 5, s.y - 21), handB = p(s.x + 6, s.y - 2),
                extra = listOf(thigh, bar(s.y - 21), link(s.x + 4, 3, Follow.HAND), line(s.x + 4, 3, 18, 3, 2.2)),
            )
            list += seated(
                "pulldown_front", torso = -96f, back = false,
                handA = p(s.x + 8, s.y - 20), handB = p(s.x + 8, s.y + 1),
                extra = listOf(thigh, dot(s.x + 8, s.y - 20, 2.0, Follow.HAND), link(s.x - 10, 8, Follow.HAND)),
            )
            list += MotionSpec(
                id = "assist_dip_chin", focus = Focus.ARM,
                hip = p(46, 50), hipB = p(46, 42), torso = -88f,
                handA = p(48, 6.5), handB = p(48, 6.5),
                footA = p(33, 62), footB = p(33, 54), kneeDir = 1,
                // Gewichtsblock vorn (Blickrichtung), Säule mit Griffbügel; das Kniepolster sitzt an einem starren Arm der Säule.
                stackX = 87f,
                shapes = listOf(
                    line(40, 6.5, 72, 6.5, 2.4), pad(72, 8, 72, 66, w = 3.6f), pad(87, 10, 87, 33, w = 13f),
                    pad(30, 65.5, 46, 65.5, Follow.FOOT), line(46, 66.5f, 72, 66.5f, 2.2, Follow.FOOT), line(38, 67, 38, 68, 1.6, Follow.FOOT),
                ),
            )
        }
        run {
            // Pullover-Maschine (Hammer PL-PO, Gym80 3012N): Lehne ~30° zurück, Oberarme drücken mit dem Ellbogen
            // gegen Polster eines Hebels, der um die Schulterachse schwingt; Ellbogen bleibt etwa 90° gebeugt.
            val hip = p(48, 54)
            val t = -120f
            val s = shoulderOf(hip, t)
            val r = 11f
            fun at(deg: Float) = p(s.x + r * cos(rad(deg)), s.y + r * sin(rad(deg)))
            // Ellbogen: von über/hinter dem Kopf (-120°) nach vorn unten neben den Rumpf (+75°); Hand 90° dazu.
            fun hand(deg: Float) = at(deg).let { e -> p(e.x + 11 * cos(rad(deg + 90)), e.y + 11 * sin(rad(deg + 90))) }
            list += seated(
                "pullover", hip = hip, torso = t, foot = p(64, 67),
                handA = hand(-125f), handB = hand(70f), handMid = hand(-27f).let { m -> p(2 * m.x - (hand(-125f).x + hand(70f).x) / 2, 2 * m.y - (hand(-125f).y + hand(70f).y) / 2) },
                elbowDir = -1,
                extra = listOf(
                    pad(at(-125f).x - 1.5f, at(-125f).y - 1.5f, at(-125f).x + 1.5f, at(-125f).y + 1.5f, Follow.ELBOW, 3.4),
                    link(s.x, s.y, Follow.ELBOW, 1.6), dot(s.x, s.y, 1.6),
                ),
            )
        }
        // T-Bar-Rudern (stehend, Brust auf Polster)
        run {
            // Brustgestütztes T-Bar-Rudern (Hammer IL-TBR, Gym80 4018): Brust auf dem Schrägpolster (~40°),
            // Füße auf der schrägen Plattform, Griffe hängen unter dem Polster und gehen zum Bauch.
            val hip = p(38, 40)
            val t = -40f
            val s = shoulderOf(hip, t)
            val ux = cos(rad(t)); val uy = sin(rad(t))
            val nx = -uy; val ny = ux // nach vorn unten (unter die Brust)
            val o = 5.2f
            list += MotionSpec(
                id = "tbar", hip = hip, torso = t,
                handA = p(s.x + 2, s.y + 21), handB = p(s.x - 4.5f, s.y + 10),
                footA = p(42, 63), footB = p(42, 63), elbowDir = 1, stackX = null,
                shapes = listOf(
                    pad(hip.x + ux * 8 + nx * o, hip.y + uy * 8 + ny * o, s.x + nx * o, s.y + ny * o),
                    line(hip.x + ux * 12 + nx * o, hip.y + uy * 12 + ny * o, hip.x + ux * 12 + nx * o, 68, 1.8),
                    pad(34, 65.5f, 50, 62.5f, w = 2.4), line(36, 65.5f, 36, 68, 1.6),
                    link(90, 64, Follow.HAND), dot(s.x + 2, s.y + 21, 2.0, Follow.HAND), dot(80, 60, 5.5, Follow.HAND),
                ),
            )
        }
        // --- Arme ---
        run {
            val t = -80f
            val hip = SEAT_HIP
            val s = shoulderOf(hip, t)
            list += seated(
                "biceps", torso = t, back = false,
                handA = p(s.x + 18, s.y + 13), handB = p(s.x + 6, s.y - 4),
                // Gym80 Sygnum: schräges, gepolstertes Armpolster auf Säule, Hebelgriffe; der Turm steht seitlich neben dem Sitzenden
                // (in der Seitenansicht hinter der Figur, auf ihrer Höhe)
                extra = listOf(
                    pad(s.x + 3, s.y + 4, s.x + 15, s.y + 12.5f, w = 4.6f), line(s.x + 9, s.y + 10, s.x + 9, 68, 2.4),
                    line(s.x + 3, 68, s.x + 16, 68, 2.4),
                    line(s.x + 25, s.y + 16, s.x + 25, 68, 2.4),
                    link(s.x + 25, s.y + 16, Follow.HAND, 2.0), dot(s.x + 25, s.y + 16, 2.0), dot(s.x + 18, s.y + 13, 2.3, Follow.HAND),
                    pad(SEAT_HIP.x, 10, SEAT_HIP.x, 33, w = 13f),
                ),
            ).copy(stackX = SEAT_HIP.x)
            list += seated(
                "triceps", torso = -86f, back = true,
                handA = p(s.x + 6, s.y - 4), handB = p(s.x + 18, s.y + 13),
                extra = listOf(pad(s.x + 4, s.y + 5, s.x + 13, s.y + 11), dot(s.x + 6, s.y - 4, 2.0, Follow.HAND)),
            )
        }
        // Gym80-artige Brustmaschine (z. B. 3014): einarmig, seitlich zur Maschine auf einem Hocker sitzend.
        // Der Hebelarm schwenkt den Griff von Schulterhöhe neben dem Körper vor die Brust (horizontale Adduktion).
        list += MotionSpec(
            id = "shrug", focus = Focus.TORSO, hip = p(46, 37.6f), torso = -90f,
            handA = p(47, 38), handB = p(47, 33.5f), footA = p(47, 67), footB = p(47, 67), stackX = null,
            // Die Schultern heben sich deutlich zu den Ohren, der Kopf bleibt ruhig, die Arme hängen gestreckt.
            shoulderRise = 5f,
            shapes = listOf(line(38, 38, 56, 38, 2.0, Follow.HAND), dot(38, 38, 4.5, Follow.HAND), dot(56, 38, 4.5, Follow.HAND)),
        )
        // --- Beine ---
        val legSeat = SEAT_HIP
        val handsOnSeat = p(legSeat.x + 2, legSeat.y + 1)
        list += MotionSpec(
            id = "leg_ext", focus = Focus.LEG, hip = legSeat, torso = -100f,
            handA = handsOnSeat, handB = handsOnSeat, footA = p(59, 67), footB = p(74, 49),
            shapes = seat(legSeat, -100f) + listOf(pad(60, 62.5f, 60, 66.5f, Follow.FOOT), link(61, 52.5f, Follow.FOOT, 1.6)),
        )
        list += MotionSpec(
            id = "leg_curl_seated", focus = Focus.LEG, hip = legSeat, torso = -100f,
            handA = handsOnSeat, handB = handsOnSeat, footA = p(74, 51), footB = p(55, 66),
            shapes = seat(legSeat, -100f) + listOf(pad(54, 48.5f, 61, 48.5f), pad(68, 55.5f, 74, 55.5f, Follow.FOOT), link(61, 53, Follow.FOOT, 1.6)),
        )
        list += MotionSpec(
            id = "leg_curl_lying", focus = Focus.LEG, hip = p(52, 47), torso = 180f,
            handA = p(25, 57), handB = p(25, 57), footA = p(81, 48), footB = p(66, 31), stackX = 92f,
            shapes = listOf(pad(22, 51, 66, 51), line(26, 52, 26, 68, 2.0), line(60, 52, 60, 68, 2.0), pad(75, 45, 80, 45, Follow.FOOT), link(67, 50, Follow.FOOT, 1.6)),
        ).mirrored() // Bauchlage: Kopf rechts, sonst läge die Figur auf dem Rücken.
        list += MotionSpec(
            id = "leg_curl_standing", focus = Focus.LEG, hip = p(46, 37.5), torso = -84f,
            handA = p(56, 26), handB = p(56, 26), footA = p(47, 67), footB = p(31, 55), farFoot = p(47, 67),
            shapes = listOf(pad(52, 38, 52, 47), line(52, 42, 64, 42, 1.6), line(64, 20, 64, 68, 2.2), dot(56, 26, 1.8),
                pad(44.5f, 62, 44.5f, 66, Follow.FOOT), link(52, 48, Follow.FOOT, 1.6)),
        )
        run {
            val hip = p(40, 52)
            val t = -125f
            list += MotionSpec(
                id = "leg_press", focus = Focus.LEG, hip = hip, torso = t,
                handA = p(42, 55), handB = p(42, 55), footA = p(53, 42), footB = p(66, 33), kneeDir = -1,
                shapes = seat(hip, t, backLen = 22f) + listOf(line(53, 35, 59, 49, 2.6, Follow.FOOT), line(70, 30, 92, 68, 1.6), line(56, 42, 70, 30, 1.2, Follow.FOOT)),
            )
            // Wadenpresse an der Beinpresse: Knie fast gestreckt, nur die Fußballen drücken die Platte weg.
            val a = p(62, 35.8f)
            list += list.last().let { lp ->
                lp.copy(id = "calf_press", footA = a, footB = p(64.2f, 34.2f), shapes = lp.shapes.map { s ->
                    if (s.follow != Follow.FOOT) s else s.copy(x1 = s.x1 + a.x - lp.footA.x, y1 = s.y1 + a.y - lp.footA.y, x2 = s.x2 + a.x - lp.footA.x, y2 = s.y2 + a.y - lp.footA.y)
                })
            }
        }
        fun squat(id: String, t: Float, hipA: Pt, hipB: Pt, foot: Pt, rail: Boolean): MotionSpec {
            val sA = shoulderOf(hipA, t)
            val sB = shoulderOf(hipB, t)
            val ux = cos(rad(t))
            val uy = sin(rad(t))
            val nx = uy
            val ny = -ux
            val shapes = mutableListOf(
                pad(sA.x + nx * 4f, sA.y + ny * 4f, hipA.x + nx * 4f + ux * 6, hipA.y + ny * 4f + uy * 6, Follow.HIP),
                pad(sA.x - 1, sA.y - 1, sA.x + 4, sA.y + 1, Follow.HIP, 2.6),
                line(foot.x - 4, foot.y + 1.2f, foot.x + 10, foot.y + 1.2f, 2.4),
            )
            if (rail) shapes += line(hipA.x + nx * 7f - ux * 30, hipA.y + ny * 7f - uy * 30, hipB.x + nx * 7f + ux * 8, MotionEngine.FLOOR_Y, 1.8)
            return MotionSpec(
                id = id, focus = Focus.LEG, hip = hipA, hipB = hipB, torso = t,
                handA = p(sA.x + 3, sA.y - 1), handB = p(sB.x + 3, sB.y - 1),
                footA = foot, footB = foot, stackX = null, shapes = shapes,
            )
        }
        // Hack Squat: Schlitten auf 45°-Schiene (Hammer PL-HSQ2, Gym80 4159N), Rücken liegt ~45° zurück.
        list += squat("hack", -135f, p(37, 44), p(45, 52), p(55, 64.5f), rail = true).let { sp ->
            sp.copy(shapes = sp.shapes + listOf(pad(50, 67.2f, 63, 63.5f, w = 2.4)))
        }
        // Squat-Maschine (Gym80 4038N): Schulterpolster an einem Hebel mit Drehpunkt hinten unten, Schultern auf flachem Bogen.
        list += squat("squat_machine", -96f, p(44, 38), p(41, 52), p(50, 66.5f), rail = false).let { sp ->
            sp.copy(shapes = sp.shapes + listOf(link(14, 62, Follow.SHOULDER, 2.2), dot(14, 62, 2.0), line(10, 68, 18, 62, 2.0), pad(40, 67.6f, 62, 67.6f, w = 2.0)))
        }
        list += MotionSpec(
            id = "calf_seated", focus = Focus.LEG, hip = legSeat, torso = -95f,
            handA = p(57, 46), handB = p(57, 41.5f), footA = p(61, 66.7f), footB = p(61, 61.8f), toeAnchor = p(65.6f, 66.2f), stackX = null,
            shapes = seat(legSeat, -95f, back = false) + listOf(pad(53, 47.8f, 64, 47.8f, Follow.FOOT), line(64, 47.8f, 66, 68, 1.6), pad(63.5f, 68.4f, 69, 68.4f, w = 2.0)),
        )
        // Hoist RPL-5363 Seated Calf Raise (Scheibenbelastung): sitzend, das Polster liegt auf den Oberschenkeln, Griffe oben am Polster,
        // der Hebel trägt vorn unten eine Scheibe auf einem Horn. Ballen auf der Fußplatte, Fersen heben Polster, Hebel und Scheibe.
        list += MotionSpec(
            id = "hoist_calf_seated_plate", focus = Focus.LEG, hip = legSeat, torso = -95f,
            handA = p(58, 42), handB = p(58, 36.5f), footA = p(61, 66.7f), footB = p(61, 61.5f), toeAnchor = p(65.5f, 65.2f), stackX = null,
            shapes = seat(legSeat, -95f, back = false) + listOf(
                pad(51, 47.8f, 65, 47.8f, Follow.FOOT, w = 4.2f), line(58, 41, 58, 46, 2.4, Follow.FOOT), dot(58, 41, 1.9, Follow.FOOT),
                line(58, 49.5f, 84, 57, 2.4, Follow.FOOT),
                MotionShape(ShapeKind.DOT, 80f, 56f, 0f, 0f, Follow.FOOT, 7.2f), MotionShape(ShapeKind.DOT, 80f, 56f, 0f, 0f, Follow.FOOT, 1.8f),
                dot(86, 60, 2.0), line(86, 60, 86, 68, 2.4),
                pad(58, 66f, 70, 66f, w = 2.4f), line(64, 66, 64, 68, 2.4), line(32, 68, 90, 68, 2.4),
            ),
        )
        // Gym80 Sygnum 3018 Standing Calf Raise Machine: kein Handgriff. Das Polster liegt auf den Schultern, ein Hebel läuft von oben
        // am Rahmen zum Gewichtsstapel. Die Plattform steht etwas über dem Boden, damit die Fersen beim Absenken tiefer als der Ballen kommen.
        list += MotionSpec(
            id = "calf_standing", focus = Focus.LEG, hip = p(43, 37.8f), hipB = p(43, 33.2f), torso = -78f,
            handA = p(46, 19.5f), handB = p(46, 14.9f), footA = p(44.6f, 66.7f), footB = p(44.6f, 62.5f), toeAnchor = p(48.5f, 65.7f),
            restFoot = p(35, 47), stackX = 72f, stackRope = p(66, 14),
            shapes = listOf(
                line(90, 10, 90, 68, 2.4), dot(90, 15.5f, 2.2),
                MotionShape(ShapeKind.LINK, 90f, 15.5f, 3f, -22.5f, Follow.HIP, 2.4f),
                pad(38, 15.3f, 46, 15.3f, Follow.HIP, w = 4.6f),
                pad(34, 67f, 49.5f, 67f, w = 2.6f),
            ),
        )
        list += MotionSpec(
            id = "glute_kick", focus = Focus.LEG, hip = p(44, 40), torso = -18f,
            handA = p(68, 38), handB = p(68, 38), footA = p(52, 62), footB = p(20, 46), footMid = p(28, 62),
            farFoot = p(46, 67), stackX = 88f,
            shapes = listOf(pad(52, 37, 64, 33), line(58, 36, 58, 68, 2.0), line(68, 32, 68, 68, 2.0), dot(68, 38, 1.8),
                pad(53, 59, 53, 64, Follow.FOOT), link(46, 54, Follow.FOOT, 1.6)),
        )
        list += MotionSpec(
            id = "glute_ham", focus = Focus.LEG, hip = p(54, 40), torso = 180f,
            handA = p(30, 55), handB = p(30, 55), footA = p(55, 67), footB = p(83, 41), footMid = p(78, 66), stackX = null,
            shapes = listOf(pad(24, 44, 55, 44), line(30, 45, 30, 68, 2.0), line(50, 45, 50, 68, 2.0), pad(56, 63, 61, 63, Follow.FOOT), link(56, 45, Follow.FOOT, 1.6)),
        ).mirrored() // Bauchlage
        // --- Rumpf ---
        run {
            val hip = SEAT_HIP
            val sA = shoulderOf(hip, -95f)
            val sB = shoulderOf(hip, -55f)
            // Gym80 5012: Rolle an einem Hebel vor der Brust, keine Griffe, schräge feste Fußplatte, der Turm steht neben der Person.
            val rollA = p(sA.x + 8, sA.y + 7)
            // Starrer Arm: die Rolle dreht mit festem Abstand um die Achse neben der Hüfte.
            val pivot = hip
            fun roll(deg: Float) = MotionEngine.rotate(rollA, pivot, deg)
            list += MotionSpec(
                id = "gym_crunch", focus = Focus.TORSO, hip = hip, torso = -95f, torsoB = -55f,
                handA = rollA, handMid = roll(20f).let { m -> p(2 * m.x - (rollA.x + roll(40f).x) / 2, 2 * m.y - (rollA.y + roll(40f).y) / 2) }, handB = roll(40f), footA = p(64, 61.5f), footB = p(64, 61.5f), toeAnchor = p(68, 58.5f), stackX = 36f,
                shapes = seat(hip, -95f, back = false) + listOf(
                    pad(61.5f, 66, 71.5f, 58.5f, w = 2.6f), line(69.5f, 60.5f, 69.5f, MotionEngine.FLOOR_Y, 2.2f), line(46, MotionEngine.FLOOR_Y, 74, MotionEngine.FLOOR_Y, 2.2f),
                    link(pivot.x, pivot.y, Follow.HAND, 2.2f), dot(pivot.x, pivot.y, 2.2f), line(pivot.x, pivot.y, pivot.x, MotionEngine.FLOOR_Y, 2.0f),
                    MotionShape(ShapeKind.DOT, rollA.x, rollA.y, 0f, 0f, Follow.HAND, 3.6f),
                ),
            )
            val lA = shoulderOf(hip, -62f)
            val lB = shoulderOf(hip, -100f)
            list += MotionSpec(
                id = "low_back", focus = Focus.TORSO, hip = hip, torso = -62f, torsoB = -100f,
                handA = p(lA.x + 3, lA.y + 7), handB = p(lB.x + 3, lB.y + 7), footA = SEAT_FOOT, footB = SEAT_FOOT,
                shapes = seat(hip, -95f, back = false) + listOf(pad(lA.x - 4.5f, lA.y + 1, lA.x - 1, lA.y + 6, Follow.SHOULDER), link(hip.x - 12, hip.y - 10, Follow.SHOULDER, 1.6)),
            )
            list += MotionSpec(
                id = "neck", focus = Focus.TORSO, hip = hip, torso = -93f, torsoB = -84f,
                handA = p(sh.x + 5, sh.y + 21), handB = p(sh.x + 5, sh.y + 21), footA = SEAT_FOOT, footB = SEAT_FOOT,
                shapes = seat(hip, -93f, back = false) + listOf(pad(sh.x + 6, sh.y - 10, sh.x + 6, sh.y - 5, Follow.SHOULDER), link(sh.x + 18, sh.y - 7, Follow.SHOULDER, 1.6)),
            )
        }
        // --- Vorderansicht (Bewegungen zur Seite) ---
        val fHip = p(50, 52)
        val frontSeat = listOf(pad(38, 55.5f, 62, 55.5f), line(50, 56, 50, 68, 2.2), line(42, 68, 58, 68, 2.2))
        val seatedLegs = { k: Pt, f: Pt -> Triple(k, f, k) }
        list += MotionSpec(
            id = "abductor", view = MotionView.FRONT, focus = Focus.LEG, hip = fHip,
            handA = p(4, 22), handB = p(4, 22), elbowA = p(3, 11), elbowB = p(3, 11),
            kneeA = p(2, 6), kneeB = p(12, 5), footA = p(2, 15), footB = p(9, 15), stackX = null,
            shapes = frontSeat + listOf(pad(fHip.x + 4.5f + 2 + 2.2f, 54, fHip.x + 4.5f + 2 + 2.2f, 60, Follow.KNEE, mirror = true)),
        ).also { seatedLegs(it.kneeA!!, it.footA) }
        list += MotionSpec(
            id = "adductor", view = MotionView.FRONT, focus = Focus.LEG, hip = fHip,
            handA = p(4, 22), handB = p(4, 22), elbowA = p(3, 11), elbowB = p(3, 11),
            kneeA = p(13, 5), kneeB = p(1.5f, 6), footA = p(10, 15), footB = p(2, 15), stackX = null,
            shapes = frontSeat + listOf(pad(fHip.x + 4.5f + 13 - 2.2f, 54, fHip.x + 4.5f + 13 - 2.2f, 60, Follow.KNEE, mirror = true)),
        )
        val frontShoulder = Pt(fHip.x + 8.5f, fHip.y - MotionEngine.TORSO_LEN + 2f)
        list += MotionSpec(
            id = "lateral_raise", view = MotionView.FRONT, focus = Focus.ARM, hip = fHip,
            elbowA = p(2.5f, 10.5f), elbowB = p(10.5f, -1.5f), handA = p(5, 20), handB = p(20, -1),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15),
            shapes = frontSeat + listOf(pad(frontShoulder.x + 2.5f + 2.6f, frontShoulder.y + 5, frontShoulder.x + 2.5f + 2.6f, frontShoulder.y + 10, Follow.ELBOW, mirror = true),
                line(frontShoulder.x + 1, frontShoulder.y - 3, 80, frontShoulder.y - 3, 1.4)),
        )
        // Seitheben einarmig am Kabelzug: seitlich zum Turm, die turmnahe Hand hält sich fest, die ferne zieht das untere Kabel
        // diagonal vor dem Körper nach außen oben bis Schulterhöhe (Vorderansicht, die Figur steht frei).
        list += MotionSpec(
            id = "lateral_raise_cable", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38),
            elbowA = p(-2f, 10.5f), elbowB = p(10.5f, -1.5f), handA = p(-8, 19), handB = p(20, -1),
            kneeA = p(1.5f, 15), footA = p(2.5f, 30), footB = p(2.5f, 30), stackX = 12f,
            limbMode = LimbMode.SINGLE, modeLimb = Limb.ARM, restHand = p(8, 21),
            prop = Prop.CABLE, cableAnchor = p(30, 63),
        )
        list += MotionSpec(
            id = "fly", view = MotionView.FRONT, focus = Focus.ARM, hip = fHip,
            elbowA = p(13, 1), elbowB = p(-6.3f, 4), handA = p(13, -10), handB = p(-6.3f, -7),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15),
            shapes = frontSeat + listOf(pad(frontShoulder.x + 13, frontShoulder.y - 8, frontShoulder.x + 13, frontShoulder.y + 1, Follow.HAND, mirror = true)),
        )
        // Butterfly mit gestreckten Armen (Griffe): Arme waagrecht zur Seite, dann vor der Brust zusammen.
        // Gegenstück zu "fly" (Polster, Unterarme senkrecht, Ellbogen 90°).
        list += MotionSpec(
            id = "fly_straight", view = MotionView.FRONT, focus = Focus.ARM, hip = fHip,
            elbowA = p(10.5f, 0.5f), elbowB = p(4, 4), handA = p(21, 0.5f), handB = p(-5, 3),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15),
            shapes = frontSeat + listOf(dot(frontShoulder.x + 21, frontShoulder.y + 0.5f, 2.0, Follow.HAND, mirror = true)),
        )
        // Gym80 3014 (Brust-Crossover sitzend, beidarmig): Frontansicht wie fly_straight, Griffe auf Schulterhöhe,
        // beide Arme fast gestreckt im Bogen vor der Brust zusammen. In der Seitenansicht wäre der Bogen nicht lesbar.
        list += MotionSpec(
            id = "chest_lever_seated", view = MotionView.FRONT, focus = Focus.ARM, hip = fHip,
            elbowA = p(10, -4.5f), elbowB = p(5, 6), handA = p(19.5f, -10), handB = p(-1, 13), handMid = p(13, 6),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15),
            shapes = frontSeat + listOf(
                dot(frontShoulder.x + 19.5f, frontShoulder.y - 10, 2.0, Follow.HAND, mirror = true),
                line(frontShoulder.x + 27, frontShoulder.y - 14, frontShoulder.x + 27, MotionEngine.FLOOR_Y, 2.2, mirror = true),
            ),
        )
        list += MotionSpec(
            id = "rear_delt", view = MotionView.FRONT, focus = Focus.ARM, hip = fHip,
            elbowA = p(4, 4), elbowB = p(11, 0.5f), handA = p(-2, 6), handB = p(21, 1),
            kneeA = p(2, 6), footA = p(2, 15), footB = p(2, 15),
            shapes = frontSeat + listOf(dot(frontShoulder.x - 2, frontShoulder.y + 6, 2.0, Follow.HAND, mirror = true)),
        )
        list += MotionSpec(
            id = "cable_cross", view = MotionView.FRONT, focus = Focus.ARM, hip = p(50, 38),
            elbowA = p(11, -4), elbowB = p(1, 10), handA = p(21, -10), handB = p(-7, 17),
            kneeA = p(2, 15), footA = p(3, 30), footB = p(3, 30), stackX = 88f, twinStack = true, restHand = p(8, 21),
            shapes = listOf(link(88, 12, Follow.HAND).copy(mirror = true), dot(frontShoulder.x + 21, 38 - 20 - 10f, 1.8, Follow.HAND, mirror = true)),
        )
        // Crossover von unten: gleiche Ansicht, die Rollen sitzen unten und die Hände treffen sich vor der oberen Brust.
        list += list.last().copy(
            id = "cable_cross_low", elbowA = p(7, 8.5f), handA = p(15, 16), elbowB = p(1.5f, 6), handB = p(-6.5f, -1.5f),
            shapes = listOf(link(81, 65, Follow.HAND).copy(mirror = true), dot(81, 65, 1.8, mirror = true)),
        )
        // Iron Cross: Die gestreckten Arme drehen nur in der Schulter.
        list += list.first { it.id == "cable_cross" }.copy(
            id = "iron_cross", elbowA = p(10.0f, -4.5f), elbowB = p(-0.2f, 11.0f), elbowMid = p(13.4f, 8.9f), handA = p(19.9f, -8.9f), handB = p(-0.4f, 21.8f), handMid = p(26.6f, 17.6f),
            shapes = listOf(link(88, 12, Follow.HAND).copy(mirror = true), dot(frontShoulder.x + 19.9f, 38 - 20 -8.9f, 1.8, Follow.HAND, mirror = true)),
        )
        list += SpaceMotions.build()
        list += FreeMotions.build()
        list += MachineMotions.build(list.associateBy { it.id })
        val gym80 = Gym80Motions.build(list.associateBy { it.id })
        list.removeAll { old -> gym80.any { it.id == old.id } }
        list += gym80
        return list
    }
}
