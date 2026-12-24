package de.gymtracker.data.nutrition

import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.toPrettyString
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Austauschformat für eigene Lebensmittel, mit dem sie in die mitgelieferte Datenbank übernommen werden.
 * Werte je 100 g. Enthält nur Angaben zum Lebensmittel, keine IDs und nichts aus dem Tagebuch.
 */
object FoodJson {
    const val FORMAT_VERSION = 1

    fun toJson(foods: List<CustomFoodEntity>): String = buildJsonObject {
        put("app", "Stickpump")
        put("type", "custom-foods")
        put("formatVersion", FORMAT_VERSION)
        putJsonArray("foods") {
            foods.forEach { f ->
                addJsonObject {
                    put("name", f.name)
                    put("brand", f.brand)
                    put("kcal", f.per100.kcal)
                    put("proteinG", f.per100.proteinG)
                    put("carbsG", f.per100.carbsG)
                    put("fatG", f.per100.fatG)
                    put("portionG", f.portionG)
                    put("barcode", f.barcode)
                }
            }
        }
    }.toPrettyString()
}
