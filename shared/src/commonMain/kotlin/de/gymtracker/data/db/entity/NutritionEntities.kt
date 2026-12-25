package de.gymtracker.data.db.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import de.gymtracker.core.health.PhaseType
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients

/**
 * Ein gegessenes Lebensmittel. Name und Nährwerte ([per100], je 100 g bzw. ml) werden kopiert, damit der Verlauf
 * gleich bleibt, wenn sich die Lebensmitteldatenbank ändert oder ein eigenes Lebensmittel gelöscht wird.
 */
@Entity(tableName = "food_entry", indices = [Index("day")])
data class FoodEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Epoch-Tag in der Zeitzone des Geräts beim Eintragen. */
    val day: Long,
    val meal: Meal,
    val name: String,
    val amountG: Double,
    @Embedded val per100: Nutrients,
    /** Eintrag in der Lebensmitteldatenbank, null bei eigenen Lebensmitteln und freien Einträgen. */
    val foodId: Long? = null,
    val customFoodId: Long? = null,
)

/** Eigenes Lebensmittel, optional mit Barcode ([de.gymtracker.core.nutrition.Barcode.normalize]). */
@Entity(tableName = "custom_food", indices = [Index("barcode")])
data class CustomFoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @Embedded val per100: Nutrients,
    val portionG: Double? = null,
    val barcode: String? = null,
    /** Hersteller wie auf der Verpackung, bei Open Food Facts die Marke. Zum Teilen nötig. */
    val brand: String? = null,
    /** Ergebnis des Teilens mit Open Food Facts, null = noch nicht geteilt. */
    val shareStatus: ShareStatus? = null,
    /** Tag des Teilens (Epoch-Tag). */
    val sharedDay: Long? = null,
)

/** Was beim Teilen mit Open Food Facts herauskam. */
enum class ShareStatus {
    /** Von dieser App neu angelegt. */
    CREATED,
    /** Gab es bei Open Food Facts schon. */
    EXISTS,
}

enum class TargetSource {
    /** Aus der Formel, bei Einrichtung oder geändertem Ziel. */
    SETUP,
    /** Bestätigter Vorschlag des Coachs. */
    COACH,
    /** Check-in ohne Änderung: Ziel passt oder der Vorschlag wurde abgelehnt. */
    COACH_KEPT,
}

/** Tagesziel ab [day]. Die neueste Zeile gilt, ältere bleiben für den Verlauf. */
@Entity(tableName = "calorie_target", indices = [Index("day")])
data class CalorieTargetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val goal: PhaseType,
    /** Tag, an dem das aktuelle Ziel (abnehmen, halten, aufbauen) begann. */
    val goalSinceDay: Long,
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val maintenanceKcal: Int,
    val source: TargetSource,
)

/** Vorlage für eine Mahlzeit, zum Beispiel "Mein Shake". Die Zutaten stehen in [MealTemplateItemEntity]. */
@Entity(tableName = "meal_template")
data class MealTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

/** Zutat einer Vorlage. Name und Nährwerte werden wie bei [FoodEntryEntity] kopiert, die Vorlage bleibt also stabil. */
@Entity(
    tableName = "meal_template_item",
    foreignKeys = [ForeignKey(entity = MealTemplateEntity::class, parentColumns = ["id"], childColumns = ["templateId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("templateId")],
)
data class MealTemplateItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val name: String,
    val amountG: Double,
    @Embedded val per100: Nutrients,
    val foodId: Long? = null,
    val customFoodId: Long? = null,
)

data class MealTemplateWithItems(
    @Embedded val template: MealTemplateEntity,
    @Relation(parentColumn = "id", entityColumn = "templateId") val items: List<MealTemplateItemEntity>,
) {
    /** Summe aller Zutaten bei einfacher Menge. */
    val total: Nutrients get() = items.fold(Nutrients()) { sum, i -> sum + i.per100.forAmount(i.amountG) }
}
