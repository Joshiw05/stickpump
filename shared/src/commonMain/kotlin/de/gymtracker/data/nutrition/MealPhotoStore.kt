package de.gymtracker.data.nutrition

import de.gymtracker.core.nutrition.photo.FoodMatch
import de.gymtracker.data.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Schalter der Foto-Erkennung und die Lebensmittel, die der Nutzer für einen erkannten Namen selbst ausgewählt hat. */
class MealPhotoStore(private val prefs: KeyValueStore) {
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun setEnabled(on: Boolean) {
        prefs.edit { putBoolean(KEY_ENABLED, on) }
        _enabled.value = on
    }

    /** ID des gemerkten Datenbankeintrags. */
    fun remembered(name: String): Long? = prefs.getLong(key(name), 0L).takeIf { it != 0L }

    /** Ein Belag wird nie für das ganze Gericht gemerkt, eigene Lebensmittel haben keine Datenbank-ID. */
    fun remember(name: String, food: FoodItem) {
        val id = food.foodId ?: return
        if (FoodMatch.normalize(name).isNotEmpty() && !FoodMatch.isToppingOnly(name, food.name)) prefs.edit { putLong(key(name), id) }
    }

    fun forget(name: String) = prefs.edit { remove(key(name)) }

    private fun key(name: String) = "food_" + FoodMatch.normalize(name)

    companion object {
        const val PREFS = "meal_photo"
        private const val KEY_ENABLED = "enabled"
    }
}
