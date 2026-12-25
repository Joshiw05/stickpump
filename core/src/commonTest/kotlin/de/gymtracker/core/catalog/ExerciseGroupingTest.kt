package de.gymtracker.core.catalog

import de.gymtracker.core.model.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ExerciseGroupingTest {
    private fun g(n: String, e: Equipment) = ExerciseGrouping.of(n, e)

    @Test
    fun barTypesBecomeVariantsOfOneBaseExercise() {
        val a = g("Bizepscurl mit Langhantel", Equipment.BARBELL)
        val b = g("Curl mit SZ-Stange", Equipment.EZ_BAR)
        val c = g("Bizepscurl mit Kurzhanteln", Equipment.DUMBBELL)
        val d = g("Langhantelcurl stehend – enger Griff", Equipment.BARBELL)
        assertEquals(a.baseKey, b.baseKey)
        assertEquals(a.baseKey, c.baseKey)
        assertEquals(a.baseKey, d.baseKey)
        assertEquals("Bizepscurl", a.baseName)
        assertEquals("Langhantel", a.variantLabel)
        assertEquals("SZ-Stange", b.variantLabel)
        assertEquals("Langhantel · Enger Griff", d.variantLabel)
    }

    @Test
    fun cableStationAndLyingPositionStayInBase() {
        val lying = g("Bizepscurl liegend am Kabelzug mit SZ-Stange", Equipment.CABLE)
        val rope = g("Bizepscurl liegend am Kabelzug – Seil", Equipment.CABLE)
        val standing = g("Bizepscurl stehend am Kabelzug", Equipment.CABLE)
        assertEquals("Bizepscurl liegend am Kabelzug", lying.baseName)
        assertEquals(lying.baseKey, rope.baseKey)
        assertEquals("SZ-Stange", lying.variantLabel)
        assertEquals("Seil", rope.variantLabel)
        assertNotEquals(lying.baseKey, standing.baseKey)
        assertNotEquals(standing.baseKey, g("Bizepscurl mit Langhantel", Equipment.BARBELL).baseKey)
    }

    @Test
    fun machinesOfAllBrandsAreVariantsOfTheMovement() {
        val hoist = g2("Hoist · Brustpresse (RS-1301)", "chest_press")
        val gym80 = g2("Gym80 · Brustpresse sitzend (3016)", "chest_press")
        val generic = g2("Brustpresse an der Maschine", "chest_press")
        assertEquals("Brustpresse", hoist.baseName)
        assertEquals(hoist.baseKey, gym80.baseKey)
        assertEquals(hoist.baseKey, generic.baseKey)
        assertEquals("Gym80 · Brustpresse sitzend (3016)", gym80.variantLabel)
        assertEquals(g2("A · Butterfly (1)", "fly").baseKey, g2("B · Butterfly gestreckt (2)", "fly_straight").baseKey)
    }

    @Test
    fun sameMotionMergesBrandsAndKeepsBentArmFlyApart() {
        val generic = g2("Butterfly (Brustmaschine, Arme gestreckt)", "fly_straight")
        val gym80 = g2("Gym80 · Butterfly (Arme gestreckt) (3022)", "fly_straight")
        val hoist = g2("Hoist · Pec Fly (Butterfly, Arme gestreckt) (RS-2302)", "hoist_pec_fly")
        val bent = g2("Gym80 · Butterfly mit Polstern (Arme angewinkelt) (3021)", "fly")
        assertEquals(null, generic.brand)
        assertEquals("Gym80 · Butterfly (Arme gestreckt) (3022)", gym80.brand)
        assertEquals(generic.motion, gym80.motion)
        assertEquals(generic.motion, hoist.motion)
        assertNotEquals(generic.motion, bent.motion)
        assertEquals(generic.baseKey, bent.baseKey)
        assertEquals("Arme angewinkelt, mit Polstern", ExerciseGrouping.motionLabel(bent.motion!!))
        assertEquals(g2("Hoist · Rudern (RS-2203)", "hoist_mid_row").motion, g2("X · Iso-Lateral Rudern (1)", "iso_row").motion)
    }

    private fun g2(n: String, pattern: String) = ExerciseGrouping.of(n, Equipment.MACHINE, pattern)

    @Test
    fun brandMachinesKeepTheirMachineAsBase() {
        val v = g("Gym80 · Brust-Crossover-Maschine (beidarmig, sitzend) (3014)", Equipment.MACHINE)
        assertEquals("Brust-Crossover-Maschine (beidarmig, sitzend)", v.baseName)
        assertEquals("Gym80 3014", v.variantLabel)
    }

    @Test
    fun aliasInParenthesesIsIgnoredAndPlainNamesAreStandard() {
        val v = g("Skull Crushers liegend mit SZ-Stange (Stirndrücken)", Equipment.EZ_BAR)
        assertEquals("Skull Crushers liegend", v.baseName)
        assertEquals("SZ-Stange", v.variantLabel)
        assertEquals("Standard", g("Klimmzüge", Equipment.BODYWEIGHT).variantLabel)
    }

    @Test
    fun dragonFlagLevelsAndSideBendVariantsShareOneBase() {
        val lv = listOf(
            "Dragon Flag – Stufe 1: Tuck, Beine angewinkelt (Dragonfly)", "Dragon Flag – Stufe 2: ein Bein gestreckt (Dragonfly)",
            "Dragon Flag – Stufe 3: Negativ, nur ablassen (Dragonfly)", "Dragon Flag – Stufe 4: voll gestreckt (Dragonfly)",
        ).map { g(it, Equipment.BODYWEIGHT) }
        assertEquals(1, lv.map { it.baseKey }.toSet().size)
        assertEquals("Dragon Flag", lv[0].baseName)
        assertEquals("Stufe 1: Tuck, Beine angewinkelt", lv[0].variantLabel)
        val sb = listOf(
            g("Seitliches Rumpfheben an der 45°-Bank", Equipment.OTHER),
            g("Seitliches Rumpfheben an der 45°-Bank mit Hantelscheibe", Equipment.OTHER),
            g("Seitliches Rumpfheben an der 45°-Bank mit Kurzhantel", Equipment.DUMBBELL),
        )
        assertEquals(1, sb.map { it.baseKey }.toSet().size, sb.toString())
        assertEquals(listOf("Standard", "Hantelscheibe", "Kurzhantel"), sb.map { it.variantLabel })
    }
}
