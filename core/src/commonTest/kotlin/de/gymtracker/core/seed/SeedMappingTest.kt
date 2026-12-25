package de.gymtracker.core.seed

import de.gymtracker.core.model.Equipment
import de.gymtracker.core.model.ExerciseCategory
import de.gymtracker.core.model.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

class SeedMappingTest {

    private fun seed(
        name: String,
        primary: List<String>,
        secondary: List<String> = emptyList(),
        equipment: String? = "barbell",
        category: String? = "strength",
    ) = SeedExercise("id_$name", name, "push", "compound", equipment, category, primary, secondary, listOf(" Step 1 ", "Step 2"), listOf("x/0.webp"))

    @Test
    fun `maps basic fields and trims instructions`() {
        val m = SeedMapping.map(seed("Barbell Bench Press", listOf("chest"), listOf("triceps", "shoulders")))
        assertEquals(listOf(Muscle.CHEST), m.primary)
        assertEquals(listOf(Muscle.TRICEPS, Muscle.FRONT_DELTS), m.secondary)
        assertEquals("Step 1\nStep 2", m.instructions)
        assertEquals(Equipment.BARBELL, m.equipment)
    }

    @Test
    fun `press maps shoulders to front delts`() {
        assertEquals(Muscle.FRONT_DELTS, SeedMapping.deltoid("Barbell Shoulder Press"))
        assertEquals(Muscle.FRONT_DELTS, SeedMapping.deltoid("Front Dumbbell Raise"))
    }

    @Test
    fun `lateral raises map to side delts`() {
        assertEquals(Muscle.SIDE_DELTS, SeedMapping.deltoid("Cable Seated Lateral Raise"))
        assertEquals(Muscle.SIDE_DELTS, SeedMapping.deltoid("Dumbbell One-Arm Upright Row"))
    }

    @Test
    fun `rear delt movements map to rear delts`() {
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("Face Pull"))
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("Cable Rear Delt Fly"))
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("Bent Over Dumbbell Rear Delt Raise With Head On Bench"))
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("External Rotation with Band"))
    }

    @Test
    fun `chest flyes and crossovers map shoulders to front delts`() {
        assertEquals(Muscle.FRONT_DELTS, SeedMapping.deltoid("Cable Crossover"))
        assertEquals(Muscle.FRONT_DELTS, SeedMapping.deltoid("Incline Dumbbell Flyes"))
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("Reverse Machine Flyes"))
        assertEquals(Muscle.REAR_DELTS, SeedMapping.deltoid("Back Flyes - With Bands"))
    }

    @Test
    fun `every hammer curl variant counts forearms and butterfly counts front delts`() {
        assertEquals(listOf(Muscle.FOREARMS), SeedMapping.map(seed("Incline Hammer Curls", listOf("biceps"), emptyList())).secondary)
        assertEquals(listOf(Muscle.FOREARMS), SeedMapping.map(seed("Alternate Hammer Curl", listOf("biceps"), listOf("forearms"))).secondary)
        assertEquals(listOf(Muscle.FRONT_DELTS), SeedMapping.map(seed("Butterfly", listOf("chest"), emptyList())).secondary)
    }

    @Test
    fun `muscle is never primary and secondary at once`() {
        val m = SeedMapping.map(seed("Row", listOf("lats", "biceps"), listOf("biceps", "middle back")))
        assertEquals(listOf(Muscle.UPPER_BACK), m.secondary)
    }

    @Test
    fun `equipment mapping`() {
        assertEquals(Equipment.BODYWEIGHT, SeedMapping.equipment("body only", "Push-Up"))
        assertEquals(Equipment.EZ_BAR, SeedMapping.equipment("e-z curl bar", "Curl"))
        assertEquals(Equipment.SMITH_MACHINE, SeedMapping.equipment("barbell", "Smith Machine Squat"))
        assertEquals(Equipment.OTHER, SeedMapping.equipment(null, "X"))
        assertEquals(Equipment.OTHER, SeedMapping.equipment("foam roll", "X"))
    }

    @Test
    fun `power categories are not strength`() {
        assertEquals(ExerciseCategory.STRENGTH, SeedMapping.category("powerlifting"))
        assertEquals(ExerciseCategory.OTHER, SeedMapping.category("olympic weightlifting"))
        assertEquals(ExerciseCategory.OTHER, SeedMapping.category("strongman"))
        assertEquals(ExerciseCategory.CARDIO, SeedMapping.category("cardio"))
    }
}
