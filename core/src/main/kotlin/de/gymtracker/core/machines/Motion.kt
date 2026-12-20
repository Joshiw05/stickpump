package de.gymtracker.core.machines

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Eigene 2D-Ausführungsanimationen für die Geräte: eine Figur an einem vereinfachten Gerät.
 * Koordinatenraum 100 x 75 (y nach unten). Alles ist selbst erstellt, es werden keine fremden Bilder genutzt.
 *
 * Zwei Ansichten:
 * - [MotionView.SIDE]: Seitenansicht, Figur schaut nach rechts. Die Pose entsteht aus Hüfte, Rumpfwinkel
 *   und Hand-/Fußzielen per Zweigelenk-IK, damit Arme und Beine immer gleich lang bleiben.
 * - [MotionView.FRONT]: Vorderansicht (symmetrisch), für Bewegungen zur Seite (Abduktoren, Seitheben, Butterfly).
 *   Gelenke werden relativ zu Schulter bzw. Hüftgelenk der rechten Bildseite angegeben und gespiegelt.
 */
data class Pt(val x: Float, val y: Float) {
    operator fun plus(o: Pt) = Pt(x + o.x, y + o.y)
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
}

enum class MotionView { SIDE, FRONT }
enum class Focus { ARM, LEG, TORSO }
enum class Follow { NONE, HAND, FOOT, KNEE, ELBOW, HIP, SHOULDER }
enum class ShapeKind { LINE, PAD, DOT, LINK }

/** Gerät in der Hand (freie Gewichte, Kabel, Band). */
enum class Prop { NONE, BARBELL, EZ_BAR, DUMBBELL, KETTLEBELL, CABLE, BAND }

/**
 * Teil des Geräts. Koordinaten gelten für Pose A; mit [follow] wandert das Teil mit dem Gelenk mit.
 * LINE/PAD: Strecke (x1,y1)-(x2,y2), PAD ist dick (Polster). DOT: Kreis bei (x1,y1), Radius [width].
 * LINK: Hebel/Seil von festem Punkt (x1,y1) zum Gelenk plus Versatz (x2,y2).
 * [mirror]: in der Vorderansicht zusätzlich gespiegelt an x = 50 zeichnen.
 */
data class MotionShape(
    val kind: ShapeKind,
    val x1: Float = 0f, val y1: Float = 0f,
    val x2: Float = 0f, val y2: Float = 0f,
    val follow: Follow = Follow.NONE,
    val width: Float = 1.4f,
    val mirror: Boolean = false,
)

data class MotionSpec(
    val id: String,
    val view: MotionView = MotionView.SIDE,
    val focus: Focus = Focus.ARM,
    /** SIDE: Hüftgelenk. FRONT: Beckenmitte. */
    val hip: Pt,
    val hipB: Pt? = null,
    /** Rumpfwinkel in Grad (0 = nach rechts, -90 = senkrecht nach oben). Nur SIDE. */
    val torso: Float = -90f,
    val torsoB: Float? = null,
    /** SIDE: absolute Handziele. FRONT: Hand relativ zur Schulter (rechte Bildseite). */
    val handA: Pt,
    val handB: Pt,
    val handMid: Pt? = null,
    /** SIDE: absolute Fußziele. FRONT: Fuß relativ zum Hüftgelenk. */
    val footA: Pt,
    val footB: Pt,
    val footMid: Pt? = null,
    /** SIDE: Fußziel der fernen Körperseite, falls sie still steht (einbeinige Übungen). */
    val farFoot: Pt? = null,
    val elbowDir: Int = 1,
    val kneeDir: Int = -1,
    /** FRONT: Ellbogen relativ zur Schulter, Knie relativ zum Hüftgelenk. */
    val elbowA: Pt? = null,
    val elbowB: Pt? = null,
    val kneeA: Pt? = null,
    val kneeB: Pt? = null,
    /** FRONT: Schulterbreite in Pose B relativ zu A (Rumpfrotation wirkt schmaler). */
    val shoulderScaleB: Float = 1f,
    /** Mitte des Gewichtsturms (nur bei Stapel-Geräten), null = kein Turm. */
    val stackX: Float? = 9f,
    val shapes: List<MotionShape> = emptyList(),
    /** Gewicht/Griff an der Hand; bei [Prop.BARBELL] an der Hüfte, falls [propAtHip]. */
    val prop: Prop = Prop.NONE,
    /** Umlenkrolle für Kabel/Band. */
    val cableAnchor: Pt? = null,
    val propAtHip: Boolean = false,
)

enum class DrawRole { SHADOW, FLOOR, MACHINE, MACHINE_MOVING, BODY_FAR, BODY, BODY_FOCUS }

sealed interface DrawItem {
    val role: DrawRole

    data class Seg(
        val x1: Float, val y1: Float, val x2: Float, val y2: Float, val width: Float,
        override val role: DrawRole,
    ) : DrawItem

    data class Dot(val x: Float, val y: Float, val r: Float, override val role: DrawRole) : DrawItem

    /** Flache Ellipse, z. B. der weiche Schatten unter der Figur. */
    data class Oval(val cx: Float, val cy: Float, val rx: Float, val ry: Float, override val role: DrawRole) : DrawItem
}

/** Berechnete Gelenke einer Pose (für Tests und zum Zeichnen). */
data class Pose(
    val hip: Pt, val shoulder: Pt, val head: Pt,
    val elbow: Pt, val hand: Pt, val knee: Pt, val ankle: Pt,
    val farKnee: Pt, val farAnkle: Pt,
    /** FRONT: halbe Schulterbreite. */
    val halfShoulder: Float = 0f,
    val halfHip: Float = 0f,
)

object MotionEngine {
    const val WIDTH = 100f
    const val HEIGHT = 75f
    const val UPPER_ARM = 11f
    const val FOREARM = 11f
    const val TORSO_LEN = 22f
    const val THIGH = 15f
    const val SHIN = 15f
    const val HEAD_R = 4.6f
    const val FOOT_LEN = 5f
    const val FLOOR_Y = 68f
    const val CENTER_X = 50f
    private const val HALF_SHOULDER = 8.5f
    private const val HALF_HIP = 4.5f

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun lerp(a: Pt, b: Pt, t: Float) = Pt(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

    /** Lineare Interpolation oder quadratische Bézierkurve über [mid]. */
    private fun path(a: Pt, b: Pt, mid: Pt?, t: Float): Pt {
        if (mid == null) return lerp(a, b, t)
        val u = 1f - t
        return Pt(u * u * a.x + 2 * u * t * mid.x + t * t * b.x, u * u * a.y + 2 * u * t * mid.y + t * t * b.y)
    }

    private fun rad(deg: Float) = deg * (PI.toFloat() / 180f)

    /** Zweigelenk-IK. Gibt das mittlere Gelenk und das tatsächlich erreichte Ende zurück. */
    fun ik(root: Pt, target: Pt, l1: Float, l2: Float, bend: Int): Pair<Pt, Pt> {
        val dx = target.x - root.x
        val dy = target.y - root.y
        val dist = hypot(dx, dy).coerceIn(abs(l1 - l2) + 0.5f, l1 + l2 - 0.01f)
        val base = atan2(dy, dx)
        val cosA = ((l1 * l1 + dist * dist - l2 * l2) / (2f * l1 * dist)).coerceIn(-1f, 1f)
        val theta = base + bend * acos(cosA)
        val joint = Pt(root.x + l1 * cos(theta), root.y + l1 * sin(theta))
        val end = Pt(root.x + dist * cos(base), root.y + dist * sin(base))
        return joint to end
    }

    fun pose(spec: MotionSpec, t: Float): Pose = when (spec.view) {
        MotionView.SIDE -> sidePose(spec, t)
        MotionView.FRONT -> frontPose(spec, t)
    }

    private fun sidePose(spec: MotionSpec, t: Float): Pose {
        val hip = lerp(spec.hip, spec.hipB ?: spec.hip, t)
        val deg = lerp(spec.torso, spec.torsoB ?: spec.torso, t)
        val ux = cos(rad(deg))
        val uy = sin(rad(deg))
        val shoulder = Pt(hip.x + TORSO_LEN * ux, hip.y + TORSO_LEN * uy)
        val head = Pt(shoulder.x + ux * 7.2f, shoulder.y + uy * 7.2f)
        val (elbow, hand) = ik(shoulder, path(spec.handA, spec.handB, spec.handMid, t), UPPER_ARM, FOREARM, spec.elbowDir)
        val (knee, ankle) = ik(hip, path(spec.footA, spec.footB, spec.footMid, t), THIGH, SHIN, spec.kneeDir)
        val (farKnee, farAnkle) = spec.farFoot?.let { ik(hip, it, THIGH, SHIN, spec.kneeDir) } ?: (knee to ankle)
        return Pose(hip, shoulder, head, elbow, hand, knee, ankle, farKnee, farAnkle)
    }

    private fun frontPose(spec: MotionSpec, t: Float): Pose {
        val hip = lerp(spec.hip, spec.hipB ?: spec.hip, t)
        val scale = lerp(1f, spec.shoulderScaleB, t)
        val half = HALF_SHOULDER * scale
        val shoulder = Pt(hip.x + half, hip.y - TORSO_LEN + 2f)
        val head = Pt(hip.x, hip.y - TORSO_LEN - 5.5f)
        val hipJoint = Pt(hip.x + HALF_HIP, hip.y)
        val elbow = shoulder + lerp(spec.elbowA ?: Pt(1f, 10f), spec.elbowB ?: spec.elbowA ?: Pt(1f, 10f), t)
        val hand = shoulder + path(spec.handA, spec.handB, spec.handMid, t)
        val knee = hipJoint + lerp(spec.kneeA ?: Pt(1f, 8f), spec.kneeB ?: spec.kneeA ?: Pt(1f, 8f), t)
        val ankle = hipJoint + path(spec.footA, spec.footB, spec.footMid, t)
        return Pose(hip, shoulder, head, elbow, hand, knee, ankle, knee, ankle, half, HALF_HIP)
    }

    private fun joint(p: Pose, f: Follow): Pt = when (f) {
        Follow.NONE -> Pt(0f, 0f)
        Follow.HAND -> p.hand
        Follow.FOOT -> p.ankle
        Follow.KNEE -> p.knee
        Follow.ELBOW -> p.elbow
        Follow.HIP -> p.hip
        Follow.SHOULDER -> p.shoulder
    }

    /**
     * Berechnet alle Zeichenelemente für Fortschritt [t] (0 = Pose A, 1 = Pose B).
     * [withStack]: Gewichtsturm zeichnen (Geräte mit Gewichtsstapel).
     */
    fun frame(spec: MotionSpec, t: Float, withStack: Boolean = true): List<DrawItem> {
        val p = t.coerceIn(0f, 1f)
        val pose = pose(spec, p)
        val poseA = pose(spec, 0f)
        val out = ArrayList<DrawItem>()
        out += DrawItem.Seg(3f, FLOOR_Y + 1.2f, 97f, FLOOR_Y + 1.2f, 1.0f, DrawRole.FLOOR)

        val sx = spec.stackX
        if (withStack && sx != null) stack(out, sx, p)

        for (s in spec.shapes) {
            drawShape(out, s, pose, poseA, mirrored = false)
            if (s.mirror && spec.view == MotionView.FRONT) drawShape(out, s, pose, poseA, mirrored = true)
        }
        drawCable(out, spec, pose)
        when (spec.view) {
            MotionView.SIDE -> drawSide(out, spec, pose)
            MotionView.FRONT -> drawFront(out, spec, pose)
        }
        drawProp(out, spec, pose)
        shadow(out)?.let { out.add(1, it) }
        return out
    }

    /** Bodenschatten unter der Figur: Breite folgt der Körperspanne, nur wenn die Figur nah am Boden ist. */
    private fun shadow(items: List<DrawItem>): DrawItem.Oval? {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in items) {
            if (i.role != DrawRole.BODY && i.role != DrawRole.BODY_FOCUS && i.role != DrawRole.BODY_FAR) continue
            when (i) {
                is DrawItem.Seg -> {
                    minX = minOf(minX, i.x1, i.x2); maxX = maxOf(maxX, i.x1, i.x2); maxY = maxOf(maxY, i.y1, i.y2)
                }
                is DrawItem.Dot -> {
                    minX = minOf(minX, i.x - i.r); maxX = maxOf(maxX, i.x + i.r); maxY = maxOf(maxY, i.y + i.r)
                }
                is DrawItem.Oval -> Unit
            }
        }
        if (minX > maxX || maxY < FLOOR_Y - 14f) return null
        val rx = ((maxX - minX) / 2f + 3f).coerceIn(6f, 30f)
        return DrawItem.Oval((minX + maxX) / 2f, FLOOR_Y + 1.2f, rx, 1.9f, DrawRole.SHADOW)
    }

    private fun stack(out: MutableList<DrawItem>, x: Float, p: Float) {
        val top = 12f
        out += DrawItem.Seg(x - 6f, top, x - 6f, FLOOR_Y, 1.2f, DrawRole.MACHINE)
        out += DrawItem.Seg(x + 6f, top, x + 6f, FLOOR_Y, 1.2f, DrawRole.MACHINE)
        out += DrawItem.Seg(x - 6.6f, top, x + 6.6f, top, 1.6f, DrawRole.MACHINE)
        for (i in 0 until 4) {
            val y = FLOOR_Y - 1.6f - i * 2.6f
            out += DrawItem.Seg(x - 4.6f, y, x + 4.6f, y, 2.0f, DrawRole.MACHINE)
        }
        val lift = 9f * p
        for (i in 0 until 3) {
            val y = FLOOR_Y - 1.6f - (4 + i) * 2.6f - lift
            out += DrawItem.Seg(x - 4.6f, y, x + 4.6f, y, 2.0f, DrawRole.MACHINE_MOVING)
        }
        out += DrawItem.Seg(x, top, x, FLOOR_Y - 1.6f - 6 * 2.6f - lift, 0.7f, DrawRole.MACHINE_MOVING)
    }

    private fun drawCable(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose) {
        if (spec.prop != Prop.CABLE && spec.prop != Prop.BAND) return
        val a = spec.cableAnchor ?: Pt(94f, pose.hand.y)
        val w = if (spec.prop == Prop.BAND) 0.9f else 0.8f
        out += DrawItem.Seg(a.x, a.y, pose.hand.x, pose.hand.y, w, DrawRole.MACHINE_MOVING)
        if (spec.view == MotionView.FRONT) {
            out += DrawItem.Seg(2 * pose.hip.x - a.x, a.y, 2 * pose.hip.x - pose.hand.x, pose.hand.y, w, DrawRole.MACHINE_MOVING)
        }
        if (spec.prop == Prop.CABLE) {
            out += DrawItem.Dot(a.x, a.y, 1.6f, DrawRole.MACHINE)
            if (spec.view == MotionView.FRONT) out += DrawItem.Dot(2 * pose.hip.x - a.x, a.y, 1.6f, DrawRole.MACHINE)
        }
    }

    private fun drawProp(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose) {
        val hands = if (spec.view == MotionView.FRONT) listOf(pose.hand, Pt(2 * pose.hip.x - pose.hand.x, pose.hand.y)) else listOf(pose.hand)
        when (spec.prop) {
            Prop.BARBELL, Prop.EZ_BAR -> {
                val r = if (spec.prop == Prop.BARBELL) 6.2f else 4.2f
                if (spec.view == MotionView.FRONT) {
                    val y = pose.hand.y
                    val l = 2 * pose.hip.x - pose.hand.x
                    out += DrawItem.Seg(minOf(l, pose.hand.x) - 12f, y, maxOf(l, pose.hand.x) + 12f, y, 1.3f, DrawRole.MACHINE_MOVING)
                    out += DrawItem.Seg(minOf(l, pose.hand.x) - 10f, y - r, minOf(l, pose.hand.x) - 10f, y + r, 2.4f, DrawRole.MACHINE_MOVING)
                    out += DrawItem.Seg(maxOf(l, pose.hand.x) + 10f, y - r, maxOf(l, pose.hand.x) + 10f, y + r, 2.4f, DrawRole.MACHINE_MOVING)
                } else {
                    val c = if (spec.propAtHip) Pt(pose.hip.x, pose.hip.y - r + 1f) else pose.hand
                    out += DrawItem.Dot(c.x, c.y, r, DrawRole.MACHINE_MOVING)
                    out += DrawItem.Dot(c.x, c.y, 1.0f, DrawRole.MACHINE)
                }
            }
            Prop.DUMBBELL -> for (h in hands) {
                out += DrawItem.Seg(h.x - 2.6f, h.y, h.x + 2.6f, h.y, 1.0f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x - 2.8f, h.y, 1.9f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x + 2.8f, h.y, 1.9f, DrawRole.MACHINE_MOVING)
            }
            Prop.KETTLEBELL -> for (h in hands) {
                out += DrawItem.Dot(h.x, h.y + 3.4f, 2.9f, DrawRole.MACHINE_MOVING)
            }
            Prop.CABLE -> for (h in hands) out += DrawItem.Dot(h.x, h.y, 1.3f, DrawRole.MACHINE_MOVING)
            Prop.BAND, Prop.NONE -> Unit
        }
    }

    private fun mx(x: Float, m: Boolean) = if (m) 2 * CENTER_X - x else x

    private fun drawShape(out: MutableList<DrawItem>, s: MotionShape, pose: Pose, poseA: Pose, mirrored: Boolean) {
        val moving = s.follow != Follow.NONE || s.kind == ShapeKind.LINK
        val role = if (moving) DrawRole.MACHINE_MOVING else DrawRole.MACHINE
        val j = joint(pose, s.follow)
        val jA = joint(poseA, s.follow)
        val dx = if (s.follow == Follow.NONE) 0f else j.x - jA.x
        val dy = if (s.follow == Follow.NONE) 0f else j.y - jA.y
        val m = mirrored
        when (s.kind) {
            ShapeKind.LINE -> out += DrawItem.Seg(mx(s.x1 + dx, m), s.y1 + dy, mx(s.x2 + dx, m), s.y2 + dy, s.width, role)
            ShapeKind.PAD -> out += DrawItem.Seg(mx(s.x1 + dx, m), s.y1 + dy, mx(s.x2 + dx, m), s.y2 + dy, s.width.coerceAtLeast(2.6f), role)
            ShapeKind.DOT -> out += DrawItem.Dot(mx(s.x1 + dx, m), s.y1 + dy, s.width, role)
            ShapeKind.LINK -> out += DrawItem.Seg(mx(s.x1, m), s.y1, mx(j.x + s.x2, m), j.y + s.y2, s.width, DrawRole.MACHINE_MOVING)
        }
    }

    private fun limbRole(spec: MotionSpec, focus: Focus, far: Boolean) = when {
        far -> DrawRole.BODY_FAR
        spec.focus == focus -> DrawRole.BODY_FOCUS
        else -> DrawRole.BODY
    }

    private fun drawSide(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        val off = 1.4f
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole, ox: Float = 0f) {
            out += DrawItem.Seg(a.x + ox, a.y, b.x + ox, b.y, w, role)
        }
        val legFar = limbRole(spec, Focus.LEG, true)
        val armFar = limbRole(spec, Focus.ARM, true)
        // ferne Körperseite
        seg(p.hip, p.farKnee, 3.4f, legFar, off)
        seg(p.farKnee, p.farAnkle, 3.2f, legFar, off)
        seg(p.farAnkle, Pt(p.farAnkle.x + FOOT_LEN, p.farAnkle.y), 2.8f, legFar, off)
        seg(p.shoulder, p.elbow, 2.9f, armFar, -off)
        seg(p.elbow, p.hand, 2.6f, armFar, -off)
        // Rumpf und Kopf
        seg(p.hip, p.shoulder, 6.0f, limbRole(spec, Focus.TORSO, false))
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        // nahe Seite
        val leg = limbRole(spec, Focus.LEG, false)
        val arm = limbRole(spec, Focus.ARM, false)
        seg(p.hip, p.knee, 3.8f, leg)
        seg(p.knee, p.ankle, 3.4f, leg)
        seg(p.ankle, Pt(p.ankle.x + FOOT_LEN, p.ankle.y), 3.0f, leg)
        seg(p.shoulder, p.elbow, 3.2f, arm)
        seg(p.elbow, p.hand, 2.9f, arm)
        out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
    }

    private fun drawFront(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        val leg = limbRole(spec, Focus.LEG, false)
        val arm = limbRole(spec, Focus.ARM, false)
        val torso = limbRole(spec, Focus.TORSO, false)
        val c = p.hip.x
        fun both(a: Pt, b: Pt, w: Float, role: DrawRole) {
            out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role)
            out += DrawItem.Seg(2 * c - a.x, a.y, 2 * c - b.x, b.y, w, role)
        }
        val hipJoint = Pt(c + p.halfHip, p.hip.y)
        // Beine
        both(hipJoint, p.knee, 3.8f, leg)
        both(p.knee, p.ankle, 3.4f, leg)
        // Rumpf als Trapez aus Linien
        out += DrawItem.Seg(c, p.hip.y, c, p.shoulder.y + 1f, 8.5f, torso)
        out += DrawItem.Seg(c - p.halfShoulder, p.shoulder.y, c + p.halfShoulder, p.shoulder.y, 3.6f, torso)
        out += DrawItem.Seg(c - p.halfHip - 1f, p.hip.y, c + p.halfHip + 1f, p.hip.y, 3.6f, torso)
        out += DrawItem.Seg(c, p.shoulder.y, c, p.head.y, 2.4f, DrawRole.BODY)
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        // Arme
        both(p.shoulder, p.elbow, 3.2f, arm)
        both(p.elbow, p.hand, 2.9f, arm)
        out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
        out += DrawItem.Dot(2 * c - p.hand.x, p.hand.y, 1.7f, arm)
    }

    /** Ping-Pong-Fortschritt mit weicher Beschleunigung: [phase] 0..1 ist ein voller Hin- und Rückweg. */
    /**
     * Verlauf über eine Wiederholung (Phase 0..1 → Pose 0..1) mit realistischem Tempo:
     * kurze Pause in der Ausgangsposition, kontrollierte Bewegung nach B, kurzes Halten (Spitzenkontraktion
     * bzw. Umkehrpunkt), etwas langsamere Rückbewegung. Die Übergänge sind kubisch weich (ease-in-out).
     */
    fun progress(phase: Float): Float {
        val x = phase - floor(phase)
        return when {
            x < HOLD_A -> 0f
            x < TO_B -> easeInOut((x - HOLD_A) / (TO_B - HOLD_A))
            x < HOLD_B -> 1f
            else -> 1f - easeInOut((x - HOLD_B) / (1f - HOLD_B))
        }
    }

    private const val HOLD_A = 0.08f
    private const val TO_B = 0.44f
    private const val HOLD_B = 0.54f

    fun easeInOut(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).let { it * it * it } / 2f
    }
}
