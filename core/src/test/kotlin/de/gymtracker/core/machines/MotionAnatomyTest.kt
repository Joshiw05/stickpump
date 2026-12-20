package de.gymtracker.core.machines

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Anatomie-Prüfung der Seitenansichten (Figur schaut nach rechts, Drehung ohne Spiegelung):
 * Knie beugt nur so, dass die Wade zur Oberschenkelrückseite klappt, der Ellbogen nur in die Gegenrichtung.
 * Eine Überstreckung (falsche Beugerichtung) ist ein Fehler, ebenso Gelenke unter dem Boden.
 */
class MotionAnatomyTest {
    /** Beugewinkel in Grad (vorzeichenbehaftet, wie cross). */
    private fun flex(a: Pt, b: Pt, c: Pt): Int {
        val u = b - a; val v = c - b
        return Math.toDegrees(Math.atan2((u.x * v.y - u.y * v.x).toDouble(), (u.x * v.x + u.y * v.y).toDouble())).toInt()
    }

    private fun cross(a: Pt, b: Pt, c: Pt): Float {
        val u = b - a
        val v = c - b
        return u.x * v.y - u.y * v.x
    }

    private fun variants() = MotionLibrary.all.values.flatMap { s ->
        listOf(s) + LimbMode.entries.filter { it != LimbMode.BOTH }.flatMap { m -> listOf(Limb.ARM, Limb.LEG).map { MotionResolver.withLimbMode(s, m, it) } }
    }

    private fun violations(): List<String> {
        val out = ArrayList<String>()
        for (spec in variants()) {
            if (spec.view != MotionView.SIDE) continue
            for (i in 0..20) {
                val t = i / 20f
                val p = MotionEngine.pose(spec, t)
                val tol = 6f
                // Knie: Beugung = cross > 0; Überstreckung = deutlich negativ.
                if (cross(p.hip, p.knee, p.ankle) < -tol) out += "${spec.id} t=$t Knie nah überstreckt ${flex(p.hip, p.knee, p.ankle)}°"
                if (cross(p.hip, p.farKnee, p.farAnkle) < -tol) out += "${spec.id} t=$t Knie fern überstreckt ${flex(p.hip, p.farKnee, p.farAnkle)}°"
                // Ellbogen: Beugung = cross < 0.
                if (!spec.elbowOut && cross(p.shoulder, p.elbow, p.hand) > tol) out += "${spec.id} t=$t Ellbogen nah überstreckt ${flex(p.shoulder, p.elbow, p.hand)}°"
                if (!spec.elbowOut && cross(p.shoulder, p.farElbow, p.farHand) > tol) out += "${spec.id} t=$t Ellbogen fern überstreckt ${flex(p.shoulder, p.farElbow, p.farHand)}°"
                val floor = spec.floorY + 1.5f
                listOf("hip" to p.hip, "knee" to p.knee, "ankle" to p.ankle, "elbow" to p.elbow, "hand" to p.hand, "head" to p.head)
                    .filter { it.second.y > floor }.forEach { out += "${spec.id} t=$t ${it.first} unter dem Boden" }
            }
        }
        return out
    }

    @Test fun noHyperextensionOrFloorPenetration() {
        val v = violations()
        java.io.File("build").mkdirs()
        java.io.File("build/motion-anatomy.txt").writeText(v.joinToString("\n"))
        assertTrue(v.isEmpty(), "Anatomiefehler:\n" + v.joinToString("\n"))
    }
}
