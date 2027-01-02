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
        assertEquals("Kurzhantel · Enger Griff", place("Schrägbankdrücken mit Kurzhanteln – enger Griff", Equipment.DUMBBELL).option)
        // Beim Bankdrücken ist er eine Griffweite.
        val close = place("Drücken mit Kurzhanteln – enger Griff", Equipment.DUMBBELL)
        assertEquals("Kurzhantel" to Grip(GripWidth.NARROW), close.option to close.grip)
        // Dieselbe Übung unter zwei Namen ist eine Ausführung, unabhängig von der Reihenfolge der Zusätze.
        assertEquals(place("Guillotine-Bankdrücken mit Langhantel", Equipment.BARBELL).option, place("Bankdrücken zum Hals mit Langhantel (Neck Press)", Equipment.BARBELL).option)
        assertEquals("Langhantel · Lange Stange · Einarmig", place("Vorgebeugtes einarmiges Rudern mit Langstange", Equipment.BARBELL).option)
        assertEquals("Langhantel · Lange Stange · Einarmig", place("Einarmiges Rudern mit langer Stange", Equipment.BARBELL).option)
        assertEquals("Langhantel", ExerciseTypes.implementOf("Langhantel · Band"))
        assertEquals("Band", ExerciseTypes.implementOf("Band · Pull-Through"))
    }

    @Test fun similarExercisesShareTheirTypeButLookalikesDoNot() {
        assertEquals("spider_curl", place("Curl mit Kurzhanteln bäuchlings auf der Schrägbank", Equipment.DUMBBELL).typeKey)
        assertEquals("incline_curl", place("Schrägbank-Curl für den inneren Bizeps", Equipment.DUMBBELL).typeKey)
        assertEquals("rear_delt_row", place("Rudern hintere Schulter am Kabelzug mit Seil", Equipment.CABLE).typeKey)
        assertEquals("tbar", place("T-Bar-Rudern mit Griff", Equipment.BARBELL).typeKey)
        assertEquals("tbar", place("Gym80 · T-Bar-Rudern (4018)", Equipment.MACHINE, "tbar").typeKey)
        assertEquals("leg_pull_in" to "Auf der Bank", place("Beine anziehen auf flacher Bank", Equipment.BODYWEIGHT).let { it.typeKey to it.option })
        // Klingen ähnlich, trainieren aber Bauch statt Gesäß und Latissimus statt Trizeps.
        assertEquals("reverse_crunch", place("Beckenheben mit gebeugten Knien", Equipment.BODYWEIGHT).typeKey)
        assertEquals("straight_arm_pulldown", place("Gestrecktes Latziehen auf der Schrägbank", Equipment.CABLE).typeKey)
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
