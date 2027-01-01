package de.gymtracker.core.machines

import de.gymtracker.core.model.Muscle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** Punkt im Raum: x nach rechts, y nach oben (Boden = 0), z zum Betrachter. */
internal data class P3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: P3) = P3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: P3) = P3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = P3(x * k, y * k, z * k)
    fun dot(o: P3) = x * o.x + y * o.y + z * o.z
    fun cross(o: P3) = P3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun len() = sqrt(dot(this))
    fun unit() = this * (1f / len().coerceAtLeast(0.001f))
}

/**
 * Haltung der räumlichen Figur. [spine]: Richtung Becken → Schultern, [hipR]/[shR]: Richtung zur rechten Körperseite am Becken
 * und an den Schultern; stehen sie verschieden, ist der Rumpf eingedreht. Vorn ist spine × shR. Hände und Füße sind Zielpunkte,
 * [elbowR] usw. die Richtung, in die das Gelenk zeigt. [curl]: so weit rundet sich der Rücken, [load]: Platz eines weitergereichten Gewichts.
 */
internal class Stance(
    val hip: P3, val spine: P3, val hipR: P3, val shR: P3,
    val handR: P3, val handL: P3, val footR: P3, val footL: P3,
    val elbowR: P3? = null, val elbowL: P3? = null, val kneeR: P3? = null, val kneeL: P3? = null,
    val curl: Float = 0f, val load: P3? = null,
) {
    fun points(): List<P3> {
        val u = spine.unit()
        val back = u.cross(shR.unit()) * -1f
        val knee = u.cross(hipR.unit()) + u * 0.2f
        return listOf(
            hip, u, hipR.unit(), shR.unit(), handR, handL, footR, footL,
            (elbowR ?: (back * 0.7f + shR.unit() * 0.6f - u * 0.5f)).unit(), (elbowL ?: (back * 0.7f - shR.unit() * 0.6f - u * 0.5f)).unit(),
            (kneeR ?: knee).unit(), (kneeL ?: knee).unit(), P3(curl, 0f, 0f), load ?: handR,
        )
    }
}

/** Gelenke der räumlichen Figur. */
internal class Body3(
    val hip: P3, val hipR: P3, val hipL: P3, val mid: P3, val chest: P3, val shR: P3, val shL: P3, val head: P3,
    val elbowR: P3, val elbowL: P3, val handR: P3, val handL: P3, val kneeR: P3, val kneeL: P3, val footR: P3, val footL: P3,
    val toeR: P3, val toeL: P3, val load: P3,
    /** Vorderseite an Becken und Brust. */
    val belly: P3, val front: P3, val up: P3,
) {
    val right get() = (shR - shL).unit()
    val hands get() = (handR + handL) * 0.5f
}

/** Gerät im Raum: Strecke oder Kugel. [bias] schiebt es beim Zeichnen nach vorn (+) oder hinten (-). */
internal class Solid(val a: P3, val b: P3?, val size: Float, val moves: Boolean = false, val bias: Float = 0f)

/** Welche Hand das Gewicht ([MotionSpec.prop]) hält; LOAD: die Hand, die gerade am [Stance.load] ist. */
internal enum class Hold { NONE, RIGHT, LEFT, EACH, BOTH, LOAD }

/**
 * Räumliche Figur für Bewegungen, die in der reinen Seiten- oder Vorderansicht nicht zu erkennen sind (Eindrehen, Seitlage).
 * [yaw]/[pitch]: Blick von der Seite und von oben in Grad, [at]: Bildpunkt des Ursprungs.
 * [loop]: Die Haltungen laufen im Kreis (abwechselnd links und rechts), [flow]: dabei ohne Pause an jeder Haltung.
 */
class Space internal constructor(
    internal val keys: List<Stance>,
    internal val yaw: Float = 0f,
    internal val pitch: Float = 0f,
    internal val at: Pt = Pt(50f, MotionEngine.FLOOR_Y),
    internal val scale: Float = 1f,
    val loop: Boolean = false,
    internal val flow: Boolean = false,
    internal val hold: Hold = Hold.NONE,
    /** Matte unter der Figur (halbe Länge, halbe Breite) statt der Bodenlinie. */
    internal val mat: Pt? = null,
    /** Die linke Körperseite liegt hinten und wird dunkler gezeichnet. */
    internal val dimLeft: Boolean = false,
    /** Zehen gestreckt statt Fuß im rechten Winkel. */
    internal val pointed: Boolean = false,
    /** Kopf und Schultern liegen fest auf (Bank), auch wenn sich der Rumpf hebt. */
    internal val headAt: P3? = null,
    internal val gear: (Body3) -> List<Solid> = { emptyList() },
) {
    internal val path: List<List<P3>> by lazy { keys.map { SpaceEngine.withLocalPoles(it.points()) } }
}

internal object SpaceEngine {
    private const val HALF_SHOULDER = 7.5f
    private const val HALF_HIP = 4.2f

    private fun rad(d: Float) = d * PI.toFloat() / 180f

    fun ik(root: P3, target: P3, pole: P3, l1: Float, l2: Float): Pair<P3, P3> {
        val v = target - root
        val n = v.unit()
        val d = v.len().coerceIn(2f, l1 + l2 - 0.05f)
        val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
        val side = (pole - n * pole.dot(n)).let { if (it.len() < 0.01f) n.cross(P3(0.3f, 0.5f, 0.8f)) else it }.unit()
        return (root + n * a + side * sqrt((l1 * l1 - a * a).coerceAtLeast(0f))) to (root + n * d)
    }

    private fun mix(a: List<P3>, b: List<P3>, k: Float) = a.indices.map { a[it] + (b[it] - a[it]) * k }

    /** Weiche Bahn durch vier Haltungen (Catmull-Rom). */
    private fun spline(a: List<P3>, b: List<P3>, c: List<P3>, d: List<P3>, u: Float) = b.indices.map { i ->
        b[i] + (c[i] - a[i] + (a[i] * 2f - b[i] * 5f + c[i] * 4f - d[i] + (b[i] * 3f - c[i] * 3f + d[i] - a[i]) * u) * u) * (0.5f * u)
    }

    /** Achsen des Rumpfs: rechts, vorn, oben. */
    private fun axes(u: P3, right: P3): List<P3> { val r = (right - u * right.dot(u)).unit(); return listOf(r, u.cross(r), u) }

    /**
     * Ersetzt die Richtungen von Ellbogen und Knien durch ihren Anteil quer zu Arm und Bein, ausgedrückt in den Achsen von Schultern und
     * Becken. So drehen sie zwischen zwei Haltungen mit dem Rumpf mit, und kein Gelenk klappt unterwegs um.
     */
    fun withLocalPoles(p: List<P3>): List<P3> {
        val u = p[1]; val curl = p[12].x
        val chest = p[0] + u * sqrt((MotionEngine.TORSO_LEN * MotionEngine.TORSO_LEN - 4f * curl * curl).coerceAtLeast(1f))
        val top = axes(u, p[3]); val low = axes(u, p[2])
        fun local(root: P3, target: P3, pole: P3, a: List<P3>): P3 {
            val n = (target - root).unit()
            val side = (pole - n * pole.dot(n)).let { if (it.len() < 0.01f) pole else it.unit() }
            return P3(side.dot(a[0]), side.dot(a[1]), side.dot(a[2]))
        }
        val s = top[0] * HALF_SHOULDER; val h = p[2] * HALF_HIP
        return p.toMutableList().also {
            it[8] = local(chest + s, p[4], p[8], top); it[9] = local(chest - s, p[5], p[9], top)
            it[10] = local(p[0] + h, p[6], p[10], low); it[11] = local(p[0] - h, p[7], p[11], low)
        }
    }

    fun body(space: Space, t: Float): Body3 {
        val k = space.path
        val n = k.size
        val s = if (space.loop) {
            val x = (t - floor(t)) * n
            val i = x.toInt().coerceAtMost(n - 1)
            if (space.flow) spline(k[(i + n - 1) % n], k[i], k[(i + 1) % n], k[(i + 2) % n], x - i)
            else mix(k[i], k[(i + 1) % n], MotionEngine.easeInOut(((x - i) / 0.85f).coerceAtMost(1f)))
        } else {
            val x = t.coerceIn(0f, 1f) * (n - 1)
            val i = x.toInt().coerceAtMost(n - 2)
            spline(k[(i - 1).coerceAtLeast(0)], k[i], k[i + 1], k[(i + 2).coerceAtMost(n - 1)], x - i)
        }
        val u = s[1].unit()
        val hip = if (space.headAt == null) s[0] else k[0][0] + (k[0][1] - u) * MotionEngine.TORSO_LEN
        fun across(v: P3) = (v - u * v.dot(u)).unit()
        val rHip = s[2].unit()
        val rSh = across(s[3])
        val front = u.cross(rSh)
        val belly = u.cross(across(rHip))
        val curl = s[12].x
        val mid = hip + u * (MotionEngine.TORSO_LEN / 2f) - (belly + front).unit() * curl
        // Mit rundem Rücken rücken Schultern und Becken zusammen.
        val chest = hip + u * sqrt((MotionEngine.TORSO_LEN * MotionEngine.TORSO_LEN - 4f * curl * curl).coerceAtLeast(1f))
        val neck = (chest - mid).unit()
        val hr = hip + rHip * HALF_HIP; val hl = hip - rHip * HALF_HIP
        val sr = chest + rSh * HALF_SHOULDER; val sl = chest - rSh * HALF_SHOULDER
        fun world(p: P3, a: List<P3>) = a[0] * p.x + a[1] * p.y + a[2] * p.z
        val top = axes(u, s[3]); val low = axes(u, s[2])
        val kneeR = world(s[10], low); val kneeL = world(s[11], low)
        val (er, handR) = ik(sr, s[4], world(s[8], top), MotionEngine.UPPER_ARM, MotionEngine.FOREARM)
        val (el, handL) = ik(sl, s[5], world(s[9], top), MotionEngine.UPPER_ARM, MotionEngine.FOREARM)
        val (kr, fr) = ik(hr, s[6], kneeR, MotionEngine.THIGH, MotionEngine.SHIN)
        val (kl, fl) = ik(hl, s[7], kneeL, MotionEngine.THIGH, MotionEngine.SHIN)
        fun toe(hipJoint: P3, knee: P3, foot: P3, pole: P3): P3 {
            val shin = (foot - knee).unit()
            if (space.pointed) return foot + shin * MotionEngine.FOOT_LEN
            val fwd = (pole - shin * pole.dot(shin)).let { if (it.len() < 0.05f) belly else it }.unit()
            return (foot + fwd * MotionEngine.FOOT_LEN).let { P3(it.x, it.y.coerceAtLeast(minOf(foot.y, 1.2f)), it.z) }
        }
        return Body3(
            hip, hr, hl, mid, chest, sr, sl, space.headAt ?: (chest + neck * 7.2f + front * (curl * 0.25f)), er, el, handR, handL, kr, kl, fr, fl,
            toe(hr, kr, fr, kneeR), toe(hl, kl, fl, kneeL), s[13], belly, front, u,
        )
    }

    private class Eye(val space: Space) {
        private val cy = cos(rad(space.yaw)); private val sy = sin(rad(space.yaw))
        private val cp = cos(rad(space.pitch)); private val sp = sin(rad(space.pitch))
        fun depth(p: P3) = (p.z * cy - p.x * sy) * cp + p.y * sp
        fun see(p: P3) = Pt(space.at.x + (p.x * cy + p.z * sy) * space.scale, space.at.y - (p.y * cp - (p.z * cy - p.x * sy) * sp) * space.scale)
    }

    /** Pose für Werkzeuge, die mit den Gelenken im Bild rechnen; die ferne Seite ist wie in der Vorderansicht gespiegelt. */
    fun pose(space: Space, t: Float): Pose {
        val b = body(space, t)
        val eye = Eye(space)
        val hip = eye.see(b.hip)
        fun far(p: P3) = eye.see(p).let { Pt(2 * hip.x - it.x, it.y) }
        return Pose(
            hip = hip, shoulder = eye.see(b.shR), head = eye.see(b.head), elbow = eye.see(b.elbowR), hand = eye.see(b.handR), knee = eye.see(b.kneeR), ankle = eye.see(b.footR),
            farKnee = far(b.kneeL), farAnkle = far(b.footL), halfShoulder = HALF_SHOULDER, halfHip = HALF_HIP,
            farElbow = far(b.elbowL), farHand = far(b.handL), farShoulder = far(b.shL),
        )
    }

    fun draw(out: MutableList<DrawItem>, spec: MotionSpec, t: Float) {
        val space = spec.space!!
        val b = body(space, t)
        val eye = Eye(space)
        val k = space.scale
        val items = ArrayList<Pair<Float, List<DrawItem>>>()
        fun seg(p: P3, q: P3, w: Float, role: DrawRole): DrawItem { val a = eye.see(p); val c = eye.see(q); return DrawItem.Seg(a.x, a.y, c.x, c.y, w * k, role) }
        fun dot(p: P3, r: Float, role: DrawRole): DrawItem { val a = eye.see(p); return DrawItem.Dot(a.x, a.y, r * k, role) }
        fun add(depth: Float, vararg d: DrawItem) { items += depth to d.toList() }
        fun lit(vararg m: Muscle) = m.any { it in spec.muscles }
        val body = DrawRole.BODY
        val hot = DrawRole.BODY_FOCUS

        space.mat?.let { m ->
            val c = listOf(P3(-m.x, 0f, -m.y), P3(m.x, 0f, -m.y), P3(m.x, 0f, m.y), P3(-m.x, 0f, m.y))
            for (i in c.indices) out += seg(c[i], c[(i + 1) % 4], 1f, DrawRole.FLOOR)
        }
        for (s in space.gear(b)) {
            val role = if (s.moves) DrawRole.MACHINE_MOVING else DrawRole.MACHINE
            add(eye.depth(s.b?.let { (s.a + it) * 0.5f } ?: s.a) + s.bias, s.b?.let { seg(s.a, it, s.size, role) } ?: dot(s.a, s.size, role))
        }
        // Rumpf: zwei Seiten und die Mitte, damit er beim Eindrehen schmaler wird.
        val waist = (b.hipR - b.hipL + b.shR - b.shL).unit() * 3.4f
        val torso = (eye.depth(b.hip) + eye.depth(b.chest)) / 2f
        val front = (b.belly + b.front).unit()
        val seen = eye.depth(front) - eye.depth(P3(0f, 0f, 0f))
        fun along(v: Float) = if (v < 0.5f) b.hip + (b.mid - b.hip) * (v * 2f) else b.mid + (b.chest - b.mid) * (v * 2f - 1f)
        val patches = buildList {
            val s = (b.shR - b.shL).unit()
            if (lit(Muscle.ABS)) add(seg(along(0.14f) + front * 1.6f, along(0.5f) + front * 1.6f, 5.6f, hot) to true)
            if (lit(Muscle.CHEST)) add(seg(along(0.86f) + front * 1.4f - s * 4f, along(0.86f) + front * 1.4f + s * 4f, 4.4f, hot) to true)
            if (lit(Muscle.LOWER_BACK)) add(seg(along(0.1f) - front * 1.6f, along(0.36f) - front * 1.6f, 5.4f, hot) to false)
            if (lit(Muscle.LATS, Muscle.UPPER_BACK, Muscle.TRAPS)) add(seg(along(0.6f) - front * 1.4f, along(0.92f) - front * 1.4f, 6f, hot) to false)
            if (lit(Muscle.GLUTES)) add(seg(b.hipR - front * 1.8f, b.hipL - front * 1.8f, 5f, hot) to false)
        }
        val trunk = listOf(
            seg(b.hipR, b.mid + waist, 4.4f, body), seg(b.mid + waist, b.shR, 4.4f, body), seg(b.hipL, b.mid - waist, 4.4f, body), seg(b.mid - waist, b.shL, 4.4f, body),
            seg(b.hip, b.mid, 7f, body), seg(b.mid, b.chest, 7f, body), seg(b.hipR, b.hipL, 4.6f, body), seg(b.shR, b.shL, 4.2f, body),
        )
        // Was auf der abgewandten Seite liegt, verdeckt der Rumpf; von der Kante gesehen bleibt es halb sichtbar.
        fun facing(f: Boolean) = if (f) seen > -0.35f else seen < 0.35f
        add(torso, *(patches.filter { !facing(it.second) }.map { it.first } + trunk + patches.filter { facing(it.second) }.map { it.first }).toTypedArray())
        add(eye.depth(b.head), seg(b.chest, b.head, 2.6f, if (lit(Muscle.NECK)) hot else body), dot(b.head, MotionEngine.HEAD_R, body))
        fun arm(s: P3, e: P3, h: P3, far: Boolean) {
            val role = if (far) DrawRole.BODY_FAR else body
            add((eye.depth(s) + eye.depth(e)) / 2f, seg(s, e, 3.2f, if (lit(Muscle.BICEPS, Muscle.TRICEPS)) hot else role), *(if (lit(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS)) arrayOf(dot(s, 3.4f, hot)) else emptyArray()))
            add((eye.depth(e) + eye.depth(h)) / 2f + 0.5f, seg(e, h, 2.9f, if (lit(Muscle.FOREARMS)) hot else role), dot(h, 1.8f, role))
        }
        fun leg(h: P3, n: P3, a: P3, toe: P3, far: Boolean) {
            val role = if (far) DrawRole.BODY_FAR else body
            add((eye.depth(h) + eye.depth(n)) / 2f, seg(h, n, 3.8f, if (lit(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.ABDUCTORS)) hot else role))
            add((eye.depth(n) + eye.depth(a)) / 2f, seg(n, a, 3.4f, if (lit(Muscle.CALVES)) hot else role), seg(a, toe, 3f, role))
        }
        arm(b.shR, b.elbowR, b.handR, false); arm(b.shL, b.elbowL, b.handL, space.dimLeft)
        leg(b.hipR, b.kneeR, b.footR, b.toeR, false); leg(b.hipL, b.kneeL, b.footL, b.toeL, space.dimLeft)
        val held = when (space.hold) {
            Hold.NONE -> emptyList()
            Hold.RIGHT -> listOf(b.handR)
            Hold.LEFT -> listOf(b.handL)
            Hold.EACH -> listOf(b.handR, b.handL)
            Hold.BOTH -> listOf(b.hands)
            Hold.LOAD -> listOf(if ((b.handR - b.load).len() <= (b.handL - b.load).len()) b.handR else b.handL)
        }
        for (h in held) add(eye.depth(h) + 2f, *weight(spec.prop, h, b.right, ::seg, ::dot).toTypedArray())
        items.sortBy { it.first }
        for ((_, d) in items) out += d
    }

    private fun weight(prop: Prop, h: P3, axis: P3, seg: (P3, P3, Float, DrawRole) -> DrawItem, dot: (P3, Float, DrawRole) -> DrawItem): List<DrawItem> {
        val m = DrawRole.MACHINE_MOVING
        fun down(y: Float) = h + P3(0f, -y, 0f)
        return when (prop) {
            Prop.DUMBBELL -> listOf(seg(h - axis * 3.4f, h + axis * 3.4f, 1.3f, m), dot(h - axis * 3.6f, 2.4f, m), dot(h + axis * 3.6f, 2.4f, m))
            Prop.KETTLEBELL -> listOf(seg(h - axis * 1.9f, h + axis * 1.9f, 1.3f, m), seg(h - axis * 1.9f, down(3f) - axis * 2.6f, 1.3f, m), seg(h + axis * 1.9f, down(3f) + axis * 2.6f, 1.3f, m), dot(down(5.2f), 3.9f, m))
            Prop.PLATE -> listOf(dot(h, 5.6f, m), dot(h, 1.4f, DrawRole.MACHINE))
            Prop.BALL -> listOf(dot(h, 5.2f, m))
            else -> emptyList()
        }
    }
}
