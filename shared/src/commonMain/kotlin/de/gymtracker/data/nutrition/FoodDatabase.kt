package de.gymtracker.data.nutrition

import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import de.gymtracker.core.nutrition.FoodKind
import de.gymtracker.core.nutrition.NutrientDetails
import de.gymtracker.core.nutrition.Nutrients

/**
 * Lebensmittel aus `assets/foods.db` (erzeugt von `scripts/build_foods.py`), Nährwerte je 100 g bzw. 100 ml.
 * Die [id] ist bei Produkten der Barcode als Zahl, bei Grundlebensmitteln [BLS_BASE] plus BLS-Code zur Basis 36.
 */
@Entity(tableName = "food")
data class FoodEntity(
    @PrimaryKey val id: Long,
    val name: String,
    /** Leer bei Grundlebensmitteln. */
    val brand: String,
    val kcal: Int,
    val proteinTenths: Int,
    val carbsTenths: Int,
    val fatTenths: Int,
    val sugarTenths: Int?,
    val saturatedFatTenths: Int?,
    val fiberTenths: Int?,
    val saltHundredths: Int?,
    /** Position in [FoodKind]. */
    val kind: Int,
    val portionG: Int?,
    val rank: Int,
) {
    val per100: Nutrients get() = Nutrients(kcal.toDouble(), proteinTenths / 10.0, carbsTenths / 10.0, fatTenths / 10.0)
    val details: NutrientDetails
        get() = NutrientDetails(
            sugarTenths?.div(10.0), saturatedFatTenths?.div(10.0), fiberTenths?.div(10.0), saltHundredths?.div(100.0), FoodKind.entries[kind],
        )

    companion object { const val BLS_BASE = 100_000_000_000_000L }
}

@Fts4(contentEntity = FoodEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "food_fts")
data class FoodFts(val name: String, val brand: String)

@Dao
interface FoodDao {
    /**
     * [match] ist die FTS-Abfrage, [compact] die Eingabe ohne Leerzeichen: Sie findet bei Grundlebensmitteln auch Wortteile
     * und andere Schreibweisen ("Haferflocken" bei "Hafer Flocken"). Treffer, die mit dem Suchwort beginnen, stehen oben.
     */
    @Query(
        """
        SELECT * FROM food WHERE id IN (
            SELECT docid FROM food_fts WHERE food_fts MATCH :match
            UNION SELECT id FROM food WHERE id >= ${FoodEntity.BLS_BASE} AND length(:compact) > 2
                AND instr(lower(replace(name, ' ', '')), :compact) > 0
        )
        ORDER BY (name LIKE :text OR name LIKE :text || ' %' OR name LIKE :text || ',%' OR replace(name, ' ', '') LIKE :compact) DESC, rank DESC
        LIMIT :limit
        """,
    )
    suspend fun search(match: String, compact: String, text: String, limit: Int): List<FoodEntity>

    @Query("SELECT * FROM food WHERE id = :id")
    suspend fun byId(id: Long): FoodEntity?

    @Query("SELECT * FROM food WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<FoodEntity>
}

/** Nur lesend und getrennt von den Nutzerdaten, damit Sicherungen klein bleiben. */
@Database(entities = [FoodEntity::class, FoodFts::class], version = FoodDatabase.VERSION, exportSchema = true)
@ConstructedBy(FoodDatabaseConstructor::class)
abstract class FoodDatabase : RoomDatabase() {
    abstract fun foodDao(): FoodDao

    companion object {
        /** Bei neuen Daten zusammen mit `--version` von `build_foods.py` erhöhen, dann wird die alte Kopie ersetzt. */
        const val VERSION = 2
    }
}

/** Die Implementierung erzeugt Room je Plattform. */
@Suppress("KotlinNoActualForExpect")
expect object FoodDatabaseConstructor : RoomDatabaseConstructor<FoodDatabase> {
    override fun initialize(): FoodDatabase
}
