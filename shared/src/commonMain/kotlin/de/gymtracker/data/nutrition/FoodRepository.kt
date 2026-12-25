package de.gymtracker.data.nutrition

import de.gymtracker.core.i18n.tr

import de.gymtracker.core.nutrition.Barcode
import de.gymtracker.core.nutrition.FoodSearch
import de.gymtracker.core.nutrition.NutrientDetails
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.data.db.dao.NutritionDao
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.ShareStatus
import kotlinx.coroutines.flow.Flow

/** Ein Treffer aus Datenbank oder eigenen Lebensmitteln. Genau eine der beiden IDs ist gesetzt. */
data class FoodItem(
    val name: String,
    val brand: String,
    val per100: Nutrients,
    val portionG: Double?,
    val foodId: Long? = null,
    val customFoodId: Long? = null,
    /** Zucker, Salz usw. pro 100 g, null bei eigenen Lebensmitteln. */
    val details: NutrientDetails? = null,
)

sealed interface BarcodeResult {
    data class Found(val item: FoodItem) : BarcodeResult
    /** Gültiger Code ohne Eintrag, z. B. um ein eigenes Lebensmittel mit diesem [barcode] anzulegen. */
    data class Unknown(val barcode: String) : BarcodeResult
    data object Invalid : BarcodeResult
}

class FoodRepository(private val foods: FoodDatabase, private val dao: NutritionDao) {

    /** Eigene Lebensmittel zuerst, dann die Datenbank. Gleiche Produkte in mehreren Packungsgrößen erscheinen einmal. */
    suspend fun search(input: String, limit: Int = 50): List<FoodItem> {
        val match = FoodSearch.matchQuery(input) ?: return emptyList()
        val text = input.trim().lowercase()
        val own = dao.customFoods().filter { it.name.lowercase().contains(text) }.map { it.toItem() }
        val found = foods.foodDao().search(match, text.replace(" ", ""), text, limit * 2)
            .distinctBy { Triple(it.name.lowercase(), it.brand.lowercase(), it.kcal) }
            .map { it.toItem() }
        return (own + found).take(limit)
    }

    /** Ein eigenes Lebensmittel mit diesem Barcode geht vor, so lassen sich falsche Datenbankwerte korrigieren. */
    suspend fun byBarcode(raw: String): BarcodeResult {
        val code = Barcode.normalize(raw) ?: return BarcodeResult.Invalid
        val item = dao.customFoodByBarcode(code)?.toItem() ?: foods.foodDao().byId(code.toLong())?.toItem()
        return item?.let { BarcodeResult.Found(it) } ?: BarcodeResult.Unknown(code)
    }

    /** Ein Datenbankeintrag über seine ID, null wenn es ihn (nach einem Datenbank-Update) nicht mehr gibt. */
    suspend fun byId(foodId: Long): FoodItem? = foods.foodDao().byId(foodId)?.toItem()

    /** Weitere Nährwerte zu Datenbankeinträgen, z. B. für die zuletzt gegessenen Lebensmittel. */
    suspend fun details(foodIds: Collection<Long>): Map<Long, NutrientDetails> =
        foods.foodDao().byIds(foodIds.distinct()).associate { it.id to it.details }

    /** Legt ein eigenes Lebensmittel an oder ändert es (id != 0). Ungültige Angaben werfen mit anzeigbarer Meldung. */
    suspend fun saveCustom(food: CustomFoodEntity): Long {
        require(food.name.isNotBlank()) { tr("Bitte gib einen Namen ein.", "Please enter a name.") }
        food.per100.problemPer100()?.let { throw IllegalArgumentException(it) }
        require(food.portionG.let { it == null || it > 0 }) { tr("Die Portion muss größer als 0 sein.", "The portion must be greater than 0.") }
        val code = food.barcode?.let { requireNotNull(Barcode.normalize(it)) { tr("Der Barcode ist ungültig.", "The barcode is invalid.") } }
        val clean = food.copy(name = food.name.trim(), barcode = code, brand = food.brand?.trim()?.takeIf { it.isNotEmpty() })
        if (clean.id == 0L) return dao.insertCustomFood(clean)
        dao.updateCustomFood(clean)
        return clean.id
    }

    fun observeCustom(): Flow<List<CustomFoodEntity>> = dao.observeCustomFoods()

    suspend fun deleteCustom(id: Long) = dao.deleteCustomFood(id)

    /** Stellt einen gelöschten Eintrag mit derselben ID und demselben Teilen-Status wieder her (Rückgängig). */
    suspend fun restoreCustom(food: CustomFoodEntity) { dao.insertCustomFood(food) }

    /** Merkt sich am Eintrag, dass er geteilt wurde, und den Hersteller, der dabei gesendet wurde. */
    suspend fun markShared(food: CustomFoodEntity, status: ShareStatus, day: Long) =
        dao.updateCustomFood(food.copy(shareStatus = status, sharedDay = day))

    private fun FoodEntity.toItem() = FoodItem(name, brand, per100, portionG?.toDouble(), foodId = id, details = details)
    private fun CustomFoodEntity.toItem() = FoodItem(name, brand.orEmpty(), per100, portionG, customFoodId = id)
}
