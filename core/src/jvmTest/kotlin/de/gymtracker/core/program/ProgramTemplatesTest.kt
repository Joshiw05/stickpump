package de.gymtracker.core.program

import org.json.JSONArray
import kotlin.test.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgramTemplatesTest {
    private val seedIds: Set<String> by lazy {
        val arr = JSONArray(File("../app/src/main/assets/exercises.json").readText())
        (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }.toSet()
    }

    @Test
    fun allReferencedExercisesExistInSeed() {
        for (t in ProgramTemplates.ALL) {
            val missing = t.externalIds - seedIds
            assertTrue(missing.isEmpty(), "${t.name}: unbekannte IDs $missing")
        }
    }

    @Test
    fun templatesAreValidAndMatchDaysPerWeek() {
        assertEquals(ProgramTemplates.ALL.size, ProgramTemplates.ALL.map { it.id }.toSet().size)
        for (t in ProgramTemplates.ALL) {
            t.weeks.forEach { assertEquals(t.daysPerWeek, it.days.size, t.name) }
            val file = t.toProgramFile(includeDeload = true)
            assertEquals(emptyList(), ProgramFileValidator.validate(file), t.name)
            assertNotNull(ProgramTemplates.byId(t.id))
        }
    }

    @Test
    fun noDeloadUnlessStrengthBlockAndRequested() {
        for (t in ProgramTemplates.ALL) {
            assertTrue(t.weeks.none { it.isDeload }, "${t.name}: Deload nie standardmäßig")
            assertTrue(t.toProgramFile().weeks.none { it.isDeload })
        }
        val optional = ProgramTemplates.ALL.filter { it.optionalDeload != null }
        assertEquals(listOf("strength_531_4"), optional.map { it.id })
        val block = optional.single()
        assertEquals(3, block.toProgramFile(includeDeload = false).weeks.size)
        val withDeload = block.toProgramFile(includeDeload = true)
        assertEquals(4, withDeload.weeks.size)
        assertTrue(withDeload.weeks.last().isDeload)
    }

    @Test
    fun beginnerTemplateUsesModerateEffortAndAppDefaults() {
        val t = ProgramTemplates.ALL.single { it.level == TemplateLevel.BEGINNER }
        val file = t.toProgramFile()
        val exercises = file.weeks.flatMap { w -> w.days.flatMap { it.exercises } }
        assertTrue(exercises.all { e -> e.sets.all { (it.targetRir ?: 0) >= 2 } }, "Anfänger mit Abstand zum Versagen")
        assertTrue(exercises.all { it.restSeconds == PlanDefaults.MANUAL.restSeconds && it.progressionRule == PlanDefaults.MANUAL.progression.name })
        assertTrue(exercises.none { it.exercise.externalId == "Barbell_Deadlift" }, "keine schweren Langhantel-Grundübungen")
    }

    @Test
    fun strengthWaveRepsPerWeek() {
        val block = ProgramTemplates.byId("strength_531_4")!!
        val squat = block.weeks.map { w -> w.days.first().exercises.first() }
        assertEquals(listOf(listOf(5, 5, 5), listOf(3, 3, 3), listOf(5, 3, 1)), squat.map { e -> e.sets.map { it.repsMin } })
        assertEquals(1, squat[2].sets.last().targetRir)
        assertNull(ProgramTemplates.byId("gibt-es-nicht"))
    }
}
