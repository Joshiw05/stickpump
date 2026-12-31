package de.gymtracker.core.catalog

import de.gymtracker.core.model.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ExerciseTypesTest {
    private fun place(name: String, e: Equipment, pattern: String? = null, cable: Boolean = false, seed: Boolean = true) =
        ExerciseTypes.place(name, e, pattern, cable, seed)

    @Test fun typeNamesAreUniqueInBothLanguages() {
        for (names in listOf(ExerciseTypes.allNames.map { it.first }, ExerciseTypes.allNames.map { it.second })) {
            assertEquals(emptyMap(), names.groupingBy { it.lowercase() }.eachCount().filterValues { it > 1 })
        }
    }

    @Test fun freeWeightsAndMachinesAreDifferentTypes() {
        val bench = place("Bankdrücken mit Langhantel – enger Griff", Equipment.BARBELL)
        val smith = place("Bankdrücken an der Multipresse", Equipment.SMITH_MACHINE)
        val press = place("Hoist · Brustpresse (RS-2301)", Equipment.MACHINE, "hoist_chest_press")
        assertEquals("bench", bench.typeKey)
        assertEquals("bench", smith.typeKey)
        assertEquals("Multipresse", smith.option)
        assertEquals("chest_press", press.typeKey)
        assertEquals(3, listOf(press.typeKey, place("Schrägbank", Equipment.MACHINE, "incline_press").typeKey, place("Negativ", Equipment.MACHINE, "decline_press").typeKey).distinct().size)
    }

    @Test fun gripIsReadFromTheNameAndOnlyOfferedWhereItMakesSense() {
        val p = place("Hoist · Latziehen – enger Untergriff (RPL-5201)", Equipment.MACHINE, "hoist_plate_pulldown")
        assertEquals(Grip(GripWidth.NARROW, GripHold.UNDER), p.grip)
        assertEquals("Hoist · Latziehen (RPL-5201)", p.brand)
        assertEquals(GripAxes.NONE, place("Beinpresse", Equipment.MACHINE, "leg_press").axes)
        assertEquals(GripAxes.NONE, place("Hoist · Brustpresse (RS-2301)", Equipment.MACHINE, "hoist_chest_press").axes)
        assertTrue(GripHandle.MAG in place("Gym80 · Latzugstation (4116)", Equipment.MACHINE, "pulldown", cable = true).axes.handles)
        // Griff ohne eigene Auswahl bleibt als Ausführung sichtbar.
        assertEquals("Kurzhantel · Enger Griff", place("Drücken mit Kurzhanteln – enger Griff", Equipment.DUMBBELL).option)
    }

    @Test fun ownExercisesFindTheirType() {
        assertEquals("rear_delt" to "", place("Reverse Butterfly", Equipment.MACHINE, "rear_delt", seed = false).let { it.typeKey to it.option })
        assertEquals("curl" to "Kurzhantel · Einarmig", place("Bizepscurl – Einarmig", Equipment.DUMBBELL, seed = false).let { it.typeKey to it.option })
        assertEquals("curl" to "Kurzhantel · Einarmig", place("Biceps curl – Single-arm", Equipment.DUMBBELL, seed = false).let { it.typeKey to it.option })
        assertNotEquals("", place("Mein Rudergerät", Equipment.MACHINE, "row_seated", seed = false).option)
    }

    @Test fun variantIdKeepsSourceAndGrip() {
        val g = Grip(GripWidth.WIDE, null, GripHandle.V_BAR)
        val id = VariantId.of("machine:abc#1", g)
        assertEquals("machine:abc#1", VariantId.source(id))
        assertEquals(g, VariantId.grip(id))
        assertEquals("machine:abc#1", VariantId.source(VariantId.of(id, Grip.NONE)))
        assertEquals(null, VariantId.grip("Barbell_Curl"))
    }
}
