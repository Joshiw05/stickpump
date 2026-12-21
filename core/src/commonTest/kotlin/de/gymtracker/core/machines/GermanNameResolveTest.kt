package de.gymtracker.core.machines

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import kotlin.test.Test
import kotlin.test.assertEquals

class GermanNameResolveTest {
    private fun id(name: String, eq: Equipment) = MotionResolver.resolve(name, eq, ExerciseCategory.STRENGTH).id

    @Test fun germanOnlyNamesFindTheirPattern() {
        assertEquals("lateral_raise_cable", id("Seitheben einarmig am Kabelzug", Equipment.CABLE))
        assertEquals("lateral_raise_cable", id("Seitheben einarmig am Kabelzug", Equipment.OTHER))
        assertEquals("pulldown", id("Latziehen – weiter Griff", Equipment.CABLE))
        assertEquals("cable_row", id("Rudern sitzend am Kabelzug", Equipment.CABLE))
        assertEquals("row_seated", id("Rudern an der Maschine", Equipment.MACHINE))
    }

    @Test fun cableLateralRaiseIsOneArmed() {
        val spec = MotionLibrary.all.getValue("lateral_raise_cable")
        assertEquals(LimbMode.SINGLE, spec.limbMode)
        assertEquals(MotionView.FRONT, spec.view)
    }
}
