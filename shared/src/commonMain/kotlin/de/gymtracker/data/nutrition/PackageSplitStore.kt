package de.gymtracker.data.nutrition

import de.gymtracker.core.nutrition.PackageSplit
import de.gymtracker.data.KeyValueStore

/** Eine gemerkte Aufteilung: [packageG] Gramm in [pieces] gleichen Teilen. */
data class SavedSplit(val packageG: Double, val pieces: Int) {
    val pieceG: Double get() = packageG / pieces
}

/** Merkt sich je Lebensmittel, in wie viele Teile seine Packung geteilt ist (ein Schlüssel je Lebensmittel, Wert "750.0/20"). */
class PackageSplitStore(private val prefs: KeyValueStore) {
    fun get(food: FoodItem): SavedSplit? = key(food.foodId, food.customFoodId)?.let { decode(prefs.getString(it, null)) }

    /** Ohne [split] wird die gemerkte Aufteilung gelöscht. */
    fun set(food: FoodItem, split: SavedSplit?) {
        val key = key(food.foodId, food.customFoodId) ?: return
        prefs.edit { if (split == null) remove(key) else putString(key, "${split.packageG}/${split.pieces}") }
    }

    /** Aus einem Datenbankeintrag wurde ein eigenes Lebensmittel (Nährwerte angepasst): Die Aufteilung gilt weiter. */
    fun copyToCustom(foodId: Long, customFoodId: Long) {
        val saved = prefs.getString("$foodId", null) ?: return
        prefs.edit { putString("c$customFoodId", saved) }
    }

    companion object {
        const val PREFS = "package_split"
        val KEY = Regex("c?\\d{1,18}")

        private fun key(foodId: Long?, customFoodId: Long?) = foodId?.toString() ?: customFoodId?.let { "c$it" }

        fun decode(value: String?): SavedSplit? {
            val parts = value?.split('/')?.takeIf { it.size == 2 } ?: return null
            val packageG = parts[0].toDoubleOrNull()
            val pieces = parts[1].toIntOrNull()
            return if (PackageSplit.pieceGrams(packageG, pieces) != null) SavedSplit(packageG!!, pieces!!) else null
        }
    }
}
