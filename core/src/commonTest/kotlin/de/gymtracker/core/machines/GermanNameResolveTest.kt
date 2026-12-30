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

    @Test fun germanPressNamesDoNotFallBackToSquat() {
        assertEquals("overhead_press", id("Kurzhantel-Schulterdrücken", Equipment.DUMBBELL))
        assertEquals("overhead_press", id("Schulterdrücken sitzend", Equipment.DUMBBELL))
        assertEquals("overhead_press_standing", id("Schulterdrücken stehend", Equipment.BARBELL))
        assertEquals("shoulder_press", id("Schulterpresse", Equipment.MACHINE))
        assertEquals("bench", id("Bankdrücken", Equipment.BARBELL))
    }

    @Test fun cableLateralRaiseIsOneArmed() {
        val spec = MotionLibrary.all.getValue("lateral_raise_cable")
        assertEquals(LimbMode.SINGLE, spec.limbMode)
        assertEquals(MotionView.FRONT, spec.view)
    }
}
