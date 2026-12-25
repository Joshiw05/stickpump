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
/** HAND_Y: folgt nur der senkrechten Bewegung der Hand (Schlitten auf einer Führungsschiene). */
enum class Follow { NONE, HAND, FOOT, KNEE, ELBOW, HIP, SHOULDER, HAND_Y }
enum class ShapeKind { LINE, PAD, DOT, LINK }

/** Gerät in der Hand (freie Gewichte, Kabel, Band). */
enum class Prop { NONE, BARBELL, EZ_BAR, DUMBBELL, KETTLEBELL, CABLE, BAND, PLATE }

/**
 * Ausführungsvariante der arbeitenden Gliedmaßen:
 * - [BOTH]: beidseitig, die ferne Seite bewegt sich mit (Standard).
 * - [SINGLE]: nur die nahe Seite arbeitet, die ferne bleibt in Ruhe (Hand am Oberschenkel, auf der Bank, Bein angehoben).
 * - [ALTERNATING]: die ferne Seite arbeitet um eine halbe Wiederholung versetzt (abwechselnd).
 */
enum class LimbMode { BOTH, SINGLE, ALTERNATING }

/** Welche Gliedmaßen eine [LimbMode]-Variante betrifft. */
enum class Limb { ARM, LEG }

/** Bank (oder Kasten), die eine Übung zusätzlich zum Gewicht braucht. Maschinen bringen ihre Polster selbst mit. */
enum class BenchType { NONE, FLAT, INCLINE, DECLINE, SEATED, PREACHER, BOX }

/**
 * Schaukelbewegung des Sitzschlittens (Hoist ROC-IT): Sitz, Polster ([MotionShape.rocks]) und Körper
 * drehen sich während der Wiederholung um [pivot]. Winkel in Grad, positiv = nach hinten (zurücklehnen),
 * negativ = nach vorn. Griffe/Hebel behalten ihre eigene Bahn, außer [hands] (Griffe sitzen am Schlitten).
 * [feet]: Füße stehen auf dem Schlitten und schaukeln mit.
 */
data class Rock(
    val pivot: Pt,
    val startDeg: Float,
    val endDeg: Float,
    val feet: Boolean = true,
    val hands: Boolean = false,
)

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
    /** Teil des schaukelnden Schlittens (siehe [Rock]). */
    val rocks: Boolean = false,
    /** LINK als Kette zeichnen (kurze Glieder statt durchgehender Linie). */
    val chain: Boolean = false,
    /** Wird vor dem Körper gezeichnet (Gürtel, Riemen), sonst dahinter. */
    val front: Boolean = false,
)

data class MotionSpec(
    val id: String,
    val view: MotionView = MotionView.SIDE,
    val focus: Focus = Focus.ARM,
    /** SIDE: Hüftgelenk. FRONT: Beckenmitte. */
    val hip: Pt,
    val hipB: Pt? = null,
    /** Optionaler Kontrollpunkt: Hüfte auf einer Bogenbahn (z. B. Glute-Ham-Raise um das Knie). */
    val hipMid: Pt? = null,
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
    /** SIDE: Fußballen bleibt an diesem Punkt (Wadenheben): der nahe Fuß reicht vom Knöchel bis dorthin, nur die Ferse hebt sich. */
    val toeAnchor: Pt? = null,
    /** SIDE: Zielpunkt der fernen Seite in Pose B (und Kontrollpunkt), wenn auch das freie Bein mitwandert (Dragon Flag, ein Bein gestreckt). */
    val farFootB: Pt? = null,
    val farFootMid: Pt? = null,
    /** SIDE: Kopfmitte relativ zur Schulter, wenn der Kopf nicht in der Verlängerung des Rumpfes liegt (Kopf ruht auf der Bank). */
    val headOffset: Pt? = null,
    /** SIDE: Figur liegt auf der Seite, Blick von vorn auf Brust und Gesicht: Vorderansicht der Figur, in der Bildebene gedreht (Rumpfheben an der 45°-Bank). */
    val sideLying: Boolean = false,
    /** SIDE: Füße zeigen in Verlängerung des Schienbeins (gestreckte Zehen) statt waagerecht. */
    val footAlongShin: Boolean = false,
    /** Ohne Wirkung: die Beugerichtung ist anatomisch festgelegt (siehe [MotionEngine.pose]). */
    val elbowDir: Int = 1,
    /** Ohne Wirkung: die Beugerichtung ist anatomisch festgelegt (siehe [MotionEngine.pose]). */
    val kneeDir: Int = -1,
    /**
     * Ellbogen weit seitlich angehoben (Upright Row, Face Pull): in der Seitenansicht erscheint der Ellbogen
     * dann vor/über dem Unterarm, die Beugerichtung der Projektion kehrt sich um. Nur SIDE.
     */
    val elbowOut: Boolean = false,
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
    /** Schaukelnder Sitzschlitten (nur Hoist ROC-IT). */
    val rock: Rock? = null,
    val limbMode: LimbMode = LimbMode.BOTH,
    /** Betroffene Gliedmaßen von [limbMode]; null = die arbeitenden (siehe [workingLimb]). */
    val modeLimb: Limb? = null,
    /** SINGLE: Ruheposition der fernen Hand (SIDE absolut, FRONT relativ zur Schulter); null = am Oberschenkel bzw. Pose A. */
    val restHand: Pt? = null,
    /** SINGLE: Ruheposition des fernen Fußes (SIDE absolut); null = automatisch. */
    val restFoot: Pt? = null,
    /** Zusätzlich nötige Bank bzw. Kasten. */
    val bench: BenchType = BenchType.NONE,
    /** Bodenhöhe; tiefer als [MotionEngine.FLOOR_Y] nur, wenn die Figur sonst oben nicht ins Bild passt (Überkopf im Stand). */
    val floorY: Float = MotionEngine.FLOOR_Y,
    /** FRONT: Figur liegt auf dem Rücken, Blick vom Fußende (z. B. Flys auf der Bank). [hip] ist dann die Brustmitte. */
    val lying: Boolean = false,
    /** SIDE: Die Schulter hebt sich bis Pose B um so viele Einheiten (Shrug); der Kopf bleibt, wo er ist. */
    val shoulderRise: Float = 0f,
    /** SIDE: Der Ellbogen bleibt an seinem Platz von Pose A, nur der Unterarm bewegt sich (Bizeps-Curls: Oberarm steht still). */
    val pinElbow: Boolean = false,
    /** FRONT: zweiter, gespiegelter Turm mit Gewichtsstapel (Kabelzug mit beiden Armen). */
    val twinStack: Boolean = false,
    /** Maschinenseil: Kabelende am Turm; von dort läuft das Seil senkrecht zu den beweglichen Gewichten, damit das Kabel am Stapel hängt. */
    val stackRope: Pt? = null,
) {
    private val handsMove get() = handA != handB || handMid != null
    private val feetMove get() = footA != footB || footMid != null

    /** Die arbeitenden Gliedmaßen (bewegen sich gegenüber dem Rumpf). */
    val workingLimb: Limb
        get() = when (focus) {
            Focus.LEG -> Limb.LEG
            Focus.ARM -> Limb.ARM
            Focus.TORSO -> if (feetMove && !handsMove) Limb.LEG else Limb.ARM
        }

    /** Gliedmaßen, auf die [limbMode] wirkt. */
    val limbForMode: Limb get() = modeLimb ?: workingLimb
}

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
    /** Ferner Arm. FRONT: noch ungespiegelt (rechte Bildseite), gezeichnet wird er gespiegelt. */
    val farElbow: Pt = elbow,
    val farHand: Pt = hand,
    /** Seitlich liegend: untere Schulter (die obere ist [shoulder]). */
    val farShoulder: Pt = shoulder,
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

    /**
     * Beugerichtung der Zweigelenk-IK in der Seitenansicht. Der Ellbogen beugt nur so, dass der Unterarm zur
     * Vorderseite des Oberarms klappt, das Knie nur so, dass die Wade zur Rückseite des Oberschenkels klappt.
     * Das gilt unabhängig von der Körperlage (Drehung des ganzen Körpers ändert die Beugerichtung nicht),
     * deshalb sind [MotionSpec.elbowDir] und [MotionSpec.kneeDir] hier ohne Wirkung (Überstreckung ausgeschlossen).
     */
    private const val ELBOW_BEND = 1
    private const val KNEE_BEND = -1

    fun pose(spec: MotionSpec, t: Float): Pose = when (spec.view) {
        MotionView.SIDE -> sidePose(spec, t)
        MotionView.FRONT -> frontPose(spec, t)
    }

    /** Drehung um [c] im Bildschirm-Koordinatensystem (y nach unten, positiv = im Uhrzeigersinn). */
    fun rotate(p: Pt, c: Pt, deg: Float): Pt {
        if (deg == 0f) return p
        val r = rad(deg)
        val dx = p.x - c.x
        val dy = p.y - c.y
        return Pt(c.x + dx * cos(r) - dy * sin(r), c.y + dx * sin(r) + dy * cos(r))
    }

    /** Schaukelwinkel bei [t] in Bildschirmgrad. Zurücklehnen (positiv in [Rock]) dreht gegen den Uhrzeigersinn. */
    fun rockAngle(spec: MotionSpec, t: Float): Float = spec.rock?.let { -lerp(it.startDeg, it.endDeg, t) } ?: 0f

    private fun rk0(spec: MotionSpec, p: Pt): Pt = spec.rock?.let { rotate(p, it.pivot, rockAngle(spec, 0f)) } ?: p

    private fun sidePose(spec: MotionSpec, t: Float): Pose {
        val rock = spec.rock
        val eb = if (spec.elbowOut) -ELBOW_BEND else ELBOW_BEND
        val a = rockAngle(spec, t)
        fun rk(p: Pt) = if (rock == null) p else rotate(p, rock.pivot, a)
        fun handAt(u: Float) = path(spec.handA, spec.handB, spec.handMid, u).let { if (rock?.hands == true) rk(it) else it }
        fun footAt(u: Float) = path(spec.footA, spec.footB, spec.footMid, u).let { if (rock?.feet == true) rk(it) else it }
        val hip = rk(path(spec.hip, spec.hipB ?: spec.hip, spec.hipMid, t))
        val deg = lerp(spec.torso, spec.torsoB ?: spec.torso, t) + a
        val ux = cos(rad(deg))
        val uy = sin(rad(deg))
        val shoulderBase = Pt(hip.x + TORSO_LEN * ux, hip.y + TORSO_LEN * uy)
        val headLine = Pt(shoulderBase.x + ux * 7.2f, shoulderBase.y + uy * 7.2f)
        val shoulder = Pt(shoulderBase.x, shoulderBase.y - spec.shoulderRise * t)
        val head = spec.headOffset?.let { Pt(shoulder.x + it.x, shoulder.y + it.y) } ?: headLine
        // Fester Ellbogen: Position in Pose A relativ zur Schulter, der Unterarm dreht um ihn.
        val pinOffset: Pt? = if (spec.pinElbow) {
            val deg0 = lerp(spec.torso, spec.torsoB ?: spec.torso, 0f) + rockAngle(spec, 0f)
            val hip0 = rk0(spec, path(spec.hip, spec.hipB ?: spec.hip, spec.hipMid, 0f))
            val s0 = Pt(hip0.x + TORSO_LEN * cos(rad(deg0)), hip0.y + TORSO_LEN * sin(rad(deg0)) - 0f)
            val e0 = ik(s0, handAt(0f), UPPER_ARM, FOREARM, eb).first
            Pt(e0.x - s0.x, e0.y - s0.y)
        } else null
        fun pinned(target: Pt): Pair<Pt, Pt> {
            val e = Pt(shoulder.x + pinOffset!!.x, shoulder.y + pinOffset.y)
            val dx = target.x - e.x
            val dy = target.y - e.y
            val d = hypot(dx, dy).coerceAtLeast(0.01f)
            return e to Pt(e.x + dx / d * FOREARM, e.y + dy / d * FOREARM)
        }
        val shN = shoulder
        val shF = shoulder
        fun arm(target: Pt) = if (pinOffset != null) pinned(target) else ik(shN, target, UPPER_ARM, FOREARM, eb)
        val (elbow, hand) = arm(handAt(t))
        val (knee, ankle) = ik(hip, footAt(t), THIGH, SHIN, KNEE_BEND)

        val limb = spec.limbForMode
        val legMode = if (limb == Limb.LEG) spec.limbMode else LimbMode.BOTH
        val armMode = if (limb == Limb.ARM) spec.limbMode else LimbMode.BOTH
        val feetMove = spec.footA != spec.footB || spec.footMid != null
        val farFootTarget: Pt? = when (legMode) {
            LimbMode.BOTH -> spec.farFoot?.let {
                val f = if (spec.farFootB != null) path(it, spec.farFootB, spec.farFootMid, t) else it
                if (rock?.feet == true) rk(f) else f
            }
            LimbMode.ALTERNATING -> if (feetMove && spec.farFoot == null) footAt(1f - t) else spec.farFoot
            LimbMode.SINGLE -> spec.restFoot ?: spec.farFoot ?: restFoot(spec, hip, ux, uy, feetMove)
        }
        val (farKnee, farAnkle) = farFootTarget?.let { ik(hip, it, THIGH, SHIN, KNEE_BEND) } ?: (knee to ankle)
        val (farElbow, farHand) = when (armMode) {
            LimbMode.BOTH -> elbow to hand
            LimbMode.ALTERNATING -> arm(handAt(1f - t))
            LimbMode.SINGLE -> {
                // Ruhende Hand: vorgegeben (z. B. auf der Bank) oder locker auf dem Oberschenkel.
                val rest = spec.restHand?.let { if (rock?.hands == true) rk(it) else it }
                    ?: Pt((hip.x + farKnee.x) / 2f + 1f, (hip.y + farKnee.y) / 2f - 2.4f)
                ik(shoulder, rest, UPPER_ARM, FOREARM, eb)
            }
        }
        return Pose(hip, shN, head, elbow, hand, knee, ankle, farKnee, farAnkle, farElbow = farElbow, farHand = farHand, farShoulder = shF)
    }

    /** Ruheposition des freien Beins bei einbeinigen Übungen ohne eigene Vorgabe. */
    private fun restFoot(spec: MotionSpec, hip: Pt, ux: Float, uy: Float, feetMove: Boolean): Pt {
        val hipB = spec.hipB
        return when {
            // Maschine/Bewegung mit Fußweg: freies Bein bleibt in der Startposition.
            feetMove -> spec.footA
            // Sitzen/Liegen ohne Hüftweg: freies Bein bleibt, wo es ist.
            hipB == null && spec.hip.y > spec.floorY - 30f -> spec.footA
            // Kniebeuge: freies Bein nach vorn (Pistol).
            hipB != null && hipB.y > spec.hip.y + 6f -> Pt(hip.x + 24f, hip.y + 8f)
            // Hüftbeuge (einbeiniges Kreuzheben): freies Bein in Verlängerung des Rumpfes nach hinten.
            spec.torsoB != null && abs(spec.torsoB - spec.torso) > 30f -> Pt(hip.x - ux * 28f, minOf(hip.y - uy * 28f, spec.floorY - 1.5f))
            // Brücke/Hip Thrust: freies Bein gestreckt nach vorn oben.
            hipB != null && hipB.y < spec.hip.y - 4f -> Pt(hip.x + 27f, hip.y - 7f)
            // Stehen: freies Bein angewinkelt nach hinten, Fuß vom Boden.
            hip.y + 25f < spec.floorY - 1f -> Pt(hip.x - 7f, hip.y + 25f)
            // Liegestütz/Planke: freies Bein angehoben.
            else -> Pt(spec.footA.x - 2f, spec.footA.y - 7f)
        }
    }

    private fun frontPose(spec: MotionSpec, t: Float): Pose {
        val hip = lerp(spec.hip, spec.hipB ?: spec.hip, t)
        val scale = lerp(1f, spec.shoulderScaleB, t)
        val half = HALF_SHOULDER * scale
        // Schaukeln nach vorn/hinten liegt außerhalb der Bildebene: der Rumpf wirkt kürzer (Projektion).
        val tilt = spec.rock?.let { cos(rad(lerp(it.startDeg, it.endDeg, t))) } ?: 1f
        val shoulder: Pt
        val head: Pt
        val hipJoint: Pt
        if (spec.lying) {
            shoulder = Pt(hip.x + half, hip.y)
            head = Pt(hip.x, hip.y - 4.6f)
            hipJoint = Pt(hip.x + HALF_HIP, hip.y + LYING_HIP_DROP)
        } else {
            shoulder = Pt(hip.x + half, hip.y - (TORSO_LEN - 2f) * tilt)
            head = Pt(hip.x, hip.y - (TORSO_LEN + 5.5f) * tilt)
            hipJoint = Pt(hip.x + HALF_HIP, hip.y)
        }
        val defElbow = Pt(1f, 10f)
        val defKnee = Pt(1f, 8f)
        fun elbowAt(u: Float) = lerp(spec.elbowA ?: defElbow, spec.elbowB ?: spec.elbowA ?: defElbow, u)
        fun handAt(u: Float) = path(spec.handA, spec.handB, spec.handMid, u)
        fun kneeAt(u: Float) = lerp(spec.kneeA ?: defKnee, spec.kneeB ?: spec.kneeA ?: defKnee, u)
        fun footAt(u: Float) = path(spec.footA, spec.footB, spec.footMid, u)
        val elbow = shoulder + elbowAt(t)
        val hand = shoulder + handAt(t)
        val knee = hipJoint + kneeAt(t)
        val ankle = hipJoint + footAt(t)
        val limb = spec.limbForMode
        val armMode = if (limb == Limb.ARM) spec.limbMode else LimbMode.BOTH
        val legMode = if (limb == Limb.LEG) spec.limbMode else LimbMode.BOTH
        val (farElbow, farHand) = when (armMode) {
            LimbMode.BOTH -> elbow to hand
            LimbMode.ALTERNATING -> (shoulder + elbowAt(1f - t)) to (shoulder + handAt(1f - t))
            LimbMode.SINGLE -> spec.restHand?.let { r -> (shoulder + Pt(r.x * 0.5f + 1f, r.y * 0.5f)) to (shoulder + r) }
                ?: ((shoulder + elbowAt(0f)) to (shoulder + handAt(0f)))
        }
        val (farKnee, farAnkle) = when (legMode) {
            LimbMode.BOTH -> knee to ankle
            LimbMode.ALTERNATING -> (hipJoint + kneeAt(1f - t)) to (hipJoint + footAt(1f - t))
            LimbMode.SINGLE -> (hipJoint + kneeAt(0f)) to (hipJoint + footAt(0f))
        }
        return Pose(hip, shoulder, head, elbow, hand, knee, ankle, farKnee, farAnkle, half, HALF_HIP, farElbow, farHand)
    }

    private const val LYING_HIP_DROP = 2.5f

    private fun joint(p: Pose, f: Follow, far: Boolean = false): Pt = when (f) {
        Follow.NONE -> Pt(0f, 0f)
        Follow.HAND -> if (far) p.farHand else p.hand
        Follow.HAND_Y -> (if (far) p.farHand else p.hand).let { Pt(0f, it.y) }
        Follow.FOOT -> if (far) p.farAnkle else p.ankle
        Follow.KNEE -> if (far) p.farKnee else p.knee
        Follow.ELBOW -> if (far) p.farElbow else p.elbow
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
        out += DrawItem.Seg(3f, spec.floorY + 1.2f, 97f, spec.floorY + 1.2f, 1.0f, DrawRole.FLOOR)

        val sx = spec.stackX
        if (withStack && sx != null) {
            stack(out, sx, p)
            // Frontansicht am Kabelzug mit beiden Armen: zweiter Turm spiegelbildlich
            if (spec.twinStack && !singleArm(spec)) stack(out, 2 * spec.hip.x - sx, p)
        }

        val rockDeg = if (spec.view == MotionView.SIDE) rockAngle(spec, p) else 0f
        for (s in spec.shapes) {
            if (s.front) continue
            drawShape(out, s, pose, poseA, mirrored = false, rock = spec.rock?.pivot?.takeIf { s.rocks }, rockDeg = rockDeg)
            if (s.mirror && spec.view == MotionView.FRONT && !(singleArm(spec) && s.follow == Follow.HAND)) drawShape(out, s, pose, poseA, mirrored = true)
        }
        drawCable(out, spec, pose, p)
        val rope = spec.stackRope
        if (rope != null && sx != null) {
            val ix = if (rope.x < sx) sx - 2.8f else sx + 2.8f
            val topY = FLOOR_Y - 1.6f - 6 * 2.6f - 9f * p
            out += DrawItem.Seg(rope.x, rope.y, ix, rope.y, 0.8f, DrawRole.MACHINE_MOVING)
            out += DrawItem.Seg(ix, rope.y, ix, topY, 0.8f, DrawRole.MACHINE_MOVING)
        }
        when (spec.view) {
            MotionView.SIDE -> drawSide(out, spec, pose)
            MotionView.FRONT -> drawFront(out, spec, pose)
        }
        for (s in spec.shapes) if (s.front) drawShape(out, s, pose, poseA, mirrored = false, rock = spec.rock?.pivot?.takeIf { s.rocks }, rockDeg = rockDeg)
        drawProp(out, spec, pose)
        shadow(out, spec.floorY)?.let { out.add(1, it) }
        return out
    }

    /** Bodenschatten unter der Figur: Breite folgt der Körperspanne, nur wenn die Figur nah am Boden ist. */
    private fun shadow(items: List<DrawItem>, floor: Float): DrawItem.Oval? {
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
        if (minX > maxX || maxY < floor - 14f) return null
        val rx = ((maxX - minX) / 2f + 3f).coerceIn(6f, 30f)
        return DrawItem.Oval((minX + maxX) / 2f, floor + 1.2f, rx, 1.9f, DrawRole.SHADOW)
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

    private fun drawCable(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose, progress: Float) {
        if (spec.prop != Prop.CABLE && spec.prop != Prop.BAND) return
        // Feste Umlenkrolle: Kabel läuft immer vom selben Punkt am Turm zur Hand (bei Curls unten, sonst auf Starthöhe der Hand).
        val a0 = spec.cableAnchor ?: if (spec.pinElbow) Pt(92f, 62f) else Pt(94f, spec.handA.y)
        val sx = spec.stackX
        // Seitenansicht mit Turm: das Kabel läuft aus dem Turm (Gewichtsstapel hebt sich mit), sonst bleibt der Ankerpunkt fest.
        val a = if (spec.prop == Prop.CABLE && sx != null) Pt(if (sx > 50f) sx - 6.6f else sx + 6.6f, a0.y) else a0
        val w = if (spec.prop == Prop.BAND) 0.9f else 0.8f
        out += DrawItem.Seg(a.x, a.y, pose.hand.x, pose.hand.y, w, DrawRole.MACHINE_MOVING)
        if (spec.view == MotionView.FRONT && !singleArm(spec)) {
            out += DrawItem.Seg(2 * pose.hip.x - a.x, a.y, 2 * pose.hip.x - pose.farHand.x, pose.farHand.y, w, DrawRole.MACHINE_MOVING)
        } else if (spec.view == MotionView.SIDE && alternatingArms(spec)) {
            out += DrawItem.Seg(a.x, a.y, pose.farHand.x - 1.4f, pose.farHand.y, w, DrawRole.MACHINE_MOVING)
        }
        if (spec.prop == Prop.CABLE && sx != null) {
            // Seil von der Umlenkrolle am Turmfuß hoch zu den Gewichten (bewegen sich mit dem Zug)
            val wy = FLOOR_Y - 1.6f - 4 * 2.6f - 9f * progress
            fun rope(ax: Float, tx: Float) {
                out += DrawItem.Seg(ax, a.y, ax, wy, w, DrawRole.MACHINE_MOVING)
                out += DrawItem.Seg(ax, wy, tx, wy, w, DrawRole.MACHINE_MOVING)
            }
            rope(a.x, sx)
            if (spec.twinStack && !singleArm(spec)) rope(2 * spec.hip.x - a.x, 2 * spec.hip.x - sx)
        }
        if (spec.prop == Prop.CABLE) {
            out += DrawItem.Dot(a.x, a.y, 1.6f, DrawRole.MACHINE)
            if (spec.view == MotionView.FRONT && !singleArm(spec)) out += DrawItem.Dot(2 * pose.hip.x - a.x, a.y, 1.6f, DrawRole.MACHINE)
        }
    }

    private fun singleArm(spec: MotionSpec) = spec.limbMode == LimbMode.SINGLE && spec.limbForMode == Limb.ARM
    private fun alternatingArms(spec: MotionSpec) = spec.limbMode == LimbMode.ALTERNATING && spec.limbForMode == Limb.ARM

    private fun drawProp(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose) {
        // Seitlich liegend mit Kurzhantel: die Hantel wird an der unteren Hand gezeichnet (drawSideLying).
        if (spec.sideLying && spec.prop == Prop.DUMBBELL) return
        val hands = when {
            spec.view == MotionView.FRONT && singleArm(spec) -> listOf(pose.hand)
            spec.view == MotionView.FRONT -> listOf(pose.hand, Pt(2 * pose.hip.x - pose.farHand.x, pose.farHand.y))
            alternatingArms(spec) -> listOf(pose.hand, Pt(pose.farHand.x - 1.4f, pose.farHand.y))
            else -> listOf(pose.hand)
        }
        when (spec.prop) {
            Prop.BARBELL, Prop.EZ_BAR -> {
                val r = if (spec.prop == Prop.BARBELL) 6.2f else 4.2f
                if (spec.view == MotionView.FRONT && !singleArm(spec)) {
                    val y = pose.hand.y
                    val l = 2 * pose.hip.x - pose.hand.x
                    out += DrawItem.Seg(minOf(l, pose.hand.x) - 12f, y, maxOf(l, pose.hand.x) + 12f, y, 1.3f, DrawRole.MACHINE_MOVING)
                    out += DrawItem.Seg(minOf(l, pose.hand.x) - 10f, y - r, minOf(l, pose.hand.x) - 10f, y + r, 2.4f, DrawRole.MACHINE_MOVING)
                    out += DrawItem.Seg(maxOf(l, pose.hand.x) + 10f, y - r, maxOf(l, pose.hand.x) + 10f, y + r, 2.4f, DrawRole.MACHINE_MOVING)
                } else {
                    val cs = if (spec.propAtHip) listOf(Pt(pose.hip.x, pose.hip.y - r + 1f)) else hands
                    for (c in cs) {
                        out += DrawItem.Dot(c.x, c.y, r, DrawRole.MACHINE_MOVING)
                        out += DrawItem.Dot(c.x, c.y, 1.0f, DrawRole.MACHINE)
                    }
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
            // Hantelscheibe als Ring um die Hand (Brust), damit der Körper dahinter sichtbar bleibt.
            Prop.PLATE -> {
                val c = pose.hand
                val r = 6.4f
                val k = 18
                for (i in 0 until k) {
                    val a0 = 2f * PI.toFloat() * i / k
                    val a1 = 2f * PI.toFloat() * (i + 1) / k
                    out += DrawItem.Seg(c.x + r * cos(a0), c.y + r * sin(a0), c.x + r * cos(a1), c.y + r * sin(a1), 1.6f, DrawRole.MACHINE_MOVING)
                }
                out += DrawItem.Dot(c.x, c.y, 1.0f, DrawRole.MACHINE_MOVING)
            }
            Prop.BAND, Prop.NONE -> Unit
        }
    }

    private fun mx(x: Float, m: Boolean) = if (m) 2 * CENTER_X - x else x

    private fun drawShape(
        out: MutableList<DrawItem>, s: MotionShape, pose: Pose, poseA: Pose, mirrored: Boolean,
        rock: Pt? = null, rockDeg: Float = 0f,
    ) {
        val moving = s.follow != Follow.NONE || s.kind == ShapeKind.LINK || (rock != null && rockDeg != 0f)
        val role = if (moving) DrawRole.MACHINE_MOVING else DrawRole.MACHINE
        val j = joint(pose, s.follow, far = mirrored)
        // Bezug ist immer Pose A der nahen Seite: so sind die Teile gezeichnet (gespiegelt für die ferne Seite).
        val jA = joint(poseA, s.follow)
        val dx = if (s.follow == Follow.NONE) 0f else j.x - jA.x
        val dy = if (s.follow == Follow.NONE) 0f else j.y - jA.y
        val m = mirrored
        // Schlittenteile schaukeln um den Drehpunkt mit.
        val a = Pt(s.x1 + dx, s.y1 + dy).let { if (rock != null) rotate(it, rock, rockDeg) else it }
        val b = Pt(s.x2 + dx, s.y2 + dy).let { if (rock != null) rotate(it, rock, rockDeg) else it }
        when (s.kind) {
            ShapeKind.LINE -> out += DrawItem.Seg(mx(a.x, m), a.y, mx(b.x, m), b.y, s.width, role)
            ShapeKind.PAD -> out += DrawItem.Seg(mx(a.x, m), a.y, mx(b.x, m), b.y, s.width.coerceAtLeast(2.6f), role)
            ShapeKind.DOT -> out += DrawItem.Dot(mx(a.x, m), a.y, s.width, role)
            ShapeKind.LINK -> if (s.chain) {
                chainLinks(out, mx(s.x1, m), s.y1, mx(j.x + s.x2, m), j.y + s.y2, s.width)
            } else out += DrawItem.Seg(mx(s.x1, m), s.y1, mx(j.x + s.x2, m), j.y + s.y2, s.width, DrawRole.MACHINE_MOVING)
        }
    }

    /** Kette: abwechselnd längliche und runde Glieder entlang der Strecke, ihre Zahl wächst mit der Länge. */
    private fun chainLinks(out: MutableList<DrawItem>, x1: Float, y1: Float, x2: Float, y2: Float, w: Float) {
        val len = hypot(x2 - x1, y2 - y1)
        if (len < 0.5f) return
        // Glieder gleichmäßig über die ganze Strecke verteilt: das erste und das letzte reichen bis zu den Enden.
        val n = (len / 2.4f + 0.5f).toInt().coerceAtLeast(1)
        val step = len / n
        val dx = (x2 - x1) / len
        val dy = (y2 - y1) / len
        for (i in 0 until n) {
            val a = i * step
            val b = if (i == n - 1) len else a + step * (if (i % 2 == 0) 0.8f else 0.45f)
            out += DrawItem.Seg(x1 + dx * a, y1 + dy * a, x1 + dx * b, y1 + dy * b, w, DrawRole.MACHINE_MOVING)
        }
    }

    private fun limbRole(spec: MotionSpec, focus: Focus, far: Boolean) = when {
        far -> DrawRole.BODY_FAR
        spec.focus == focus -> DrawRole.BODY_FOCUS
        else -> DrawRole.BODY
    }

    /**
     * Seitlich liegend, Blick von vorn: Schultern, Becken, beide Beine und beide Arme in voller Breite, quer zur Körperachse.
     * Die Hand der Pose ist die Mitte des Gewichts (Brust bzw. über dem Kopf); die Ellbogen zeigen immer nach außen.
     */
    private fun drawSideLying(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        fun unit(a: Pt, b: Pt): Pt { val dx = b.x - a.x; val dy = b.y - a.y; val d = hypot(dx, dy).coerceAtLeast(0.01f); return Pt(dx / d, dy / d) }
        fun at(o: Pt, v: Pt, k: Float) = Pt(o.x + v.x * k, o.y + v.y * k)
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role) }
        val u = unit(p.hip, p.shoulder)
        val w = Pt(u.y, -u.x) // quer zur Körperachse
        val d = unit(p.hip, p.ankle) // zu den Füßen
        val torso = limbRole(spec, Focus.TORSO, false)
        val sl = at(p.shoulder, w, HALF_SHOULDER * 0.9f); val sr = at(p.shoulder, w, -HALF_SHOULDER * 0.9f)
        // Becken und Beine liegen fest auf dem Polster (quer zur Beinachse), nur der Oberkörper dreht sich um die Hüfte.
        val wl = Pt(d.y, -d.x)
        val hl = at(p.hip, wl, -HALF_HIP); val hr = at(p.hip, wl, HALF_HIP)
        val far = limbRole(spec, Focus.LEG, true)
        val near = limbRole(spec, Focus.LEG, false)
        // Beine: unteres (auf dem Polster) und oberes Bein nebeneinander, gestreckt.
        for ((root, role) in listOf(hr to far, hl to near)) {
            val knee = at(root, d, THIGH); val ankle = at(root, d, THIGH + SHIN)
            seg(root, knee, 3.6f, role); seg(knee, ankle, 3.3f, role)
            seg(ankle, at(ankle, if (spec.footAlongShin) d else Pt(1f, 0f), FOOT_LEN), 3.0f, role)
        }
        seg(p.hip, p.shoulder, 8.0f, torso)
        seg(hl, hr, 3.6f, torso)
        seg(sl, sr, 3.6f, torso)
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        val c = p.hand
        val gap = if (spec.prop == Prop.DUMBBELL) 0f else 3.2f
        val cross = spec.prop == Prop.NONE
        for ((sh, side) in listOf(sl to 1f, sr to -1f)) {
            val target = if (spec.prop == Prop.DUMBBELL) {
                // Kurzhantel: oberer Arm liegt am Körper an (Hand an der Hüfte), unterer Arm hängt gestreckt mit der Hantel nach unten.
                if (side > 0) at(p.hip, w, 6f) else Pt(sh.x, sh.y + UPPER_ARM + FOREARM)
            } else at(c, w, side * gap * (if (cross) -1f else 1f))
            val a = ik(sh, target, UPPER_ARM, FOREARM, 1); val b = ik(sh, target, UPPER_ARM, FOREARM, -1)
            val dot = { e: Pt -> (e.x - sh.x) * w.x * side + (e.y - sh.y) * w.y * side }
            val (elbow, hand) = if (dot(a.first) >= dot(b.first)) a else b
            val role = if (side > 0) DrawRole.BODY else DrawRole.BODY_FAR
            seg(sh, elbow, 3.2f, role); seg(elbow, hand, 2.9f, role)
            out += DrawItem.Dot(hand.x, hand.y, 1.7f, role)
            if (spec.prop == Prop.DUMBBELL && side < 0) {
                out += DrawItem.Seg(hand.x - 2.6f, hand.y, hand.x + 2.6f, hand.y, 1.0f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(hand.x - 2.8f, hand.y, 1.9f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(hand.x + 2.8f, hand.y, 1.9f, DrawRole.MACHINE_MOVING)
            }
        }
    }

    private fun drawSide(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        if (spec.sideLying) { drawSideLying(out, spec, p); return }
        val off = 1.4f
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole, ox: Float = 0f) {
            out += DrawItem.Seg(a.x + ox, a.y, b.x + ox, b.y, w, role)
        }
        val legFar = limbRole(spec, Focus.LEG, true)
        val armFar = limbRole(spec, Focus.ARM, true)
        // ferne Körperseite
        val offF = if (spec.sideLying) 0f else off
        fun toe(knee: Pt, ankle: Pt): Pt {
            if (!spec.footAlongShin) return Pt(ankle.x + FOOT_LEN, ankle.y)
            val dx = ankle.x - knee.x; val dy = ankle.y - knee.y
            val d = hypot(dx, dy).coerceAtLeast(0.01f)
            return Pt(ankle.x + dx / d * FOOT_LEN, ankle.y + dy / d * FOOT_LEN)
        }
        seg(p.hip, p.farKnee, 3.4f, legFar, offF)
        seg(p.farKnee, p.farAnkle, 3.2f, legFar, offF)
        seg(p.farAnkle, spec.toeAnchor?.takeIf { p.farAnkle == p.ankle } ?: toe(p.farKnee, p.farAnkle), 2.8f, legFar, offF)
        seg(p.farShoulder, p.farElbow, 2.9f, armFar, if (spec.sideLying) 0f else -off)
        seg(p.farElbow, p.farHand, 2.6f, armFar, if (spec.sideLying) 0f else -off)
        // Rumpf und Kopf
        val chest = if (spec.sideLying) Pt(p.shoulder.x, (p.shoulder.y + p.farShoulder.y) / 2f) else p.shoulder
        seg(p.hip, chest, 6.0f, limbRole(spec, Focus.TORSO, false))
        if (spec.sideLying) seg(p.shoulder, p.farShoulder, 3.2f, limbRole(spec, Focus.TORSO, false))
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        // nahe Seite
        val leg = limbRole(spec, Focus.LEG, false)
        val arm = limbRole(spec, Focus.ARM, false)
        seg(p.hip, p.knee, 3.8f, leg)
        seg(p.knee, p.ankle, 3.4f, leg)
        seg(p.ankle, spec.toeAnchor ?: toe(p.knee, p.ankle), 3.0f, leg)
        seg(p.shoulder, p.elbow, 3.2f, arm)
        seg(p.elbow, p.hand, 2.9f, arm)
        out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
    }

    private fun drawFront(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        val legBase = limbRole(spec, Focus.LEG, false)
        val arm = limbRole(spec, Focus.ARM, false)
        val torso = limbRole(spec, Focus.TORSO, false)
        val single = spec.limbMode == LimbMode.SINGLE
        // Ruhende Gliedmaßen der fernen Seite sind nicht hervorgehoben.
        val farLegBase = if (single && spec.limbForMode == Limb.LEG) DrawRole.BODY else legBase
        val farArm = if (single && spec.limbForMode == Limb.ARM) DrawRole.BODY else arm
        // Liegend vom Fußende gesehen: Beine treten zurück, damit Rumpf und Arme lesbar bleiben.
        val leg = if (spec.lying && legBase != DrawRole.BODY_FOCUS) DrawRole.BODY_FAR else legBase
        val farLeg = if (spec.lying && farLegBase != DrawRole.BODY_FOCUS) DrawRole.BODY_FAR else farLegBase
        val c = p.hip.x
        fun mir(a: Pt) = Pt(2 * c - a.x, a.y)
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role) }
        val hipJoint = Pt(c + p.halfHip, p.hip.y + if (spec.lying) LYING_HIP_DROP else 0f)
        fun legs() {
            seg(hipJoint, p.knee, 3.8f, leg)
            seg(p.knee, p.ankle, 3.4f, leg)
            seg(mir(hipJoint), mir(p.farKnee), 3.8f, farLeg)
            seg(mir(p.farKnee), mir(p.farAnkle), 3.4f, farLeg)
        }
        fun arms() {
            seg(p.shoulder, p.elbow, 3.2f, arm)
            seg(p.elbow, p.hand, 2.9f, arm)
            seg(mir(p.shoulder), mir(p.farElbow), 3.2f, farArm)
            seg(mir(p.farElbow), mir(p.farHand), 2.9f, farArm)
            out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
            out += DrawItem.Dot(2 * c - p.farHand.x, p.farHand.y, 1.7f, farArm)
        }
        if (spec.lying) {
            // Liegend, Blick vom Fußende: Kopf hinter der Brust, Brustkorb als Querschnitt, Knie vorn.
            out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
            seg(Pt(c - p.halfShoulder, p.shoulder.y), Pt(c + p.halfShoulder, p.shoulder.y), 6.0f, torso)
            seg(Pt(c - p.halfHip - 1f, hipJoint.y), Pt(c + p.halfHip + 1f, hipJoint.y), 4.6f, torso)
            arms()
            legs()
            return
        }
        legs()
        // Rumpf als Trapez aus Linien
        out += DrawItem.Seg(c, p.hip.y, c, p.shoulder.y + 1f, 8.5f, torso)
        out += DrawItem.Seg(c - p.halfShoulder, p.shoulder.y, c + p.halfShoulder, p.shoulder.y, 3.6f, torso)
        out += DrawItem.Seg(c - p.halfHip - 1f, p.hip.y, c + p.halfHip + 1f, p.hip.y, 3.6f, torso)
        out += DrawItem.Seg(c, p.shoulder.y, c, p.head.y, 2.4f, DrawRole.BODY)
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        arms()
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
