package de.gymtracker.core.workout

import de.gymtracker.core.generator.Alternatives
import de.gymtracker.core.generator.CandidateExercise
import de.gymtracker.core.gym.GymLoadSpec
import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.Mechanic
import de.gymtracker.core.model.Muscle
import de.gymtracker.core.progression.GymLoadGrid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionToolsTest {
    private val barbell = GymLoadGrid(Equipment.BARBELL, GymLoadSpec())

    @Test fun warmupRampForBarbell() {
        val w = WarmupCalculator.plan(100.0, Equipment.BARBELL, true, barbell, alreadyWarm = false)
        assertEquals(listOf(40.0, 60.0, 75.0, 90.0), w.map { it.weightKg })
        assertEquals(listOf(8, 5, 3, 1), w.map { it.reps })
        val light = WarmupCalculator.plan(60.0, Equipment.BARBELL, true, barbell, alreadyWarm = false)
        assertEquals(listOf(25.0, 35.0, 47.5), light.map { it.weightKg }, "jeweils der nächste ladbare Wert")
        assertTrue(light.all { it.weightKg < 60.0 * 0.95 })
    }

    @Test fun warmupSkipsDuplicatesAndTooClose() {
        // 30 kg Arbeitsgewicht: 40 % und 60 % ergeben beide die Stange (20), 80 % = 25 liegt unter 27
        val w = WarmupCalculator.plan(30.0, Equipment.BARBELL, true, barbell, false)
        assertEquals(listOf(20.0, 25.0), w.map { it.weightKg })
        // Stange allein: nichts zu tun
        assertTrue(WarmupCalculator.plan(20.0, Equipment.BARBELL, true, barbell, false).isEmpty())
    }

    @Test fun smartWarmupReducesWhenMuscleAlreadyWarm() {
        val warm = WarmupCalculator.plan(100.0, Equipment.BARBELL, true, barbell, alreadyWarm = true)
        assertEquals(listOf(65.0), warm.map { it.weightKg })
        assertEquals(4, warm.single().reps)
        assertTrue(WarmupCalculator.plan(40.0, Equipment.DUMBBELL, false, GymLoadGrid(Equipment.DUMBBELL, GymLoadSpec()), true).isEmpty())
        val iso = WarmupCalculator.plan(40.0, Equipment.CABLE, false, GymLoadGrid(Equipment.CABLE, GymLoadSpec()), false)
        assertEquals(listOf(20.0), iso.map { it.weightKg })
    }

    @Test fun warmupNoneForBodyweightOrZero() {
        assertTrue(WarmupCalculator.plan(0.0, Equipment.BARBELL, true, barbell, false).isEmpty())
        assertTrue(WarmupCalculator.plan(10.0, Equipment.BODYWEIGHT, true, barbell, false).isEmpty())
    }

    @Test fun dropSetsStepDownOnGrid() {
        assertEquals(listOf(80.0), DropSets.plan(100.0, barbell))
        assertEquals(listOf(80.0, 62.5), DropSets.plan(100.0, barbell, count = 2), "64 kg sind nicht ladbar → 62,5")
        val db = GymLoadGrid(Equipment.DUMBBELL, GymLoadSpec(dumbbellStepKg = 2.0))
        assertEquals(listOf(18.0), DropSets.plan(24.0, db)) // 19,2 → 18
        assertEquals(listOf(2.0), DropSets.plan(2.5, db), "ganz unten: eine Stufe tiefer, wenn möglich")
        assertTrue(DropSets.plan(0.0, barbell).isEmpty())
        // Am untersten Wert ist kein weiterer Drop möglich
        assertTrue(DropSets.plan(20.0, barbell).isEmpty(), "unter der Stange gibt es nichts")
    }

    @Test fun supersetAlternatesAndRestsAfterRound() {
        fun m(a: Int, b: Int, planned: Int = 3) = listOf(SupersetMember(1, a, planned), SupersetMember(2, b, planned))
        // A fertig mit Satz 1, B hat noch keinen → weiter mit B ohne Pause
        assertEquals(SupersetStep(2, false), Superset.afterSet(m(1, 0), 1))
        // B fertig mit Satz 1 → Runde komplett: Pause, danach A
        assertEquals(SupersetStep(1, true), Superset.afterSet(m(1, 1), 2))
        // Letzte Runde beendet → nichts mehr offen, Pause trotzdem
        assertEquals(SupersetStep(null, true), Superset.afterSet(m(3, 3), 2))
        // Unterschiedliche Satzzahlen: B hat nur 2 Sätze, in Runde 3 wird B übersprungen
        val uneven = listOf(SupersetMember(1, 3, 3), SupersetMember(2, 2, 2))
        assertEquals(SupersetStep(null, true), Superset.afterSet(uneven, 1))
        // Einzelne Übung / unbekannte ID verhält sich wie normaler Satz
        assertEquals(SupersetStep(null, true), Superset.afterSet(listOf(SupersetMember(1, 1, 3)), 1))
        assertEquals(SupersetStep(null, true), Superset.afterSet(m(1, 0), 99))
    }

    @Test fun supersetThreeExercises() {
        val g = listOf(SupersetMember(1, 1, 2), SupersetMember(2, 0, 2), SupersetMember(3, 0, 2))
        assertEquals(SupersetStep(2, false), Superset.afterSet(g, 1))
        val g2 = listOf(SupersetMember(1, 1, 2), SupersetMember(2, 1, 2), SupersetMember(3, 0, 2))
        assertEquals(SupersetStep(3, false), Superset.afterSet(g2, 2))
        val g3 = listOf(SupersetMember(1, 1, 2), SupersetMember(2, 1, 2), SupersetMember(3, 1, 2))
        assertEquals(SupersetStep(1, true), Superset.afterSet(g3, 3))
    }

    @Test fun cardioMath() {
        assertEquals(10.4, CardioMath.speedKmh(1800, 5200.0)!!, 0.01)
        assertEquals(346, CardioMath.paceSecondsPerKm(1800, 5200.0))
        assertEquals("5:46 min/km", CardioMath.formatPace(346))
        assertNull(CardioMath.speedKmh(0, 5000.0))
        assertNull(CardioMath.paceSecondsPerKm(600, null))
        assertEquals("30 min · 5,2 km · 5:46 min/km", CardioMath.summary("Laufen", 1800, 5200.0))
        assertEquals("45 min · 20,0 km · 26,7 km/h", CardioMath.summary("Radfahren", 2700, 20000.0))
        assertEquals("20 min", CardioMath.summary("Rudern", 1200, null))
        assertEquals("30 min · 5,0 km · 10,0 km/h · 2,5 % Steigung · 320 kcal", CardioMath.summary("Laufband", 1800, 5000.0, 2.5, 320))
        assertEquals("Laufband", CardioMath.activityOf("Walking_Treadmill", "Gehen (Laufband)"))
        assertEquals("Mein Gerät", CardioMath.activityOf(null, "Mein Gerät"))
        assertTrue(CardioMath.hasIncline("Laufband"))
        assertFalse(CardioMath.hasIncline("Laufen"))
        assertEquals(5.2, CardioMath.parsePositive("5,2"))
        assertNull(CardioMath.parsePositive("0"))
        assertNull(CardioMath.parsePositive("abc"))
    }

    private fun ex(id: Long, ext: String?, eq: Equipment, mech: Mechanic, vararg primary: Muscle) =
        CandidateExercise(id, ext, "E$id", eq, mech, null, primary.toList(), emptyList())

    @Test fun alternativesPreferSimilarMovementAndAvailableEquipment() {
        val bench = ex(1, "Barbell_Bench_Press_-_Medium_Grip", Equipment.BARBELL, Mechanic.COMPOUND, Muscle.CHEST)
        val pool = listOf(
            bench,
            ex(2, "Dumbbell_Bench_Press", Equipment.DUMBBELL, Mechanic.COMPOUND, Muscle.CHEST),
            ex(3, "Machine_Bench_Press", Equipment.MACHINE, Mechanic.COMPOUND, Muscle.CHEST),
            ex(4, "Dumbbell_Flyes", Equipment.DUMBBELL, Mechanic.ISOLATION, Muscle.CHEST),
            ex(5, "Barbell_Curl", Equipment.BARBELL, Mechanic.ISOLATION, Muscle.BICEPS),
            ex(6, "Cable_Crossover", Equipment.CABLE, Mechanic.ISOLATION, Muscle.CHEST),
            ex(7, null, Equipment.OTHER, Mechanic.COMPOUND, Muscle.CHEST),
        )
        val alt = Alternatives.find(bench, pool, setOf(Equipment.DUMBBELL, Equipment.MACHINE, Equipment.BARBELL))
        assertEquals(listOf(2L, 3L), alt.take(2).map { it.id }.sorted())
        assertTrue(alt.none { it.id == 1L || it.id == 5L || it.id == 6L || it.id == 7L }, "nicht verfügbar oder anderer Muskel: ${alt.map { it.id }}")
        assertEquals(4L, alt.last().id, "Isolation zuletzt")
        assertTrue(Alternatives.find(bench, pool, setOf(Equipment.BARBELL)).isEmpty())
        assertEquals(1, Alternatives.find(bench, pool, Equipment.entries.toSet(), limit = 1).size)
    }
}
