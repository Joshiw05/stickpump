package de.gymtracker.core.gym

import de.gymtracker.core.model.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GymLoadTest {
    private val plates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
    private val spec = GymLoadSpec()

    @Test fun platesForExactWeight() {
        val l = PlateCalculator.load(100.0, 20.0, plates)
        assertEquals(listOf(25.0, 15.0), l.perSide)
        assertEquals(100.0, l.loadedKg)
        assertTrue(l.isExact)
    }

    @Test fun platesUseSmallPlatesAndRoundDown() {
        val l = PlateCalculator.load(62.5, 20.0, plates) // 21.25 pro Seite = 20 + 1.25
        assertEquals(listOf(20.0, 1.25), l.perSide)
        assertEquals(62.5, l.loadedKg)
        val inexact = PlateCalculator.load(61.0, 20.0, plates) // 20.5 pro Seite -> 20 pro Seite
        assertEquals(listOf(20.0), inexact.perSide)
        assertEquals(60.0, inexact.loadedKg)
        assertFalse(inexact.isExact)
        assertEquals(1.0, inexact.shortfallKg)
    }

    @Test fun belowOrAtBarIsJustBar() {
        assertEquals(emptyList(), PlateCalculator.load(20.0, 20.0, plates).perSide)
        val l = PlateCalculator.load(15.0, 20.0, plates)
        assertEquals(20.0, l.loadedKg)
        assertEquals(emptyList(), PlateCalculator.load(100.0, 20.0, emptyList()).perSide)
    }

    @Test fun noFloatingPointDrift() {
        // 0.1-Schritte: 17.55 pro Seite darf nicht durch Rundung eine Scheibe verlieren
        val l = PlateCalculator.load(55.1, 20.0, listOf(10.0, 5.0, 2.5, 0.05))
        assertEquals(55.1, l.loadedKg)
    }

    @Test fun customPlateSetWithoutLargePlates() {
        val l = PlateCalculator.load(100.0, 20.0, listOf(10.0, 5.0, 2.5))
        assertEquals(listOf(10.0, 10.0, 10.0, 10.0), l.perSide)
    }

    @Test fun stackOptionsWithAddOns() {
        val opts = GymLoad.stackOptions(StackSpec(5.0, 20.0, 5.0, listOf(2.5)))
        assertEquals(listOf(5.0, 7.5, 10.0, 12.5, 15.0, 17.5, 20.0, 22.5), opts)
        assertEquals(2.5, GymLoad.increment(Equipment.MACHINE, spec, StackSpec(5.0, 20.0, 5.0, listOf(2.5))))
        val two = GymLoad.stackOptions(StackSpec(10.0, 10.0, 5.0, listOf(1.0, 2.0)))
        assertEquals(listOf(10.0, 11.0, 12.0, 13.0), two)
    }

    @Test fun snapOnStack() {
        val s = StackSpec(10.0, 100.0, 10.0)
        assertEquals(40.0, GymLoad.snapDown(47.0, Equipment.MACHINE, spec, s))
        assertEquals(50.0, GymLoad.snapNearest(47.0, Equipment.MACHINE, spec, s))
        assertEquals(10.0, GymLoad.snapDown(3.0, Equipment.MACHINE, spec, s))
        assertEquals(50.0, GymLoad.next(40.0, Equipment.MACHINE, spec, s, up = true))
        assertEquals(30.0, GymLoad.next(40.0, Equipment.MACHINE, spec, s, up = false))
        assertEquals(100.0, GymLoad.next(100.0, Equipment.MACHINE, spec, s, up = true), "am Ende bleibt der Höchstwert")
        assertEquals(10.0, GymLoad.next(10.0, Equipment.MACHINE, spec, s, up = false))
    }

    @Test fun dumbbellGrid() {
        assertEquals(24.0, GymLoad.snapDown(25.0, Equipment.DUMBBELL, spec))
        assertEquals(26.0, GymLoad.next(24.0, Equipment.DUMBBELL, spec, up = true))
        assertEquals(50.0, GymLoad.next(50.0, Equipment.DUMBBELL, spec, up = true))
        assertEquals(2.0, GymLoad.next(2.0, Equipment.DUMBBELL, spec, up = false))
    }

    @Test fun barbellStepsFollowSmallestPlate() {
        assertEquals(2.5, GymLoad.increment(Equipment.BARBELL, spec))
        assertEquals(100.0, GymLoad.snapDown(101.0, Equipment.BARBELL, spec))
        assertEquals(102.5, GymLoad.next(100.0, Equipment.BARBELL, spec, up = true))
        assertEquals(97.5, GymLoad.next(100.0, Equipment.BARBELL, spec, up = false))
        // nicht ladbarer Wert: hoch springt über ihn, runter auf den ladbaren darunter
        assertEquals(102.5, GymLoad.next(101.0, Equipment.BARBELL, spec, up = true))
        assertEquals(100.0, GymLoad.next(101.0, Equipment.BARBELL, spec, up = false))
        assertEquals(20.0, GymLoad.next(20.0, Equipment.BARBELL, spec, up = false), "nie unter die Stange")
        assertEquals(10.0, GymLoad.snapDown(10.0, Equipment.EZ_BAR, spec))
    }

    @Test fun cableAndOthersUseConfiguredStep() {
        val c = GymLoadSpec(cableStepKg = 5.0)
        assertEquals(5.0, GymLoad.increment(Equipment.CABLE, c))
        assertEquals(45.0, GymLoad.snapDown(48.0, Equipment.CABLE, c))
        assertEquals(50.0, GymLoad.next(45.0, Equipment.CABLE, c, up = true))
        assertEquals(40.0, GymLoad.next(45.0, Equipment.CABLE, c, up = false))
        assertEquals(0.0, GymLoad.snapDown(0.0, Equipment.BODYWEIGHT, c))
    }

    @Test fun belowTheEmptyBarTheNextStepIsTheBar() {
        assertEquals(20.0, GymLoad.next(10.0, Equipment.BARBELL, GymLoadSpec(), up = true))
        assertEquals(22.5, GymLoad.next(20.0, Equipment.BARBELL, GymLoadSpec(), up = true))
    }

    @Test fun invalidStackRejected() {
        assertFailsWithIllegal { StackSpec(10.0, 5.0, 5.0) }
        assertFailsWithIllegal { StackSpec(5.0, 10.0, 0.0) }
    }

    private fun assertFailsWithIllegal(block: () -> Unit) {
        try { block(); error("expected IllegalArgumentException") } catch (_: IllegalArgumentException) {}
    }
}
