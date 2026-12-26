package de.gymtracker.core.nutrition.photo

import de.gymtracker.core.nutrition.photo.FoodMatch.Detected
import de.gymtracker.core.nutrition.photo.FoodMatch.Target

/**
 * Das Modell übergeht Zahlen und Kleinigkeiten aus dem Hinweis oft ("3 Klöße" blieb bei 200 g, "mit Honig" fehlte ganz).
 * Was eindeutig dasteht, setzt deshalb die App um: Anzahl mal Stückgewicht, Gramm, "ohne ..." und Zutaten, die man nicht sieht.
 */
object HintRules {
    private val numbers = mapOf("zwei" to 2, "drei" to 3, "vier" to 4, "fünf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9, "zehn" to 10)
    private val separator = Regex("[,;+&\\n]|(?<!\\p{L})(?=ohne(?!\\p{L}))|(?<!\\p{L})(?:und|mit|plus|dazu|sowie)(?!\\p{L})", RegexOption.IGNORE_CASE)
    private val amount = Regex("(?<![\\d.,])(\\d{1,4})(?![\\d.,])\\s*(gramm|g|ml|x|stück|stk|cm|kcal|%|kg|l)?(?!\\p{L})", RegexOption.IGNORE_CASE)
    /** Sagen nicht, welches Lebensmittel gemeint ist. Meist steht es unter genauerem Namen schon in der Liste. */
    private val vague = setOf("käse", "sosse", "sauce", "dip", "wurst", "belag", "gewürz", "gewürze", "kräuter", "aufschnitt")
    /** Mehr wiegt keine Zutat, die man auf dem Foto übersieht. */
    private const val MAX_HIDDEN_G = 30

    fun apply(rows: List<Detected>, hint: String, aliases: Map<String, Target>): List<Detected> {
        var result = rows
        for (raw in hint.split(separator)) {
            val part = numbers.entries.fold(raw.trim()) { acc, (word, n) -> acc.replace(Regex("(?<!\\p{L})$word(?!\\p{L})", RegexOption.IGNORE_CASE), "$n") }
            val without = part.startsWith("ohne", ignoreCase = true)
            val found = amount.findAll(part).toList()
            val name = part.replace(amount, " ").let { if (without) it.drop(4) else it }.trim()
            if (name.none { it.isLetter() }) continue
            val target = FoodMatch.find(name, aliases)?.target
            val row = result.firstOrNull { sameFood(it.name, name, target, aliases) }
            if (without) { if (row != null) result = result - row; continue }
            val unit = found.singleOrNull()?.groupValues?.get(2)?.lowercase()
            val value = found.singleOrNull()?.groupValues?.get(1)?.toInt() ?: 0
            // Das Stückgewicht der Pizza ist ein Achtel, "2 Pizzen" sind aber ganze.
            val piece = target?.pieceG?.takeIf { it > 0 && value in 2..20 && unit in listOf("", "x", "stück", "stk") && !name.contains("pizz", ignoreCase = true) }
            if (row != null) {
                val changed = when {
                    unit in listOf("g", "gramm", "ml") && value > 0 -> row.copy(grams = value.coerceAtMost(3000), note = "Menge aus deinem Hinweis")
                    piece != null -> row.copy(grams = value * piece, note = "$value Stück aus deinem Hinweis, je $piece g")
                    else -> row
                }
                result = result.map { if (it === row) changed else it }
            } else if (target != null && FoodMatch.find(name, aliases)?.exact == true && target.portionG <= MAX_HIDDEN_G && FoodMatch.normalize(name) !in vague &&
                result.isNotEmpty() && result.none { FoodMatch.isDish(it.name) }) {
                val grams = if (unit in listOf("g", "gramm", "ml") && value > 0) value else target.portionG
                result = result + Detected(name, grams.coerceIn(1, 3000), "Aus deinem Hinweis ergänzt, Menge geschätzt".takeIf { grams == target.portionG } ?: "Aus deinem Hinweis ergänzt")
            }
        }
        return result
    }

    private fun sameFood(row: String, name: String, target: Target?, aliases: Map<String, Target>): Boolean {
        if (target != null && FoodMatch.find(row, aliases)?.target?.foodId == target.foodId) return true
        val rowWords = FoodMatch.normalize(row.split(',')[0]).split(' ')
        // "Klößen" steckt in "Kartoffelklöße": Beugung am Ende zählt nicht.
        return FoodMatch.normalize(name).split(' ').filter { it.length >= 4 }.any { w -> stem(w).let { s -> rowWords.any { stem(it).endsWith(s) } } }
    }

    private fun stem(word: String) = if (word.length > 5) word.removeSuffix("n").removeSuffix("e") else word
}
