package de.gymtracker.data.seed

import de.gymtracker.data.AssetSource
import de.gymtracker.data.machines.MachineCatalog
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Jeder deutsche Ausführungshinweis der Geräte hat eine englische Fassung (`machine_instructions_en.json`). */
class MachineInstructionsEnTest {
    private val assets = AssetSource { File("src/main/assets/$it").readText() }

    @Test fun everyMachineStepHasAnEnglishText() {
        val en = MachineInstructionsEn.load(assets)
        val steps = MachineCatalog(assets).seeds.flatMap { it.instructions }.toSet()
        assertTrue(steps.size > 200, "Katalog nicht gelesen")
        val missing = steps - en.keys
        assertTrue(missing.isEmpty(), "Ohne englischen Text: $missing")
        assertEquals(steps, en.keys, "Überzählige Einträge in machine_instructions_en.json")
        assertTrue(en.values.none { it.isBlank() })
    }
}
