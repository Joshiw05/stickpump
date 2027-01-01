package de.gymtracker.core.machines

import de.gymtracker.core.model.Muscle
import de.gymtracker.core.catalog.GripHandle
import de.gymtracker.core.catalog.GripHold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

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

enum class MotionView { SIDE, FRONT, TOP }

/** Ablauf eines Loops: Dauer und Phasengrenzen als Anteil (Halten A, Ankunft B, Ende Halten B, zurück in A). */
data class Tempo(val millis: Int, val start: Float, val toB: Float, val holdB: Float, val end: Float = 1f)
enum class Focus { ARM, LEG, TORSO }
/** HAND_Y: folgt nur der senkrechten Bewegung der Hand (Schlitten auf einer Führungsschiene). */
enum class Follow { NONE, HAND, FOOT, KNEE, ELBOW, HIP, SHOULDER, HAND_Y, FAR_FOOT }
enum class ShapeKind { LINE, PAD, DOT, LINK, DISC }

/** Gerät in der Hand (freie Gewichte, Kabel, Band). */
enum class Prop { NONE, BARBELL, EZ_BAR, DUMBBELL, KETTLEBELL, CABLE, BAND, PLATE, BALL }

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
 * DISC: Gewichtsscheibe (Radius [width]) am Hebel, der um (x1,y1) zum Gelenk schwenkt: [x2] Grad neben dem Hebel, [y2] vom Drehpunkt entfernt.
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
    /** Eigener Drehpunkt eines schaukelnden Teils (Scheibenarm), sonst der des Schlittens. */
    val rockPivot: Pt? = null,
    /** LINK als Kette zeichnen (kurze Glieder statt durchgehender Linie). */
    val chain: Boolean = false,
    /** Wird vor dem Körper gezeichnet (Gürtel, Riemen), sonst dahinter. */
    val front: Boolean = false,
)

/**
 * Liegestütz schräg von oben gesehen (siehe [MotionEngine.proneFrame]), damit Körper und Handabstand zugleich zu sehen sind.
 * [width]: seitlicher Abstand der Hände von der Körpermitte, [hands]/[feet]: Höhe des Kastens unter Händen bzw. Füßen.
 */
data class Prone(val width: Float, val hands: Float = 0f, val feet: Float = 0f, val dumbbells: Boolean = false)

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
    /** FRONT: Lehne um so viele Grad nach hinten geneigt; der Rumpf wirkt von vorn kürzer. Über 90: Kopf tiefer als die Hüfte (Negativbank, Blick vom Kopfende). */
    val lean: Float = 0f,
    /** FRONT: Kurzhanteln drehen sich auf dem Weg von neutral (Blick auf die Scheibe) in den Obergriff. */
    val twist: Boolean = false,
    /** FRONT: Dreiviertelansicht auf der Schrägbank. Arme als Bogen von der Seite schräg nach vorne oben (siehe [MotionEngine.obliquePose]). */
    val oblique: Boolean = false,
    /** FRONT: Liegestütz schräg von oben; die übrigen Punkte der Pose sind dann ohne Wirkung. */
    val prone: Prone? = null,
    val limbMode: LimbMode = LimbMode.BOTH,
    /** SIDE: Der ferne Arm schwingt gegengleich zum nahen (Laufen, Crosstrainer, Kraulen). */
    val armsSwing: Boolean = false,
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
    val tempo: Tempo = MotionEngine.DEFAULT_TEMPO,
    /** TOP: Armwinkel in Pose A/B, 0 = nach vorn, 90 = zur Seite. [torso]/[torsoB] sind dort die Drehung des Rumpfes. */
    val sweepA: Float = 0f,
    val sweepB: Float = 0f,
    /** Rumpf bzw. Schultern zusätzlich als arbeitend hervorheben (Rücken, Brust, Schulter). */
    val torsoWorks: Boolean = false,
    val shoulderWorks: Boolean = false,
    /** TOP: Mitte des Gewichtsstapels, von oben gesehen. */
    val topStack: Pt? = null,
    /** Hoher Turm mit Querstange zum gespiegelten Turm (großer Kabelzug). */
    val bigRack: Boolean = false,
    /** SIDE: zweiteiliges Rückenpolster in C-Form an zwei Achsen, rollt mit dem Rumpf mit. */
    val curlPad: Boolean = false,
    /** FRONT: starre Griffarme, die von oben hängenden Drehpunkten zu den Händen führen (Butterfly). */
    val overheadArms: Boolean = false,
    /** SIDE: starrer, abgewinkelter Hebel, der von oben vom festen Drehpunkt zur Hand führt. */
    val leverPivot: Pt? = null,
    /** Gewählter Griff (siehe [GripMotions]): Form des Griffstücks und Handhaltung. */
    val handle: GripHandle? = null,
    val hold: GripHold? = null,
    /** FRONT/TOP: Umlenkrolle über der Mitte, von der das Seil zum gemeinsamen Griffstück läuft. */
    val handleTop: Pt? = null,
    /**
     * SIDE: geschlossene Bahn des nahen Fußes über einen Zyklus (gleiche Zeitabstände); der ferne Fuß läuft eine halbe Runde versetzt.
     * Der Ablauf geht dann im Kreis statt hin und zurück, damit Stand- und Schwungphase verschieden aussehen (Laufen, Radfahren).
     */
    val footCycle: List<Pt>? = null,
    /** SIDE: wie [footCycle] für die Hände (Kraulen). */
    val handCycle: List<Pt>? = null,
    /** Auf und Ab der Hüfte, zweimal je Zyklus. */
    val hipBob: Float = 0f,
    /** SIDE: Der Fuß steht senkrecht zum Schienbein und rollt ab, sinkt aber nie unter den Boden. */
    val footRoll: Boolean = false,
    /** Stufen einer Treppenmaschine: Weg einer Stufe je halbem Zyklus, beginnend unter dem vorderen Fuß. */
    val treads: Pt? = null,
    /** FRONT: Abstand der Führungsschienen von der Mitte (Multipresse): Die Stange sitzt mit Schlitten darauf. */
    val railX: Float? = null,
    /** SIDE: Springseil, das im Kreis um die Figur läuft; der Sprung liegt in der Mitte des Zyklus. */
    val jumpRope: Boolean = false,
    /** FRONT: Kontrollpunkt des Ellbogens, wenn der Arm einen Bogen beschreibt. */
    val elbowMid: Pt? = null,
    /** Trainierte Muskeln: sie werden farbig gezeichnet. Leer = die bewegten Gliedmaßen ([focus]). */
    val muscles: Set<Muscle> = emptySet(),
    /** false = nichts einfärben (Cardio hat keine Muskelgruppe). */
    val highlight: Boolean = true,
    /** Räumliche Figur; die übrigen Punkte der Pose sind dann ohne Wirkung. */
    val space: Space? = null,
) {
    fun works(vararg m: Muscle) = m.any { it in muscles }

    /** Läuft im Kreis (Phase 0..1) statt zwischen Pose A und B hin und her. */
    val cyclic get() = footCycle != null || jumpRope || space?.loop == true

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

    /** Hin und zurück in einem Zyklus, weich an den Umkehrpunkten. */
    private fun swing(t: Float) = (1f - cos(2f * PI.toFloat() * t)) / 2f

    /** Punkt auf der geschlossenen Bahn durch [pts] (Catmull-Rom). */
    private fun onCycle(pts: List<Pt>, t: Float): Pt {
        val n = pts.size
        val x = (t - floor(t)) * n
        val i = x.toInt().coerceAtMost(n - 1)
        val u = x - i
        val (a, b, c, d) = List(4) { pts[(i + it + n - 1) % n] }
        fun f(a: Float, b: Float, c: Float, d: Float) =
            b + 0.5f * u * (c - a + u * (2 * a - 5 * b + 4 * c - d + u * (3 * (b - c) + d - a)))
        return Pt(f(a.x, b.x, c.x, d.x), f(a.y, b.y, c.y, d.y))
    }

    fun pose(spec: MotionSpec, t: Float): Pose = if (spec.space != null) SpaceEngine.pose(spec.space, t) else when (spec.view) {
        MotionView.SIDE -> sidePose(spec, if (spec.jumpRope) swing(t) else t)
        MotionView.FRONT -> if (spec.prone != null) pronePose(spec, t) else if (spec.oblique) obliquePose(spec, t) else frontPose(spec, t)
        MotionView.TOP -> topPose(spec, t)
    }

    private val TOP_CENTER = Pt(50f, 40f)

    /** Von oben: die Figur schaut zum oberen Bildrand, Schultern und Arme drehen um die Körperachse. */
    private fun topPose(spec: MotionSpec, t: Float): Pose {
        val yaw = lerp(spec.torso, spec.torsoB ?: spec.torso, t)
        val sweep = lerp(spec.sweepA, spec.sweepB, t)
        fun at(x: Float, y: Float) = rotate(Pt(TOP_CENTER.x + x, TOP_CENTER.y + y), TOP_CENTER, yaw)
        // side: +1 rechts, -1 links; Winkel 0 = nach vorn (-y).
        fun arm(side: Float, len: Float, bend: Float): Pt {
            val a = rad(sweep + bend)
            return at(side * (HALF_SHOULDER + len * sin(a)), -len * cos(a))
        }
        // TORSO: Hände am Polster vor der Brust; ARM: gestreckt, leicht gebeugter Ellbogen; LEG: Hände an den Sitzgriffen.
        // Rudern mit gewähltem Griff: Ellbogen und Hände stehen direkt fest (relativ zur Schulter).
        fun joint(s: Float, a: Pt, b: Pt) = lerp(a, b, t).let { at(s * (HALF_SHOULDER + it.x), it.y) }
        fun elbow(s: Float) = if (spec.elbowA != null) joint(s, spec.elbowA, spec.elbowB ?: spec.elbowA) else when (spec.focus) {
            Focus.TORSO -> at(s * 11f, -5f)
            Focus.LEG -> at(s * 12f, 6f)
            Focus.ARM -> arm(s, UPPER_ARM, 8f)
        }
        fun hand(s: Float) = if (spec.elbowA != null) joint(s, spec.handA, spec.handB) else when (spec.focus) {
            Focus.TORSO -> at(s * 3f, -9f)
            Focus.LEG -> at(s * 10f, -2f)
            Focus.ARM -> arm(s, UPPER_ARM + FOREARM - 1f, 0f)
        }
        // LEG: die Oberschenkel schwenken nahe der Hüfte, [sweep] ist der Winkel je Bein.
        // ARM (Reverse Butterfly): breitbeinig um die vordere Säule.
        val spread = when (spec.focus) { Focus.LEG -> rad(sweep); Focus.ARM -> rad(if (spec.elbowA != null) 6f else 32f); else -> 0f }
        fun knee(s: Float) = Pt(TOP_CENTER.x + s * (HALF_HIP + THIGH * sin(spread)), TOP_CENTER.y - THIGH * cos(spread))
        fun ankle(s: Float) = knee(s).let { Pt(it.x + s * 1f, it.y - 7f) }
        // Einarmiges Rudern: die andere Hand ruht auf dem Oberschenkel.
        val rests = spec.elbowA != null && singleArm(spec)
        return Pose(
            hip = TOP_CENTER, shoulder = at(HALF_SHOULDER, 0f), head = at(0f, -1f),
            elbow = elbow(1f), hand = hand(1f), knee = knee(1f), ankle = ankle(1f),
            farKnee = knee(-1f), farAnkle = ankle(-1f), halfShoulder = HALF_SHOULDER,
            farElbow = if (rests) at(-HALF_SHOULDER - 3f, -4f) else elbow(-1f), farHand = if (rests) at(-HALF_HIP - 1f, -11f) else hand(-1f), farShoulder = at(-HALF_SHOULDER, 0f),
        )
    }

    /** Gewichtsstapel von oben: Rahmen mit Führungsstangen; angehoben wirkt der Block größer und hell. */
    private fun topStack(out: MutableList<DrawItem>, c: Pt, p: Float) {
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, role: DrawRole) {
            out += DrawItem.Seg(c.x + x1, c.y + y1, c.x + x2, c.y + y2, w, role)
        }
        for (y in listOf(-5.5f, 5.5f)) seg(-9f, y, 9f, y, 1.2f, DrawRole.MACHINE)
        for (x in listOf(-9f, 9f)) seg(x, -5.5f, x, 5.5f, 1.2f, DrawRole.MACHINE)
        seg(-4f, 0f, 4f, 0f, 7f, DrawRole.MACHINE)
        seg(-4f - p, 0f, 4f + p, 0f, 4f + 4f * p, DrawRole.MACHINE_MOVING)
        for (x in listOf(-6.5f, 6.5f)) out += DrawItem.Dot(c.x + x, c.y, 1.1f, DrawRole.MACHINE_MOVING)
    }

    private class TopBar(val pivot: Pt, val joint: Pt, val hand: Pt)

    /**
     * Schwenkarme wie beim Gym80 Reverse Butterfly: Drehpunkte oben neben dem Kopf, der Hebel läuft dem Arm etwas voraus
     * und knickt dann zum senkrechten Griff ab.
     */
    private fun topBars(p: Pose) = listOf(Triple(p.shoulder, p.hand, 1f), Triple(p.farShoulder, p.farHand, -1f)).map { (sh, hand, side) ->
        val pivot = Pt(sh.x - side * 3.5f, sh.y)
        TopBar(pivot, rotate(hand, pivot, -side * 13f), hand)
    }

    private fun drawTop(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role) }
        val arm = limbRole(spec, Focus.ARM, false)
        val torso = spec.role(if (spec.torsoWorks && spec.muscles.isEmpty()) DrawRole.BODY_FOCUS else limbRole(spec, Focus.TORSO, false), *UPPER_TORSO, *LOWER_TORSO)
        val leg = if (spec.focus == Focus.LEG && spec.muscles.isEmpty()) DrawRole.BODY_FOCUS else if (spec.focus == Focus.LEG) DrawRole.BODY else DrawRole.BODY_FAR
        // Sitz. Mit Brustpolster (ARM) liegt er unter den Oberschenkeln, damit hinter dem Rücken nichts steht.
        val row = spec.elbowA != null
        val seatY = if (spec.focus == Focus.ARM && !row) p.hip.y - 6f else p.hip.y + 3f
        seg(Pt(p.hip.x - 7f, seatY), Pt(p.hip.x + 7f, seatY), if (spec.focus == Focus.ARM) 6f else 10f, DrawRole.MACHINE)
        for ((knee, side) in listOf(p.knee to 1f, p.farKnee to -1f)) {
            seg(Pt(p.hip.x + side * HALF_HIP, p.hip.y), knee, 3.8f, spec.role(leg, *THIGH_MUSCLES))
            seg(knee, if (side > 0) p.ankle else p.farAnkle, 3.4f, leg)
        }
        if (spec.focus == Focus.LEG) {
            // Beinhebel nahe der Hüfte, Kniepolster außen (Abduktion) bzw. innen (Adduktion).
            val out1 = if (spec.sweepB > spec.sweepA) 3.4f else -3.4f
            for ((knee, side) in listOf(p.knee to 1f, p.farKnee to -1f)) {
                val pivot = Pt(p.hip.x + side * HALF_HIP, p.hip.y + 2f)
                seg(pivot, Pt(knee.x + side * out1, knee.y), 1.6f, DrawRole.MACHINE_MOVING)
                seg(Pt(knee.x + side * out1, knee.y - 3f), Pt(knee.x + side * out1, knee.y + 3f), 3.2f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(pivot.x, pivot.y, 1.8f, DrawRole.MACHINE)
            }
        } else if (spec.focus == Focus.TORSO) {
            // Polster vor der Brust am Drehhebel, dreht mit dem Rumpf.
            val yaw = lerp(spec.torso, spec.torsoB ?: spec.torso, 0f)
            val now = atan2(p.shoulder.y - p.hip.y, p.shoulder.x - p.hip.x) * 180f / PI.toFloat()
            val a = rotate(Pt(p.hip.x - 8f, p.hip.y - 11f), p.hip, now)
            val b = rotate(Pt(p.hip.x + 8f, p.hip.y - 11f), p.hip, now)
            seg(a, b, 3.6f, if (now == yaw) DrawRole.MACHINE else DrawRole.MACHINE_MOVING)
            for (side in listOf(-1f, 1f)) seg(Pt(p.hip.x + side * 9f, p.hip.y - 14f), Pt(p.hip.x + side * 9f, p.hip.y - 2f), 3.2f, DrawRole.MACHINE)
        } else if (row) {
            // Fußplatten vor den Füßen.
            for (a in listOf(p.ankle, p.farAnkle)) seg(Pt(a.x - 3f, a.y - 2f), Pt(a.x + 3f, a.y - 2f), 2.2f, DrawRole.MACHINE)
        } else {
            // Säule vom Gewichtsblock nach vorn vor die Brust, daran das Brustpolster.
            seg(Pt(p.hip.x, p.hip.y - 27f), Pt(p.hip.x, p.hip.y - 6f), 2.4f, DrawRole.MACHINE)
            seg(Pt(p.hip.x - 8f, p.hip.y - 6f), Pt(p.hip.x + 8f, p.hip.y - 6f), 4.6f, DrawRole.MACHINE)
        }
        seg(p.farShoulder, p.shoulder, 7.0f, torso)
        for ((sh, e, h) in listOf(Triple(p.shoulder, p.elbow, p.hand), Triple(p.farShoulder, p.farElbow, p.farHand))) {
            seg(sh, e, 3.2f, spec.role(arm, *UPPER_ARM_MUSCLES)); seg(e, h, 2.9f, spec.role(arm, Muscle.FOREARMS))
            out += DrawItem.Dot(h.x, h.y, 1.7f, arm)
            if (spec.works(*DELTS)) out += DrawItem.Dot(sh.x, sh.y, 3.6f, DrawRole.BODY_FOCUS)
        }
        // Oberhalb der Figur: Ausleger mit den beiden Drehpunkten, Hebel und Griffe.
        if (spec.focus == Focus.ARM && !row) {
            val bars = topBars(p)
            seg(bars[1].pivot, bars[0].pivot, 2.4f, DrawRole.MACHINE)
            for (bar in bars) {
                seg(bar.pivot, bar.joint, 2.2f, DrawRole.MACHINE_MOVING)
                seg(bar.joint, bar.hand, 2.2f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(bar.pivot.x, bar.pivot.y, 2.4f, DrawRole.MACHINE)
                out += DrawItem.Dot(bar.hand.x, bar.hand.y, 1.5f, DrawRole.MACHINE_MOVING)
            }
        }
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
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
        fun handAt(u: Float) = (spec.handCycle?.let { onCycle(it, u) } ?: path(spec.handA, spec.handB, spec.handMid, if (spec.footCycle != null) swing(u) else u)).let { if (rock?.hands == true) rk(it) else it }
        fun footAt(u: Float) = (spec.footCycle?.let { onCycle(it, u) } ?: path(spec.footA, spec.footB, spec.footMid, u)).let { if (rock?.feet == true) rk(it) else it }
        val hip = rk(path(spec.hip, spec.hipB ?: spec.hip, spec.hipMid, t)).let { if (spec.hipBob == 0f) it else Pt(it.x, it.y + spec.hipBob * cos(4f * PI.toFloat() * t)) }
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
        // Halbe Runde versetzt; bei hin und her gehenden Mustern ist das die Gegenbewegung.
        val opposite = if (spec.footCycle != null) t + 0.5f else 1f - t
        val farFootTarget: Pt? = if (spec.footCycle != null) footAt(opposite) else when (legMode) {
            LimbMode.BOTH -> spec.farFoot?.let {
                val f = if (spec.farFootB != null) path(it, spec.farFootB, spec.farFootMid, t) else it
                if (rock?.feet == true) rk(f) else f
            }
            LimbMode.ALTERNATING -> if (feetMove && spec.farFoot == null) footAt(1f - t) else spec.farFoot
            LimbMode.SINGLE -> spec.restFoot ?: spec.farFoot ?: restFoot(spec, hip, ux, uy, feetMove)
        }
        val (farKnee, farAnkle) = farFootTarget?.let { ik(hip, it, THIGH, SHIN, KNEE_BEND) } ?: (knee to ankle)
        val (farElbow, farHand) = if (spec.armsSwing) arm(handAt(opposite)) else when (armMode) {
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

    /** Dreiviertelansicht: So weit liegt die Brust links von der Hüfte. */
    private const val OBLIQUE_LEAN = 8f

    /**
     * Schrägbank in Dreiviertelansicht: Die Figur schaut nach rechts zum Betrachter, der Rumpf liegt nach links hinten.
     * Die Arme gehen im Bogen von der Seite senkrecht zum Rumpf nach vorne oben, leicht gebeugt.
     * Punkte der linken Bildseite stehen wie bei [frontPose] gespiegelt an der Hüfte in den far-Feldern.
     */
    private fun obliquePose(spec: MotionSpec, t: Float): Pose {
        val hip = spec.hip
        val half = HALF_SHOULDER * 0.82f
        val chest = Pt(hip.x - OBLIQUE_LEAN, hip.y - 14f)
        fun shoulder(side: Float) = Pt(chest.x + side * half, chest.y)
        // Winkel 0 = zur Seite, 90 = senkrecht zum Rumpf nach vorne oben.
        fun dir(side: Float, deg: Float) = Pt(side * 0.82f * cos(rad(deg)) + 0.4f * sin(rad(deg)), -0.72f * sin(rad(deg)))
        fun arm(side: Float, u: Float): Pair<Pt, Pt> {
            val deg = lerp(-28f, 86f, u)
            val e = shoulder(side) + dir(side, deg).let { Pt(it.x * UPPER_ARM, it.y * UPPER_ARM) }
            return e to e + dir(side, deg + lerp(18f, 34f, u)).let { Pt(it.x * FOREARM, it.y * FOREARM) }
        }
        fun mir(a: Pt) = Pt(2 * hip.x - a.x, a.y)
        val (elbow, hand) = arm(1f, t)
        val (farElbow, farHand) = when (if (spec.limbForMode == Limb.ARM) spec.limbMode else LimbMode.BOTH) {
            LimbMode.BOTH -> arm(-1f, t)
            LimbMode.ALTERNATING -> arm(-1f, 1f - t)
            // Der freie Arm hängt locker neben der Bank herunter.
            LimbMode.SINGLE -> shoulder(-1f).let { Pt(it.x - 1.5f, it.y + UPPER_ARM) to Pt(it.x - 1f, it.y + UPPER_ARM + FOREARM) }
        }
        val knee = Pt(hip.x + HALF_HIP + 8f, hip.y + 1f)
        val farKnee = Pt(hip.x - HALF_HIP + 7f, hip.y + 2f)
        return Pose(
            hip = hip, shoulder = shoulder(1f), head = Pt(hip.x - 10.5f, hip.y - 19f), elbow = elbow, hand = hand,
            knee = knee, ankle = Pt(knee.x + 1f, hip.y + 14f), farKnee = mir(farKnee), farAnkle = mir(Pt(farKnee.x, hip.y + 15f)),
            halfShoulder = half, halfHip = HALF_HIP * 0.82f, farElbow = mir(farElbow), farHand = mir(farHand), farShoulder = mir(shoulder(-1f)),
        )
    }

    /** Liegestütz im Raum: x von den Füßen zum Kopf, y nach oben, z zum Betrachter. near = Seite beim Betrachter. */
    private class ProneFrame(
        val ankle: P3, val hip: P3, val chest: P3, val head: P3, val stance: Float,
        val hand: P3, val elbow: P3, val farHand: P3, val farElbow: P3, val rests: Boolean,
    )

    private const val PRONE_SHOULDER = 7.5f

    /** Schräg von vorn oben: 45° gedreht, 28° geneigt. */
    private fun see(p: P3) = Pt(27f + 0.71f * p.x - 0.71f * p.z, 44f + 0.33f * p.x + 0.33f * p.z - 0.88f * p.y)

    private fun proneFrame(spec: MotionSpec, prone: Prone, t: Float): ProneFrame {
        val body = THIGH + SHIN + TORSO_LEN
        val ankle = P3(0f, prone.feet + 3f, 0f)
        val handY = prone.hands + if (prone.dumbbells) 3.4f else 0f
        fun reach(shoulderY: Float) = sqrt(body * body - (shoulderY - ankle.y).let { it * it })
        val low = handY + 7f
        val handX = reach(low) - 4f
        val dz = prone.width - PRONE_SHOULDER
        val dx = reach(handY + 20f) - handX
        val high = handY + sqrt(((UPPER_ARM + FOREARM - 0.4f).let { it * it } - dz * dz - dx * dx).coerceAtLeast(0f))
        val y = lerp(high, low, t)
        val chest = P3(reach(y), y, 0f)
        val axis = (chest - ankle) * (1f / body)
        val hip = ankle + axis * (THIGH + SHIN)
        fun arm(side: Float): Pair<P3, P3> {
            val s = chest + P3(0f, 0f, side * PRONE_SHOULDER)
            val h = P3(handX, handY, side * prone.width)
            val v = h - s
            val d = v.len().coerceAtMost(UPPER_ARM + FOREARM)
            val n = v * (1f / v.len())
            // Enge Hände: Ellbogen am Körper nach hinten, weite Hände: nach außen.
            val pole = P3(-1f, 0.15f, side * (prone.width - 3f) / 8f).let { it - n * it.dot(n) }
            val k = sqrt((UPPER_ARM * UPPER_ARM - d * d / 4f).coerceAtLeast(0f)) / pole.len()
            return (s + v * 0.5f + pole * k) to h
        }
        val (elbow, hand) = arm(1f)
        // Einarmig liegt der andere Arm auf dem Rücken.
        val rests = singleArm(spec)
        val (farElbow, farHand) = if (rests) (chest + P3(-7f, 3.5f, -PRONE_SHOULDER - 7f)) to (hip + P3(5f, 5f, 0f)) else arm(-1f)
        return ProneFrame(ankle, hip, chest, chest + axis * 7f + P3(0f, 0.5f, 0f), if (rests) 7f else 3.5f, hand, elbow, farHand, farElbow, rests)
    }

    private fun pronePose(spec: MotionSpec, t: Float): Pose {
        val f = proneFrame(spec, spec.prone!!, t)
        val hip = see(f.hip)
        fun far(p: P3) = see(p).let { Pt(2 * hip.x - it.x, it.y) }
        val knee = lerp(see(f.hip), see(f.ankle), 0.5f)
        return Pose(
            hip = hip, shoulder = see(f.chest + P3(0f, 0f, PRONE_SHOULDER)), head = see(f.head), elbow = see(f.elbow), hand = see(f.hand),
            knee = knee, ankle = see(f.ankle + P3(0f, 0f, f.stance)), farKnee = Pt(2 * hip.x - knee.x, knee.y), farAnkle = far(f.ankle + P3(0f, 0f, -f.stance)),
            halfShoulder = PRONE_SHOULDER, halfHip = HALF_HIP, farElbow = far(f.farElbow), farHand = far(f.farHand), farShoulder = far(f.chest + P3(0f, 0f, -PRONE_SHOULDER)),
        )
    }

    /** Liegestütz schräg von oben, von hinten nach vorn gezeichnet: Umriss der Matte, Kästen, ferner Arm, Körper, naher Arm. */
    private fun drawProne(out: MutableList<DrawItem>, spec: MotionSpec, t: Float) {
        val prone = spec.prone!!
        val f = proneFrame(spec, prone, t)
        val body = DrawRole.BODY
        fun seg(a: P3, b: P3, w: Float, role: DrawRole) { val p = see(a); val q = see(b); out += DrawItem.Seg(p.x, p.y, q.x, q.y, w, role) }
        fun dot(a: P3, r: Float, role: DrawRole) { val p = see(a); out += DrawItem.Dot(p.x, p.y, r, role) }
        fun side(p: P3, z: Float) = p + P3(0f, 0f, z)
        val mat = listOf(P3(-4f, 0f, -14f), P3(62f, 0f, -14f), P3(62f, 0f, 14f), P3(-4f, 0f, 14f))
        for (i in mat.indices) seg(mat[i], mat[(i + 1) % 4], 1f, DrawRole.FLOOR)
        fun box(x: Float, height: Float, half: Float) {
            if (height <= 0f) return
            for (z in listOf(-half + 1f, half - 1f)) seg(P3(x, height - 2f, z), P3(x, 0f, z), 2.2f, DrawRole.MACHINE)
            seg(P3(x, height - 2f, -half), P3(x, height - 2f, half), 6.5f, DrawRole.MACHINE)
        }
        box(f.ankle.x, prone.feet, 10f)
        box(f.hand.x, prone.hands, 21f)
        fun arm(z: Float, elbow: P3, hand: P3, works: Boolean) {
            val s = side(f.chest, z)
            if (works && prone.dumbbells) {
                seg(hand + P3(-4f, -0.6f, 0f), hand + P3(4f, -0.6f, 0f), 1.4f, DrawRole.MACHINE_MOVING)
                for (x in listOf(-4f, 4f)) dot(hand + P3(x, -0.6f, 0f), 2.9f, DrawRole.MACHINE_MOVING)
            }
            seg(s, elbow, 3.2f, if (works) spec.role(body, *UPPER_ARM_MUSCLES) else body)
            seg(elbow, hand, 2.9f, if (works) spec.role(body, Muscle.FOREARMS) else body)
            if (works && spec.works(*DELTS)) dot(s, 3.4f, DrawRole.BODY_FOCUS)
            // Die Finger zeigen nach vorn.
            if (works && !prone.dumbbells) seg(hand, hand + P3(5f, 0f, 0f), 2.8f, body) else dot(hand, 1.8f, body)
        }
        fun leg(z: Float, role: DrawRole) {
            val h = side(f.hip, z * 0.9f.coerceAtMost(HALF_HIP / f.stance)); val a = side(f.ankle, z)
            val k = (h + a) * 0.5f
            seg(h, k, 3.8f, spec.role(role, *THIGH_MUSCLES))
            seg(k, a, 3.4f, spec.role(role, Muscle.CALVES))
            seg(a, a + P3(1f, -2f, 0f), 3f, role)
        }
        if (!f.rests) arm(-PRONE_SHOULDER, f.farElbow, f.farHand, true)
        leg(-f.stance, DrawRole.BODY_FAR)
        seg(f.hip, f.chest, 8.5f, body)
        seg(side(f.chest, -PRONE_SHOULDER), side(f.chest, PRONE_SHOULDER), 4f, body)
        seg(side(f.hip, -3f), side(f.hip, 3f), 4.6f, spec.role(body, Muscle.GLUTES))
        fun along(k: Float) = f.chest + (f.hip - f.chest) * k + P3(0f, -1.5f, 2f)
        if (spec.works(*UPPER_TORSO)) seg(along(0.1f), along(0.36f), 5.4f, DrawRole.BODY_FOCUS)
        if (spec.works(*LOWER_TORSO)) seg(along(0.55f), along(0.85f), 5f, DrawRole.BODY_FOCUS)
        leg(f.stance, body)
        seg(f.chest, f.head, 2.4f, spec.role(body, Muscle.NECK))
        dot(f.head, HEAD_R, body)
        if (f.rests) arm(-PRONE_SHOULDER, f.farElbow, f.farHand, false)
        arm(PRONE_SHOULDER, f.elbow, f.hand, true)
    }

    private fun frontPose(spec: MotionSpec, t: Float): Pose {
        val hip = lerp(spec.hip, spec.hipB ?: spec.hip, t)
        val scale = lerp(1f, spec.shoulderScaleB, t)
        val half = HALF_SHOULDER * scale
        // Schaukeln nach vorn/hinten liegt außerhalb der Bildebene: der Rumpf wirkt kürzer (Projektion).
        val tilt = spec.rock?.let { cos(rad(lerp(it.startDeg, it.endDeg, t))) } ?: cos(rad(spec.lean))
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
        fun elbowAt(u: Float) = path(spec.elbowA ?: defElbow, spec.elbowB ?: spec.elbowA ?: defElbow, spec.elbowMid, u)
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
        Follow.FAR_FOOT -> p.farAnkle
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
        spec.topStack?.let { topStack(out, it, p) }
        val top = spec.view == MotionView.TOP
        val noFloor = top || spec.prone != null || spec.space?.mat != null || spec.floorY > HEIGHT // Blick von oben
        if (!noFloor) out += DrawItem.Seg(3f, spec.floorY + 1.2f, 97f, spec.floorY + 1.2f, 1.0f, DrawRole.FLOOR)

        val sx = spec.stackX
        if (withStack && sx != null) {
            val from = out.size
            stack(out, sx, p, spec.bigRack)
            if (spec.oblique) for (i in from until out.size) out[i] = (out[i] as DrawItem.Seg).let { s ->
                val a = behind(spec, Pt(s.x1, s.y1)); val b = behind(spec, Pt(s.x2, s.y2))
                s.copy(x1 = a.x, y1 = a.y, x2 = b.x, y2 = b.y, width = s.width * BEHIND_SCALE)
            }
            // Frontansicht am Kabelzug mit beiden Armen: zweiter Turm spiegelbildlich
            if (spec.twinStack && !singleArm(spec)) stack(out, 2 * mirrorX(spec) - sx, p, spec.bigRack)
            if (spec.bigRack) out += DrawItem.Seg(sx, BIG_TOP, 2 * spec.hip.x - sx, BIG_TOP, 2.6f, DrawRole.MACHINE)
        }

        val rockDeg = if (spec.view == MotionView.SIDE) rockAngle(spec, p) else 0f
        for (s in spec.shapes) {
            if (s.front) continue
            drawShape(out, s, pose, poseA, mirrored = false, rock = spec.rock?.pivot?.takeIf { s.rocks }?.let { s.rockPivot ?: it }, rockDeg = rockDeg)
            if (s.mirror && spec.view == MotionView.FRONT && !(singleArm(spec) && s.follow == Follow.HAND)) drawShape(out, s, pose, poseA, mirrored = true)
        }
        spec.treads?.let { treads(out, spec, poseA.ankle, it, p) }
        if (spec.jumpRope) rope(out, spec, pose.hand, p)
        if (spec.space == null) drawCable(out, spec, pose, p)
        val rope = spec.stackRope
        if (rope != null && sx != null) {
            val ix = if (rope.x < sx) sx - 2.8f else sx + 2.8f
            val topY = FLOOR_Y - 1.6f - 6 * 2.6f - 9f * p
            out += DrawItem.Seg(rope.x, rope.y, ix, rope.y, 0.8f, DrawRole.MACHINE_MOVING)
            out += DrawItem.Seg(ix, rope.y, ix, topY, 0.8f, DrawRole.MACHINE_MOVING)
        }
        if (spec.curlPad) drawCurlPad(out, pose)
        spec.leverPivot?.let { pivot ->
            // Ruht eine Seite (einarmig), bleibt ihr Hebel oben stehen.
            if (singleArm(spec)) bentLever(out, pivot, poseA.hand, DrawRole.MACHINE)
            bentLever(out, pivot, pose.hand, DrawRole.MACHINE_MOVING)
        }
        if (spec.space != null) SpaceEngine.draw(out, spec, p) else when (spec.view) {
            MotionView.SIDE -> drawSide(out, spec, pose)
            MotionView.FRONT -> if (spec.prone != null) drawProne(out, spec, p) else if (spec.oblique) drawOblique(out, spec, pose) else drawFront(out, spec, pose)
            MotionView.TOP -> drawTop(out, spec, pose)
        }
        for (s in spec.shapes) {
            if (!s.front) continue
            drawShape(out, s, pose, poseA, mirrored = false, rock = spec.rock?.pivot?.takeIf { s.rocks }?.let { s.rockPivot ?: it }, rockDeg = rockDeg)
            if (s.mirror && spec.view == MotionView.FRONT) drawShape(out, s, pose, poseA, mirrored = true)
        }
        if (spec.space == null) drawProp(out, spec, pose, p)
        if (spec.prone == null && spec.space == null) drawHandle(out, spec, pose)
        if (!noFloor) shadow(out, spec.floorY, fade = spec.space != null)?.let { out.add(1, it) }
        if (!spec.highlight) for (i in out.indices) if (out[i].role == DrawRole.BODY_FOCUS) out[i] = when (val it = out[i]) {
            is DrawItem.Seg -> it.copy(role = DrawRole.BODY)
            is DrawItem.Dot -> it.copy(role = DrawRole.BODY)
            is DrawItem.Oval -> it.copy(role = DrawRole.BODY)
        }
        return out
    }

    /** Bodenschatten unter der Figur: Breite folgt der Körperspanne, nur wenn die Figur nah am Boden ist. */
    private fun shadow(items: List<DrawItem>, floor: Float, fade: Boolean): DrawItem.Oval? {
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
        // Hebt sich die Figur vom Boden, schrumpft der Schatten weg, statt plötzlich zu verschwinden.
        val near = if (fade) ((maxY - floor + 14f) / 6f).coerceAtMost(1f) else 1f
        val rx = ((maxX - minX) / 2f + 3f).coerceIn(6f, 30f) * near
        return DrawItem.Oval((minX + maxX) / 2f, floor + 1.2f, rx, 1.9f * near, DrawRole.SHADOW)
    }

    private const val BIG_TOP = 3f

    /** Halbe Länge einer Hantelstange von vorn. */
    private const val BAR_HALF = 27f
    /** Rechte Hälfte der SZ-Stange von vorn: gewelltes Griffstück, gerade Enden. */
    private val EZ_SHAPE = listOf(Pt(0f, -1.5f), Pt(2.4f, -1.5f), Pt(6f, 1.6f), Pt(10.5f, -1.6f), Pt(14f, 0f), Pt(BAR_HALF, 0f))

    private fun stack(out: MutableList<DrawItem>, x: Float, p: Float, big: Boolean = false) {
        val top = if (big) BIG_TOP else 12f
        val half = if (big) 8.5f else 6f
        val plate = half - 1.4f
        val rail = if (big) 2.0f else 1.2f
        out += DrawItem.Seg(x - half, top, x - half, FLOOR_Y, rail, DrawRole.MACHINE)
        out += DrawItem.Seg(x + half, top, x + half, FLOOR_Y, rail, DrawRole.MACHINE)
        out += DrawItem.Seg(x - half - 0.6f, top, x + half + 0.6f, top, 1.6f, DrawRole.MACHINE)
        for (i in 0 until 4) {
            val y = FLOOR_Y - 1.6f - i * 2.6f
            out += DrawItem.Seg(x - plate, y, x + plate, y, 2.0f, DrawRole.MACHINE)
        }
        val lift = 9f * p
        for (i in 0 until 3) {
            val y = FLOOR_Y - 1.6f - (4 + i) * 2.6f - lift
            out += DrawItem.Seg(x - plate, y, x + plate, y, 2.0f, DrawRole.MACHINE_MOVING)
        }
        out += DrawItem.Seg(x, top, x, FLOOR_Y - 1.6f - 6 * 2.6f - lift, 0.7f, DrawRole.MACHINE_MOVING)
    }

    /** Stufen, die unter den Füßen nach unten laufen. */
    private fun treads(out: MutableList<DrawItem>, spec: MotionSpec, foot: Pt, way: Pt, p: Float) {
        val u = (2f * p) % 1f
        for (k in -1..1) {
            val x = foot.x + way.x * (u + k)
            val y = foot.y + 2.6f + way.y * (u + k)
            if (y > spec.floorY + 1f) continue
            out += DrawItem.Seg(x - 4f, y, x - way.x - 4f, y, 2.2f, DrawRole.MACHINE_MOVING)
            out += DrawItem.Seg(x - 4f, y, x - 4f, minOf(y + way.y, spec.floorY), 1.6f, DrawRole.MACHINE_MOVING)
        }
    }

    /** Springseil von der Seite: läuft über den Kopf nach vorn und in der Mitte des Zyklus unter den Füßen durch. */
    private fun rope(out: MutableList<DrawItem>, spec: MotionSpec, hand: Pt, p: Float) {
        val a = 2f * PI.toFloat() * p
        val r = spec.floorY - 0.3f - spec.handB.y
        val tip = Pt(hand.x + (spec.hip.x - hand.x) * abs(cos(a)) + r * sin(a), (hand.y - r * cos(a)).coerceAtLeast(0f))
        val bow = Pt((hand.x + tip.x) / 2f + 5f * cos(a), (hand.y + tip.y) / 2f + 5f * sin(a))
        var last = hand
        for (i in 1..6) {
            val next = path(hand, tip, bow, i / 6f)
            out += DrawItem.Seg(last.x, last.y, next.x, next.y, 1.1f, DrawRole.MACHINE_MOVING)
            last = next
        }
    }

    /** Mitte zwischen den beiden Türmen: in Dreiviertelansicht die Brust, damit beide Kabel im gleichen Winkel starten. */
    private fun mirrorX(spec: MotionSpec) = if (spec.oblique) spec.hip.x - OBLIQUE_LEAN else spec.hip.x

    /** Dreiviertelansicht: Der rechte Turm steht weiter hinten, also kleiner und mit dem Fuß höher im Bild. */
    private const val BEHIND_SCALE = 0.82f
    private const val BEHIND_SHIFT = 5f
    private fun behind(spec: MotionSpec, p: Pt): Pt {
        val x = spec.stackX
        return if (!spec.oblique || x == null) p else Pt(x - BEHIND_SHIFT + (p.x - x) * BEHIND_SCALE, FLOOR_Y - 6f - (FLOOR_Y - p.y) * BEHIND_SCALE)
    }

    private fun drawCable(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose, progress: Float) {
        if (spec.prop != Prop.CABLE && spec.prop != Prop.BAND) return
        // Feste Umlenkrolle: Kabel läuft immer vom selben Punkt am Turm zur Hand (bei Curls unten, sonst auf Starthöhe der Hand).
        val a0 = spec.cableAnchor ?: if (spec.pinElbow) Pt(92f, 62f) else Pt(94f, spec.handA.y)
        val sx = spec.stackX
        // Seitenansicht mit Turm: das Kabel läuft aus dem Turm (Gewichtsstapel hebt sich mit), sonst bleibt der Ankerpunkt fest.
        val a = if (spec.prop == Prop.CABLE && sx != null) Pt(if (sx > 50f) sx - 6.6f else sx + 6.6f, a0.y) else a0
        val w = if (spec.prop == Prop.BAND) 0.9f else 0.8f
        val near = behind(spec, a)
        out += DrawItem.Seg(near.x, near.y, pose.hand.x, pose.hand.y, w, DrawRole.MACHINE_MOVING)
        if (spec.view == MotionView.FRONT && !singleArm(spec)) {
            out += DrawItem.Seg(2 * mirrorX(spec) - a.x, a.y, 2 * pose.hip.x - pose.farHand.x, pose.farHand.y, w, DrawRole.MACHINE_MOVING)
        } else if (spec.view == MotionView.SIDE && alternatingArms(spec)) {
            out += DrawItem.Seg(a.x, a.y, pose.farHand.x - 1.4f, pose.farHand.y, w, DrawRole.MACHINE_MOVING)
        }
        if (spec.prop == Prop.CABLE && sx != null) {
            // Seil von der Umlenkrolle am Turmfuß hoch zu den Gewichten (bewegen sich mit dem Zug)
            val wy = FLOOR_Y - 1.6f - 4 * 2.6f - 9f * progress
            fun rope(foot: Pt, top: Pt, tx: Float) {
                out += DrawItem.Seg(foot.x, foot.y, top.x, top.y, w, DrawRole.MACHINE_MOVING)
                out += DrawItem.Seg(top.x, top.y, tx, top.y, w, DrawRole.MACHINE_MOVING)
            }
            rope(near, behind(spec, Pt(a.x, wy)), behind(spec, Pt(sx, wy)).x)
            if (spec.twinStack && !singleArm(spec)) (2 * mirrorX(spec) - a.x).let { rope(Pt(it, a.y), Pt(it, wy), 2 * mirrorX(spec) - sx) }
        }
        if (spec.prop == Prop.CABLE) {
            out += DrawItem.Dot(near.x, near.y, 1.6f, DrawRole.MACHINE)
            if (spec.view == MotionView.FRONT && !singleArm(spec)) out += DrawItem.Dot(2 * mirrorX(spec) - a.x, a.y, 1.6f, DrawRole.MACHINE)
        }
    }

    private fun singleArm(spec: MotionSpec) = spec.limbMode == LimbMode.SINGLE && spec.limbForMode == Limb.ARM
    private fun alternatingArms(spec: MotionSpec) = spec.limbMode == LimbMode.ALTERNATING && spec.limbForMode == Limb.ARM

    private fun kettlebell(out: MutableList<DrawItem>, h: Pt) {
        // Bügel in der Hand, darunter die Kugel mit flachem Boden.
        out += DrawItem.Seg(h.x - 1.9f, h.y, h.x + 1.9f, h.y, 1.3f, DrawRole.MACHINE_MOVING)
        for (s in listOf(-1f, 1f)) out += DrawItem.Seg(h.x + s * 1.9f, h.y, h.x + s * 2.6f, h.y + 2.8f, 1.3f, DrawRole.MACHINE_MOVING)
        out += DrawItem.Dot(h.x, h.y + 4.9f, 3.5f, DrawRole.MACHINE_MOVING)
        out += DrawItem.Seg(h.x - 2f, h.y + 7.9f, h.x + 2f, h.y + 7.9f, 1.1f, DrawRole.MACHINE_MOVING)
    }

    private fun drawProp(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose, progress: Float) {
        // Seitlich liegend mit Kurzhantel: die Hantel wird an der unteren Hand gezeichnet (drawSideLying).
        if (spec.sideLying && (spec.prop == Prop.DUMBBELL || spec.prop == Prop.KETTLEBELL)) return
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
                    // Die Stange ist immer gleich lang, egal wie breit gegriffen wird.
                    val y = pose.hand.y
                    val c = pose.hip.x
                    val shape = if (spec.prop == Prop.EZ_BAR) EZ_SHAPE else listOf(Pt(0f, 0f), Pt(BAR_HALF, 0f))
                    for (s in listOf(-1f, 1f)) {
                        for ((a, b) in shape.zipWithNext()) out += DrawItem.Seg(c + s * a.x, y + a.y, c + s * b.x, y + b.y, 1.4f, DrawRole.MACHINE_MOVING)
                        out += DrawItem.Seg(c + s * (BAR_HALF - 2.5f), y - r, c + s * (BAR_HALF - 2.5f), y + r, 2.4f, DrawRole.MACHINE_MOVING)
                        spec.railX?.let { out += DrawItem.Seg(c + s * it, y - 2.4f, c + s * it, y + 2.4f, 3.2f, DrawRole.MACHINE_MOVING) }
                    }
                } else {
                    val cs = if (spec.propAtHip) listOf(Pt(pose.hip.x, pose.hip.y - r + 1f)) else hands
                    for (c in cs) {
                        out += DrawItem.Dot(c.x, c.y, r, DrawRole.MACHINE_MOVING)
                        out += DrawItem.Dot(c.x, c.y, 1.0f, DrawRole.MACHINE)
                    }
                }
            }
            Prop.DUMBBELL -> if (spec.twist) for ((i, h) in hands.withIndex()) {
                // Abwechselnd: die ferne Hand ist gegengleich unterwegs, einarmig arbeitet nur die nahe.
                val k = if (i == 1 && alternatingArms(spec)) 1f - progress else progress
                out += DrawItem.Seg(h.x - 2.6f * k, h.y, h.x + 2.6f * k, h.y, 1.0f, DrawRole.MACHINE_MOVING)
                for (s in listOf(-1f, 1f)) out += DrawItem.Dot(h.x + s * 2.8f * k, h.y, lerp(3.2f, 1.9f, k), DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x, h.y, lerp(1.0f, 0.3f, k), DrawRole.MACHINE)
            // Neutral gehalten und von vorn gesehen: Blick auf die Scheibe.
            } else if (spec.view == MotionView.FRONT && spec.hold == GripHold.NEUTRAL) for (h in hands) {
                out += DrawItem.Dot(h.x, h.y, 3.2f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x, h.y, 1.0f, DrawRole.MACHINE)
            } else for (h in hands) {
                out += DrawItem.Seg(h.x - 2.6f, h.y, h.x + 2.6f, h.y, 1.0f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x - 2.8f, h.y, 1.9f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(h.x + 2.8f, h.y, 1.9f, DrawRole.MACHINE_MOVING)
            }
            Prop.KETTLEBELL -> for (h in hands) kettlebell(out, h)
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
            Prop.BAND, Prop.BALL, Prop.NONE -> Unit
        }
    }

    /** Griffstück am Seil bzw. an der Stange: Form nach [MotionSpec.handle], Handhaltung nach [MotionSpec.hold]. */
    private fun drawHandle(out: MutableList<DrawItem>, spec: MotionSpec, pose: Pose) {
        if (spec.handle == null && spec.hold == null && spec.handleTop == null) return
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float, w: Float) { out += DrawItem.Seg(x1, y1, x2, y2, w, DrawRole.MACHINE_MOVING) }
        fun dot(x: Float, y: Float, r: Float) { out += DrawItem.Dot(x, y, r, DrawRole.MACHINE_MOVING) }
        if (spec.view == MotionView.SIDE) {
            val h = pose.hand
            when (spec.handle) {
                // Zug von oben neben dem Kopf: das Seil läuft vom Karabiner zu den Händen, die Enden stehen darunter hervor.
                GripHandle.ROPE -> if (spec.focus == Focus.TORSO && spec.cableAnchor != null) {
                    val d = Pt(spec.cableAnchor.x - h.x, spec.cableAnchor.y - h.y).let { val n = sqrt(it.x * it.x + it.y * it.y); Pt(it.x / n, it.y / n) }
                    val hook = Pt(h.x + d.x * 10f, h.y + d.y * 10f)
                    for (k in listOf(-1.5f, 1.5f)) {
                        val end = Pt(h.x - d.y * k - d.x * 4f, h.y + d.x * k - d.y * 4f)
                        seg(hook.x, hook.y, h.x - d.y * k, h.y + d.x * k, 1.5f); seg(h.x - d.y * k, h.y + d.x * k, end.x, end.y, 1.5f); dot(end.x, end.y, 1.8f)
                    }
                    dot(hook.x, hook.y, 1.5f)
                } else { seg(h.x, h.y, h.x + 0.6f, h.y + 4f, 1.4f); dot(h.x + 0.6f, h.y + 4f, 1.7f) }
                GripHandle.V_BAR -> { seg(h.x - 2f, h.y + 2.6f, h.x + 1f, h.y - 1.6f, 1.6f); seg(h.x + 1f, h.y - 1.6f, h.x + 3f, h.y + 2.6f, 1.6f) }
                GripHandle.SINGLE -> { seg(h.x - 2.4f, h.y + 1f, h.x + 2.4f, h.y + 1f, 1.8f); seg(h.x - 2.4f, h.y + 1f, h.x, h.y - 3f, 0.9f); seg(h.x + 2.4f, h.y + 1f, h.x, h.y - 3f, 0.9f) }
                GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR -> dot(h.x, h.y, 2.1f)
                else -> Unit
            }
            return
        }
        val c = pose.hip.x
        val single = singleArm(spec)
        val right = pose.hand
        val left = if (single) right else if (spec.view == MotionView.TOP) pose.farHand else Pt(2 * c - pose.farHand.x, pose.farHand.y)
        val hands = if (single) listOf(right) else listOf(left, right)
        val y = right.y
        val mid = if (single) right.x else c
        // Punkt, an dem das Griffstück im Karabiner hängt.
        val hook = Pt(mid, y - 5f)
        when (spec.handle) {
            GripHandle.WIDE_BAR -> { seg(left.x + 2f, y, right.x - 2f, y, 1.5f); seg(left.x - 3.5f, y + 2.4f, left.x + 2f, y, 1.5f); seg(right.x - 2f, y, right.x + 3.5f, y + 2.4f, 1.5f); seg(mid, y, hook.x, hook.y, 1f) }
            GripHandle.STRAIGHT_BAR, GripHandle.EZ_BAR -> { seg(left.x - 3f, y, right.x + 3f, y, 1.5f); seg(mid, y, hook.x, hook.y, 1f) }
            GripHandle.PARALLEL -> {
                seg(left.x, y - 3.6f, right.x, y - 3.6f, 1.5f); seg(mid, y - 3.6f, hook.x, hook.y, 1f)
                for (h in hands) { seg(h.x, y - 3.6f, h.x, y, 1.3f); dot(h.x, y, 2.3f) }
            }
            GripHandle.V_BAR -> for (h in hands) { seg(hook.x, hook.y, h.x, h.y, 1.8f); dot(h.x, h.y, 2.2f) }
            GripHandle.MAG -> for (h in hands) {
                val k = Pt(mid + (h.x - mid) * 0.55f, y - 3.4f)
                seg(hook.x, hook.y + 1f, k.x, k.y, 2.8f); seg(k.x, k.y, h.x, h.y, 2.8f); dot(h.x, h.y, 2.5f)
            }
            GripHandle.ROPE -> for (h in hands) { seg(hook.x, hook.y, h.x, h.y, 1.3f); seg(h.x, h.y, h.x, h.y + 2.8f, 1.3f); dot(h.x, h.y + 2.8f, 1.7f) }
            GripHandle.SINGLE -> for (h in hands) {
                seg(h.x - 2.6f, h.y, h.x + 2.6f, h.y, 1.8f); seg(h.x - 2.6f, h.y, h.x, h.y - 3.6f, 0.9f); seg(h.x + 2.6f, h.y, h.x, h.y - 3.6f, 0.9f)
                if (!single) seg(h.x, h.y - 3.6f, hook.x, hook.y - 1f, 0.8f)
            }
            null -> if (spec.handleTop != null) { seg(left.x - 3f, y, right.x + 3f, y, 1.5f); seg(mid, y, hook.x, hook.y, 1f) }
        }
        spec.handleTop?.let {
            seg(it.x, it.y, hook.x, if (single) y - 3.6f else hook.y, 0.9f)
            out += DrawItem.Dot(it.x, it.y, 1.8f, DrawRole.MACHINE)
        }
        val bar = spec.hold != null && spec.hold != GripHold.NEUTRAL && spec.prop != Prop.DUMBBELL && spec.handle !in UPRIGHT_HANDLES
        if (bar) {
            hands.forEachIndexed { i, h ->
                val under = spec.hold == GripHold.UNDER || (spec.hold == GripHold.MIXED && i == 0)
                // Von vorn sieht man beim Obergriff über dem Ellbogen die Handfläche, beim Untergriff den Handrücken; hängt die Hand, ist es umgekehrt. Von oben zeigt der Untergriff die Handfläche.
                val above = spec.view == MotionView.TOP || h.y < pose.elbow.y + 1f
                val palm = if (spec.view == MotionView.TOP) under else under != above
                hand(out, h, side = if (h.x < mid) -1f else 1f, palm = palm, thumbIn = !under)
            }
        } else hands.forEachIndexed { i, h ->
            val under = spec.hold == GripHold.UNDER || spec.hold == GripHold.NEUTRAL || (spec.hold == GripHold.MIXED && i == 0)
            if (under) out += DrawItem.Dot(h.x, h.y, 1.7f, limbRole(spec, Focus.ARM, false))
        }
    }

    /** Griffe mit senkrechten oder schrägen Griffstücken: keine Hand quer über der Stange. */
    private val UPRIGHT_HANDLES = setOf(GripHandle.PARALLEL, GripHandle.V_BAR, GripHandle.MAG, GripHandle.ROPE, GripHandle.SINGLE)

    /** Hand an einer waagerechten Stange: von der Handfläche aus sieht man vier Finger über der Stange, sonst den geschlossenen Handrücken. */
    private fun hand(out: MutableList<DrawItem>, h: Pt, side: Float, palm: Boolean, thumbIn: Boolean) {
        val t = if (thumbIn) -side else side
        if (palm) {
            out += DrawItem.Seg(h.x - 1.7f, h.y + 2.2f, h.x + 1.7f, h.y + 2.2f, 2.0f, DrawRole.BODY)
            for (i in 0 until 4) out += DrawItem.Seg(h.x - 2.4f + i * 1.6f, h.y - 1.4f, h.x - 2.4f + i * 1.6f, h.y + 1.4f, 1.4f, DrawRole.BODY)
            out += DrawItem.Seg(h.x + t * 2.2f, h.y + 2.4f, h.x + t * 4.4f, h.y + 0.9f, 1.3f, DrawRole.BODY)
        } else {
            out += DrawItem.Seg(h.x - 1.3f, h.y + 0.4f, h.x + 1.3f, h.y + 0.4f, 4.4f, DrawRole.BODY)
            for (i in 0 until 3) out += DrawItem.Seg(h.x - 1.6f + i * 1.6f, h.y - 1.5f, h.x - 1.6f + i * 1.6f, h.y + 0.1f, 0.5f, DrawRole.MACHINE)
            out += DrawItem.Seg(h.x + t * 2.6f, h.y + 1.2f, h.x + t * 4.4f, h.y - 0.8f, 1.3f, DrawRole.BODY)
        }
    }

    private fun mx(x: Float, m: Boolean) = if (m) 2 * CENTER_X - x else x

    private fun drawShape(
        out: MutableList<DrawItem>, s: MotionShape, pose: Pose, poseA: Pose, mirrored: Boolean,
        rock: Pt? = null, rockDeg: Float = 0f,
    ) {
        val moving = s.follow != Follow.NONE || s.kind == ShapeKind.LINK || rock != null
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
            ShapeKind.DISC -> {
                val angle = atan2(j.y - s.y1, j.x - s.x1) + rad(s.x2)
                val c = Pt(s.x1 + s.y2 * cos(angle), s.y1 + s.y2 * sin(angle))
                out += DrawItem.Seg(mx(s.x1, m), s.y1, mx(c.x, m), c.y, 1.8f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(mx(c.x, m), c.y, s.width, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(mx(c.x, m), c.y, 1.3f, DrawRole.MACHINE)
            }
            ShapeKind.LINK -> if (s.chain) {
                chainLinks(out, mx(s.x1, m), s.y1, mx(j.x + s.x2, m), j.y + s.y2, s.width)
            } else out += DrawItem.Seg(mx(s.x1, m), s.y1, mx(j.x + s.x2, m), j.y + s.y2, s.width, DrawRole.MACHINE_MOVING)
        }
    }

    /**
     * Kette vom Boden (x1, y1) zum bewegten Ende: gleich lange Glieder, am bewegten Ende aufgehängt. Was nicht mehr hängt, liegt am Boden.
     * Die Zahl der Glieder bleibt gleich, damit beim Heben nichts springt.
     */
    private fun chainLinks(out: MutableList<DrawItem>, x1: Float, y1: Float, x2: Float, y2: Float, w: Float) {
        val len = hypot(x2 - x1, y2 - y1).coerceAtLeast(0.01f)
        val dx = (x1 - x2) / len
        val dy = (y1 - y2) / len
        for (i in 0 until CHAIN_LINKS) {
            val a = (i * CHAIN_STEP).coerceAtMost(len)
            val b = (a + CHAIN_STEP * (if (i % 2 == 0) 0.8f else 0.45f)).coerceAtMost(len)
            out += DrawItem.Seg(x2 + dx * a, y2 + dy * a, x2 + dx * b, y2 + dy * b, w, DrawRole.MACHINE_MOVING)
        }
    }

    private const val CHAIN_LINKS = 20
    private const val CHAIN_STEP = 2.4f

    private fun limbRole(spec: MotionSpec, focus: Focus, far: Boolean) = when {
        far -> DrawRole.BODY_FAR
        spec.focus == focus && spec.muscles.isEmpty() -> DrawRole.BODY_FOCUS
        else -> DrawRole.BODY
    }

    private val THIGH_MUSCLES = arrayOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.ABDUCTORS)
    private val UPPER_ARM_MUSCLES = arrayOf(Muscle.BICEPS, Muscle.TRICEPS)
    private val DELTS = arrayOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS)
    private val UPPER_TORSO = arrayOf(Muscle.CHEST, Muscle.LATS, Muscle.UPPER_BACK, Muscle.TRAPS)
    private val LOWER_TORSO = arrayOf(Muscle.ABS, Muscle.LOWER_BACK)

    private fun MotionSpec.role(base: DrawRole, vararg m: Muscle) = if (works(*m)) DrawRole.BODY_FOCUS else base

    /** SIDE: Rumpfmuskeln auf ihrer Körperseite, Brust und Bauch vorn, Rücken hinten. */
    private fun torsoMuscles(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        val dx = p.shoulder.x - p.hip.x; val dy = p.shoulder.y - p.hip.y
        val d = hypot(dx, dy).coerceAtLeast(0.01f)
        fun patch(m: Muscle, from: Float, to: Float, side: Float) {
            if (!spec.works(m)) return
            fun at(k: Float) = Pt(p.hip.x + dx * k - dy / d * side, p.hip.y + dy * k + dx / d * side)
            val a = at(from); val b = at(to)
            out += DrawItem.Seg(a.x, a.y, b.x, b.y, 4.0f, DrawRole.BODY_FOCUS)
        }
        patch(Muscle.ABS, 0.14f, 0.5f, 1.0f)
        patch(Muscle.CHEST, 0.56f, 0.94f, 1.0f)
        patch(Muscle.LOWER_BACK, 0.1f, 0.36f, -1.0f)
        patch(Muscle.LATS, 0.36f, 0.84f, -1.0f)
        patch(Muscle.UPPER_BACK, 0.6f, 0.94f, -1.0f)
        patch(Muscle.TRAPS, 0.86f, 1.06f, -1.0f)
        // Beginnt etwas unter der Schulter, sonst verdeckt der Kopf die Farbe.
        if (spec.works(Muscle.NECK)) {
            out += DrawItem.Seg(
                p.shoulder.x + (p.hip.x - p.shoulder.x) * 0.12f, p.shoulder.y + (p.hip.y - p.shoulder.y) * 0.12f,
                p.head.x, p.head.y, 5f, DrawRole.BODY_FOCUS,
            )
        }
    }

    /** FRONT im Stand oder Sitz: Rumpfmuskeln als Flächen auf dem Rumpf. */
    private fun frontMuscles(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        val c = p.hip.x; val y = p.shoulder.y
        val d = if (p.hip.y < y) -1f else 1f // Kopf unten (Negativbank): der Brustkorb liegt über den Schultern
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float, w: Float) { out += DrawItem.Seg(c + x1, y1, c + x2, y2, w, DrawRole.BODY_FOCUS) }
        if (spec.works(Muscle.ABS)) seg(0f, y + 9f, 0f, p.hip.y - 2f, 5.4f)
        if (spec.works(Muscle.LOWER_BACK)) seg(0f, y + 13f, 0f, p.hip.y - 1f, 5.4f)
        if (spec.works(Muscle.CHEST, Muscle.UPPER_BACK)) { seg(-4.8f, y + d * 1.2f, 4.8f, y + d * 1.2f, 4.2f); seg(-2.4f, y + d * 3.8f, 2.4f, y + d * 3.8f, 4.2f) }
        if (spec.works(Muscle.LATS)) for (s in listOf(-1f, 1f)) seg(s * 3.4f, y + 3.5f, s * 2.2f, y + 11f, 3.4f)
        if (spec.works(Muscle.TRAPS)) { seg(-4.6f, y - 0.2f, 4.6f, y - 0.2f, 3.0f); seg(0f, y - 3f, 0f, y + 2.5f, 3.8f) }
        if (spec.works(Muscle.GLUTES)) seg(-p.halfHip, p.hip.y, p.halfHip, p.hip.y, 4.4f)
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
        seg(hl, hr, 3.6f, spec.role(torso, Muscle.GLUTES))
        seg(sl, sr, 3.6f, torso)
        if (spec.works(*LOWER_TORSO)) seg(at(p.hip, u, 2f), at(p.hip, u, 11f), 6.4f, DrawRole.BODY_FOCUS)
        if (spec.works(*UPPER_TORSO)) seg(at(p.hip, u, 13f), at(p.hip, u, 19f), 6.4f, DrawRole.BODY_FOCUS)
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        val c = p.hand
        // Windmühle: ein Gewicht steht über dem Kopf; sonst hängt es am unteren Arm.
        val overhead = spec.id.startsWith("windmill")
        val weight = spec.prop == Prop.DUMBBELL || spec.prop == Prop.KETTLEBELL
        val gap = if (weight) 0f else 3.2f
        val cross = spec.prop == Prop.NONE
        for ((sh, side) in listOf(sl to 1f, sr to -1f)) {
            val target = if (weight && !overhead) {
                // Kurzhantel: oberer Arm liegt am Körper an (Hand an der Hüfte), unterer Arm hängt gestreckt mit der Hantel nach unten.
                if (side > 0) at(p.hip, w, 6f) else Pt(sh.x, sh.y + UPPER_ARM + FOREARM)
            } else if (weight) {
                // Windmühle: oberer Arm senkrecht mit der Kettlebell, unterer Arm Richtung Fuß.
                if (side > 0) Pt(sh.x + 1f, sh.y - 17f) else Pt(sh.x + 2f, sh.y + UPPER_ARM + FOREARM)
            } else at(c, w, side * gap * (if (cross) -1f else 1f))
            val a = ik(sh, target, UPPER_ARM, FOREARM, 1); val b = ik(sh, target, UPPER_ARM, FOREARM, -1)
            val dot = { e: Pt -> (e.x - sh.x) * w.x * side + (e.y - sh.y) * w.y * side }
            val (elbow, hand) = if (dot(a.first) >= dot(b.first)) a else b
            val role = if (side > 0) DrawRole.BODY else DrawRole.BODY_FAR
            seg(sh, elbow, 3.2f, role); seg(elbow, hand, 2.9f, role)
            out += DrawItem.Dot(hand.x, hand.y, 1.7f, role)
            if (!weight || (side > 0) != overhead && spec.id != "windmill_double") continue
            if (spec.prop == Prop.KETTLEBELL) kettlebell(out, hand) else {
                out += DrawItem.Seg(hand.x - 2.6f, hand.y, hand.x + 2.6f, hand.y, 1.0f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(hand.x - 2.8f, hand.y, 1.9f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(hand.x + 2.8f, hand.y, 1.9f, DrawRole.MACHINE_MOVING)
            }
        }
    }

    /** Knick fest im Hebel: beide Schenkel drehen gemeinsam um den Drehpunkt, der Knick liegt oberhalb. */
    private fun bentLever(out: MutableList<DrawItem>, pivot: Pt, hand: Pt, role: DrawRole) {
        val r = rotate(hand, pivot, 28f)
        val knee = Pt(pivot.x + (r.x - pivot.x) * 0.9f, pivot.y + (r.y - pivot.y) * 0.9f)
        out += DrawItem.Seg(pivot.x, pivot.y, knee.x, knee.y, 2.2f, role)
        out += DrawItem.Seg(knee.x, knee.y, hand.x, hand.y, 2.2f, role)
        out += DrawItem.Dot(pivot.x, pivot.y, 2.4f, DrawRole.MACHINE)
    }

    private fun drawCurlPad(out: MutableList<DrawItem>, p: Pose) {
        val ux = (p.shoulder.x - p.hip.x) / TORSO_LEN
        val uy = (p.shoulder.y - p.hip.y) / TORSO_LEN
        // [along] den Rumpf hinauf, [back] hinter den Rücken.
        fun at(along: Float, back: Float) = Pt(p.hip.x + ux * along + uy * back, p.hip.y + uy * along - ux * back)
        fun seg(a: Pt, b: Pt, w: Float) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, DrawRole.MACHINE_MOVING) }
        val low = at(2f, 5f)
        val mid = at(11f, 6.6f)
        val high = at(20f, 5.6f)
        val tip = at(25f, 2.8f)
        seg(low, mid, 3.4f); seg(mid, high, 3.4f); seg(high, tip, 3.4f)
        // Griffe: starrer Bügel oben am Rückenpolster, dreht mit ihm.
        seg(tip, p.hand, 1.8f)
        out += DrawItem.Dot(p.hand.x, p.hand.y, 1.6f, DrawRole.MACHINE_MOVING)
        val axis = Pt(p.hip.x - 6f, p.hip.y + 5f)
        seg(axis, mid, 1.6f)
        out += DrawItem.Dot(axis.x, axis.y, 2.2f, DrawRole.MACHINE)
        out += DrawItem.Dot(mid.x, mid.y, 2.2f, DrawRole.MACHINE)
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
            if (spec.footRoll) {
                val d = hypot(ankle.x - knee.x, ankle.y - knee.y).coerceAtLeast(0.01f)
                return Pt(ankle.x + (ankle.y - knee.y) / d * FOOT_LEN, minOf(ankle.y - (ankle.x - knee.x) / d * FOOT_LEN, spec.floorY - 0.8f))
            }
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
        seg(p.hip, chest, 6.0f, if (spec.torsoWorks && spec.muscles.isEmpty()) DrawRole.BODY_FOCUS else limbRole(spec, Focus.TORSO, false))
        torsoMuscles(out, spec, p)
        if (spec.sideLying) seg(p.shoulder, p.farShoulder, 3.2f, limbRole(spec, Focus.TORSO, false))
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        // nahe Seite
        val leg = limbRole(spec, Focus.LEG, false)
        val arm = limbRole(spec, Focus.ARM, false)
        seg(p.hip, p.knee, 3.8f, spec.role(leg, *THIGH_MUSCLES))
        seg(p.knee, p.ankle, 3.4f, spec.role(leg, Muscle.CALVES))
        if (spec.works(Muscle.GLUTES)) {
            val d = hypot(p.shoulder.x - p.hip.x, p.shoulder.y - p.hip.y).coerceAtLeast(0.01f)
            out += DrawItem.Dot(p.hip.x + (p.shoulder.y - p.hip.y) / d, p.hip.y - (p.shoulder.x - p.hip.x) / d, 3.7f, DrawRole.BODY_FOCUS)
        }
        seg(p.ankle, spec.toeAnchor ?: toe(p.knee, p.ankle), 3.0f, leg)
        seg(p.shoulder, p.elbow, 3.2f, spec.role(arm, *UPPER_ARM_MUSCLES))
        seg(p.elbow, p.hand, 2.9f, spec.role(arm, Muscle.FOREARMS))
        out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
        if (if (spec.muscles.isEmpty()) spec.shoulderWorks else spec.works(*DELTS)) out += DrawItem.Dot(p.shoulder.x, p.shoulder.y, 3.8f, DrawRole.BODY_FOCUS)
    }

    /** Figur zu [obliquePose]: von hinten nach vorn gezeichnet, der linke Arm liegt vor dem Kopf. */
    private fun drawOblique(out: MutableList<DrawItem>, spec: MotionSpec, p: Pose) {
        fun mir(a: Pt) = Pt(2 * p.hip.x - a.x, a.y)
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role) }
        val body = DrawRole.BODY
        val left = mir(p.farShoulder ?: p.shoulder)
        val chest = lerp(left, p.shoulder, 0.5f)
        fun along(k: Float, side: Float) = lerp(chest, p.hip, k).let { Pt(it.x + side, it.y) }
        fun arm(s: Pt, e: Pt, h: Pt, works: Boolean) {
            seg(s, e, 3.2f, if (works) spec.role(body, *UPPER_ARM_MUSCLES) else body)
            seg(e, h, 2.9f, if (works) spec.role(body, Muscle.FOREARMS) else body)
            if (works && spec.works(*DELTS)) out += DrawItem.Dot(s.x, s.y, 3.4f, DrawRole.BODY_FOCUS)
            out += DrawItem.Dot(h.x, h.y, 1.7f, body)
        }
        arm(p.shoulder, p.elbow, p.hand, true)
        seg(p.hip, chest, 8.5f, body)
        seg(left, p.shoulder, 3.6f, body)
        seg(Pt(p.hip.x - p.halfHip, p.hip.y), Pt(p.hip.x + p.halfHip, p.hip.y), 4.6f, spec.role(body, Muscle.GLUTES))
        if (spec.works(*LOWER_TORSO)) seg(along(0.5f, 0f), along(0.8f, 0f), 6.0f, DrawRole.BODY_FOCUS)
        if (spec.works(*UPPER_TORSO)) {
            seg(along(0.08f, -4f), along(0.08f, 4f), 4.2f, DrawRole.BODY_FOCUS)
            seg(along(0.26f, -2f), along(0.26f, 2f), 4.2f, DrawRole.BODY_FOCUS)
        }
        seg(chest, p.head, 2.4f, spec.role(body, Muscle.NECK))
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, body)
        // Das rechte Bein ist weiter weg.
        seg(Pt(p.hip.x + p.halfHip, p.hip.y), p.knee, 3.8f, spec.role(DrawRole.BODY_FAR, *THIGH_MUSCLES))
        seg(p.knee, p.ankle, 3.4f, spec.role(DrawRole.BODY_FAR, Muscle.CALVES))
        seg(Pt(p.hip.x - p.halfHip, p.hip.y), mir(p.farKnee), 3.8f, spec.role(body, *THIGH_MUSCLES))
        seg(mir(p.farKnee), mir(p.farAnkle), 3.4f, spec.role(body, Muscle.CALVES))
        arm(left, mir(p.farElbow), mir(p.farHand), !singleArm(spec))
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
        val recede = spec.lying || spec.lean > 90f
        val leg = if (recede && legBase != DrawRole.BODY_FOCUS) DrawRole.BODY_FAR else legBase
        val farLeg = if (recede && farLegBase != DrawRole.BODY_FOCUS) DrawRole.BODY_FAR else farLegBase
        val c = p.hip.x
        fun mir(a: Pt) = Pt(2 * c - a.x, a.y)
        fun seg(a: Pt, b: Pt, w: Float, role: DrawRole) { out += DrawItem.Seg(a.x, a.y, b.x, b.y, w, role) }
        val hipJoint = Pt(c + p.halfHip, p.hip.y + if (spec.lying) LYING_HIP_DROP else 0f)
        fun legs() {
            val farWorks = !(single && spec.limbForMode == Limb.LEG)
            seg(hipJoint, p.knee, 3.8f, spec.role(leg, *THIGH_MUSCLES))
            seg(p.knee, p.ankle, 3.4f, spec.role(leg, Muscle.CALVES))
            seg(mir(hipJoint), mir(p.farKnee), 3.8f, if (farWorks) spec.role(farLeg, *THIGH_MUSCLES) else farLeg)
            seg(mir(p.farKnee), mir(p.farAnkle), 3.4f, if (farWorks) spec.role(farLeg, Muscle.CALVES) else farLeg)
        }
        fun arms() {
            val farWorks = !(single && spec.limbForMode == Limb.ARM)
            seg(p.shoulder, p.elbow, 3.2f, spec.role(arm, *UPPER_ARM_MUSCLES))
            seg(p.elbow, p.hand, 2.9f, spec.role(arm, Muscle.FOREARMS))
            seg(mir(p.shoulder), mir(p.farElbow), 3.2f, if (farWorks) spec.role(farArm, *UPPER_ARM_MUSCLES) else farArm)
            seg(mir(p.farElbow), mir(p.farHand), 2.9f, if (farWorks) spec.role(farArm, Muscle.FOREARMS) else farArm)
            if (spec.works(*DELTS)) for (s in listOfNotNull(p.shoulder, mir(p.shoulder).takeIf { farWorks })) out += DrawItem.Dot(s.x, s.y, 3.4f, DrawRole.BODY_FOCUS)
            out += DrawItem.Dot(p.hand.x, p.hand.y, 1.7f, arm)
            out += DrawItem.Dot(2 * c - p.farHand.x, p.farHand.y, 1.7f, farArm)
        }
        if (spec.lying) {
            // Liegend, Blick vom Fußende: Kopf hinter der Brust, Brustkorb als Querschnitt, Knie vorn.
            out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
            seg(Pt(c - p.halfShoulder, p.shoulder.y), Pt(c + p.halfShoulder, p.shoulder.y), 6.0f, spec.role(torso, *UPPER_TORSO))
            seg(Pt(c - p.halfHip - 1f, hipJoint.y), Pt(c + p.halfHip + 1f, hipJoint.y), 4.6f, spec.role(torso, Muscle.GLUTES, *LOWER_TORSO))
            arms()
            legs()
            return
        }
        val hands = listOf(p.hand, mir(p.farHand))
        if (spec.overheadArms) {
            val y = p.shoulder.y - 14f
            seg(Pt(2 * c - p.shoulder.x, y), Pt(p.shoulder.x, y), 2.6f, DrawRole.MACHINE)
            for ((pivot, hand) in listOf(Pt(p.shoulder.x, y), Pt(2 * c - p.shoulder.x, y)).zip(hands)) {
                seg(pivot, Pt(hand.x, y), 2.4f, DrawRole.MACHINE_MOVING)
                seg(Pt(hand.x, y), hand, 2.4f, DrawRole.MACHINE_MOVING)
                out += DrawItem.Dot(pivot.x, pivot.y, 2.4f, DrawRole.MACHINE)
            }
        }
        legs()
        // Rumpf als Trapez aus Linien
        out += DrawItem.Seg(c, p.hip.y, c, p.shoulder.y + 1f, 8.5f, torso)
        out += DrawItem.Seg(c - p.halfShoulder, p.shoulder.y, c + p.halfShoulder, p.shoulder.y, 3.6f, torso)
        out += DrawItem.Seg(c - p.halfHip - 1f, p.hip.y, c + p.halfHip + 1f, p.hip.y, 3.6f, torso)
        // Brust: eine durchgehende Fläche von Schulter zu Schulter, unten schmaler.
        frontMuscles(out, spec, p)
        if (spec.torsoWorks && spec.muscles.isEmpty()) {
            seg(Pt(c - 4.8f, p.shoulder.y + 1.2f), Pt(c + 4.8f, p.shoulder.y + 1.2f), 4.2f, DrawRole.BODY_FOCUS)
            seg(Pt(c - 2.4f, p.shoulder.y + 3.8f), Pt(c + 2.4f, p.shoulder.y + 3.8f), 4.2f, DrawRole.BODY_FOCUS)
        }
        out += DrawItem.Seg(c, p.shoulder.y, c, p.head.y, 2.4f, spec.role(DrawRole.BODY, Muscle.NECK))
        out += DrawItem.Dot(p.head.x, p.head.y, HEAD_R, DrawRole.BODY)
        arms()
        // Griffe über den Händen, damit sie sichtbar bleiben.
        if (spec.overheadArms) for (h in hands) seg(Pt(h.x, h.y - 3.2f), Pt(h.x, h.y + 3.2f), 1.8f, DrawRole.MACHINE_MOVING)
    }

    /** Kurze Pause in A, weich nach B, kurzes Halten, etwas langsamer zurück. */
    val DEFAULT_TEMPO = Tempo(3000, 0.08f, 0.44f, 0.54f)

    /** Verlauf über eine Wiederholung (Phase 0..1 → Pose 0..1), ease-in-out je Bewegung. */
    fun progress(phase: Float, tempo: Tempo = DEFAULT_TEMPO): Float {
        val x = phase - floor(phase)
        return when {
            x < tempo.start -> 0f
            x < tempo.toB -> easeInOut((x - tempo.start) / (tempo.toB - tempo.start))
            x < tempo.holdB -> 1f
            x < tempo.end -> 1f - easeInOut((x - tempo.holdB) / (tempo.end - tempo.holdB))
            else -> 0f
        }
    }

    /** Zeitpunkt für [frame]: zyklische Muster laufen gleichmäßig im Kreis, alle anderen hin und zurück. */
    fun progress(spec: MotionSpec, phase: Float): Float = if (spec.cyclic) phase - floor(phase) else progress(phase, spec.tempo)

    fun easeInOut(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4f * c * c * c else 1f - (-2f * c + 2f).let { it * it * it } / 2f
    }
}
