package de.gymtracker.core.seed

import de.gymtracker.core.machines.MotionResolver
import de.gymtracker.core.model.Muscle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MuscleTableTest {
    private fun ids(file: String, prefix: String = "") =
        Regex("\"id\": ?\"(.*?)\"").findAll(File("../app/src/main/assets/$file").readText()).map { prefix + it.groupValues[1] }.toSet()

    @Test fun everyEntryIsAnExistingExerciseWithDistinctMuscles() {
        val known = ids("exercises.json") + ids("machines.json", "machine:")
        assertEquals(emptySet(), MuscleTable.entries.keys - known)
        MuscleTable.entries.forEach { (id, m) ->
            assertTrue(m.primary.isNotEmpty(), id)
            assertEquals(m.primary.size + m.secondary.size, (m.primary + m.secondary).toSet().size, id)
        }
    }

    /** Trapez und Unterarme arbeiten beim Ziehen mit; der Stand davor bleibt für die Umstellung vorhandener Übungen abrufbar. */
    @Test fun secondaryFocusCoversTrapsAndForearms() {
        val facePull = MuscleTable.of("Face_Pull")!!
        assertEquals(listOf(Muscle.REAR_DELTS), facePull.primary)
        assertEquals(setOf(Muscle.UPPER_BACK, Muscle.TRAPS), facePull.secondary.toSet())
        for (id in listOf("Pullups", "Wide-Grip_Lat_Pulldown", "Seated_Cable_Rows", "Bent_Over_Barbell_Row", "machine:gym80-sygnum-3040-seated-row-machine")) {
            assertTrue(MuscleTable.of(id)!!.secondary.containsAll(listOf(Muscle.TRAPS, Muscle.FOREARMS)), id)
        }
        assertTrue(Muscle.TRAPS !in MuscleTable.before("Seated_Cable_Rows")!!.secondary)
    }

    @Test fun tableWinsOverSource() {
        val squat = SeedExercise("Barbell_Squat", "Barbell Squat", null, null, "barbell", "strength", listOf("quadriceps"), listOf("calves", "hamstrings"), emptyList(), emptyList())
        val m = SeedMapping.map(squat)
        assertEquals(listOf(Muscle.QUADS), m.primary)
        assertEquals(setOf(Muscle.GLUTES, Muscle.ADDUCTORS, Muscle.LOWER_BACK), m.secondary.toSet())
        assertEquals(setOf(Muscle.CALVES, Muscle.HAMSTRINGS), SeedMapping.fromSource(squat).secondary.toSet())
    }

    /** Die Animation darf sich durch andere Hauptmuskeln nicht ändern. Ausnahmen: Der Linear Jammer ist ein Drücken, kein Seitheben; beim Crucifix hält man die Gewichte seitlich. */
    @Test fun animationsStayTheSame() {
        val text = File("../app/src/main/assets/exercises.json").readText()
        val entry = Regex("\\{\"name\":\"(.*?)\",.*?\"equipment\":(null|\"(.*?)\"),.*?\"primaryMuscles\":\\[(.*?)\\].*?\"category\":\"(.*?)\".*?\"id\":\"(.*?)\"")
        val found = entry.findAll(text).filter { it.groupValues[6] in MuscleTable.entries && "Linear_Jammer" !in it.groupValues[6] && it.groupValues[6] != "Crucifix" }.toList()
        assertTrue(found.size > 200, "nur ${found.size} erkannt")
        val changed = found.mapNotNull { m ->
            val muscles = m.groupValues[4].split(',').map { it.trim('"', ' ') }
            val seed = SeedExercise(m.groupValues[6], m.groupValues[1], null, null, m.groupValues[3].ifEmpty { null }, m.groupValues[5], muscles, emptyList(), emptyList(), emptyList())
            val (old, new) = listOf(SeedMapping.fromSource(seed), SeedMapping.map(seed)).map { MotionResolver.resolve(it.name, it.equipment, it.category, it.primary).id }
            if (old == new) null else "${seed.id}: $old -> $new"
        }
        assertEquals(emptyList(), changed)
    }
}
