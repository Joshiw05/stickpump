package de.gymtracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.gymtracker.data.db.entity.CalorieTargetEntity
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.FoodEntryEntity
import de.gymtracker.data.db.entity.MealTemplateEntity
import de.gymtracker.data.db.entity.MealTemplateItemEntity
import de.gymtracker.data.db.entity.MealTemplateWithItems
import kotlinx.coroutines.flow.Flow

data class DayKcal(val day: Long, val kcal: Double)

@Dao
interface NutritionDao {
    @Insert suspend fun insertEntry(entry: FoodEntryEntity): Long
    @Insert suspend fun insertEntries(entries: List<FoodEntryEntity>): List<Long>
    @Update suspend fun updateEntry(entry: FoodEntryEntity)
    @Query("DELETE FROM food_entry WHERE id = :id") suspend fun deleteEntry(id: Long)
    @Query("DELETE FROM food_entry WHERE id IN (:ids)") suspend fun deleteEntries(ids: List<Long>)

    @Query("SELECT * FROM food_entry WHERE day = :day ORDER BY meal, id")
    suspend fun entriesOn(day: Long): List<FoodEntryEntity>

    @Query("SELECT * FROM food_entry WHERE day = :day ORDER BY meal, id")
    fun observeDay(day: Long): Flow<List<FoodEntryEntity>>

    @Query("SELECT day, SUM(kcal * amountG / 100) AS kcal FROM food_entry WHERE day >= :fromDay GROUP BY day ORDER BY day")
    suspend fun kcalPerDay(fromDay: Long): List<DayKcal>

    /** Zuletzt gegessene Lebensmittel, je Name nur der neueste Eintrag. */
    @Query("SELECT * FROM food_entry WHERE id IN (SELECT MAX(id) FROM food_entry GROUP BY name) ORDER BY id DESC LIMIT :limit")
    suspend fun recentEntries(limit: Int): List<FoodEntryEntity>

    @Transaction
    @Query("SELECT * FROM meal_template ORDER BY name COLLATE NOCASE")
    fun observeTemplates(): Flow<List<MealTemplateWithItems>>

    @Transaction
    @Query("SELECT * FROM meal_template WHERE id = :id")
    suspend fun template(id: Long): MealTemplateWithItems?

    @Insert suspend fun insertTemplate(template: MealTemplateEntity): Long
    @Insert suspend fun insertTemplateItems(items: List<MealTemplateItemEntity>)

    /** Vorlage und Zutaten zusammen, damit nie eine leere Vorlage übrig bleibt. */
    @Transaction
    suspend fun insertTemplateWithItems(template: MealTemplateEntity, items: List<MealTemplateItemEntity>): Long {
        val id = insertTemplate(template)
        insertTemplateItems(items.map { it.copy(templateId = id) })
        return id
    }

    @Query("DELETE FROM meal_template WHERE id = :id") suspend fun deleteTemplate(id: Long)

    @Insert suspend fun insertCustomFood(food: CustomFoodEntity): Long
    @Update suspend fun updateCustomFood(food: CustomFoodEntity)
    @Query("DELETE FROM custom_food WHERE id = :id") suspend fun deleteCustomFood(id: Long)

    @Query("SELECT * FROM custom_food ORDER BY name COLLATE NOCASE")
    suspend fun customFoods(): List<CustomFoodEntity>

    @Query("SELECT * FROM custom_food ORDER BY name COLLATE NOCASE")
    fun observeCustomFoods(): Flow<List<CustomFoodEntity>>

    @Query("SELECT * FROM custom_food WHERE barcode = :barcode ORDER BY id DESC LIMIT 1")
    suspend fun customFoodByBarcode(barcode: String): CustomFoodEntity?

    @Insert suspend fun insertTarget(target: CalorieTargetEntity): Long

    @Query("SELECT * FROM calorie_target ORDER BY id DESC LIMIT 1")
    fun observeTarget(): Flow<CalorieTargetEntity?>

    /** Ziel, das am [day] galt. Für Tage vor der Einrichtung das erste. */
    @Query("SELECT * FROM calorie_target ORDER BY day <= :day DESC, CASE WHEN day <= :day THEN id ELSE -id END DESC LIMIT 1")
    fun observeTargetOn(day: Long): Flow<CalorieTargetEntity?>

    @Query("SELECT * FROM calorie_target ORDER BY id DESC LIMIT 1")
    suspend fun latestTarget(): CalorieTargetEntity?

    @Query("SELECT MAX(day) FROM calorie_target WHERE source IN ('COACH', 'COACH_KEPT')")
    suspend fun lastCheckInDay(): Long?
}
