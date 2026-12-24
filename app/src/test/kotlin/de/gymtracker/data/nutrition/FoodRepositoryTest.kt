package de.gymtracker.data.nutrition

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.nutrition.FoodQualityRater
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.nutrition.QualityLevel
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.db.entity.CustomFoodEntity
import de.gymtracker.data.db.entity.ShareStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Läuft gegen die echte `assets/foods.db`; Room prüft dabei, dass das Skript-Schema zu [FoodDatabase] passt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FoodRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var foods: FoodDatabase
    private lateinit var db: GymDatabase
    private lateinit var repo: FoodRepository

    @Before
    fun setUp() {
        foods = FoodDatabase.open(ctx)
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        repo = FoodRepository(foods, db.nutritionDao())
    }

    @After
    fun tearDown() {
        foods.close()
        db.close()
    }

    private fun search(q: String) = runBlocking { repo.search(q) }

    @Test
    fun findsBasicFoodsAndProducts() {
        assertEquals("Apfel roh", search("apfel").first().name)
        val oats = search("Haferflocken")
        assertTrue(oats.any { it.name == "Hafer Flocken" && it.brand.isEmpty() }, "BLS schreibt es getrennt")
        assertTrue(oats.any { it.brand.isNotEmpty() })
        val skyr = search("arla skyr nat")
        assertTrue(skyr.isNotEmpty() && skyr.all { it.brand.contains("arla", true) || it.name.contains("arla", true) })
        assertEquals(skyr.size, skyr.distinctBy { Triple(it.name.lowercase(), it.brand.lowercase(), it.per100.kcal) }.size)
    }

    /** Prüft, dass Werte und Lebensmittelart aus dem Skript bei der Ampel richtig ankommen. */
    @Test
    fun qualityOfBasicFoods() {
        fun level(name: String): QualityLevel? {
            val item = search(name).first { it.name == name && it.brand.isEmpty() }
            return FoodQualityRater.rate(item.per100, assertNotNull(item.details))?.level
        }
        listOf("Teigwaren eifrei, roh", "Reis poliert, roh", "Apfel roh", "Hafer Flocken", "Olivenöl").forEach { assertEquals(QualityLevel.GOOD, level(it), it) }
        assertEquals(QualityLevel.MEDIUM, level("Hühnerei roh"))
        listOf("Apfelsaft", "Milchschokolade", "Colagetränk koffeinhaltig").forEach { assertEquals(QualityLevel.POOR, level(it), it) }
        listOf("Trinkwasser", "Apfelwein").forEach { assertNull(level(it), it) }
    }

    @Test
    fun oddInputIsHarmless() {
        listOf("", " ", "a", "\"", "%_'", "x\" OR *", "NOT AND (", "🍎").forEach { search(it) }
        assertTrue(search("qqxxyyzz").isEmpty())
    }

    @Test
    fun barcodeLookup() = runBlocking {
        val nutella = assertIs<BarcodeResult.Found>(repo.byBarcode("80177173")).item
        assertEquals("Nutella", nutella.name)
        assertEquals(539.0, nutella.per100.kcal)
        assertEquals(30.9, nutella.per100.fatG, 0.001)
        val details = assertNotNull(nutella.details)
        assertEquals(QualityLevel.POOR, assertNotNull(FoodQualityRater.rate(nutella.per100, details)).level)
        assertEquals(mapOf(80177173L to details), repo.details(listOf(80177173L, 80177173L, -1L)))
        assertEquals("9999999999994", assertIs<BarcodeResult.Unknown>(repo.byBarcode("9999999999994")).barcode)
        assertIs<BarcodeResult.Invalid>(repo.byBarcode("123"))
        Unit
    }

    @Test
    fun customFoodOverridesBarcodeAndIsSearchable() = runBlocking {
        val id = repo.saveCustom(CustomFoodEntity(name = " Omas Nusscreme ", per100 = Nutrients(500.0, 6.0, 50.0, 30.0), barcode = "0000080177173"))
        assertEquals(id, assertIs<BarcodeResult.Found>(repo.byBarcode("80177173")).item.customFoodId)
        assertEquals("Omas Nusscreme", repo.search("nusscreme").first().name)
        repo.deleteCustom(id)
        assertEquals("Nutella", assertIs<BarcodeResult.Found>(repo.byBarcode("80177173")).item.name)
    }

    @Test
    fun exportContainsOnlyFoodData() = runBlocking {
        repo.saveCustom(CustomFoodEntity(name = "Riegel \"Kakao\"", per100 = Nutrients(362.0, 33.5, 31.0, 12.0), portionG = 45.0, barcode = "4001724819806"))
        repo.saveCustom(CustomFoodEntity(name = "Linsensuppe", per100 = Nutrients(74.0, 4.8, 9.6, 1.7)))
        val root = JSONObject(FoodJson.toJson(repo.observeCustom().first()))
        assertEquals("custom-foods", root.getString("type"))
        assertEquals(1, root.getInt("formatVersion"))
        val (soup, bar) = List(2) { root.getJSONArray("foods").getJSONObject(it) }
        assertEquals("Linsensuppe", soup.getString("name"))
        assertTrue(soup.isNull("barcode") && soup.isNull("portionG"))
        assertEquals("Riegel \"Kakao\"", bar.getString("name"))
        assertEquals(33.5, bar.getDouble("proteinG"))
        assertEquals("4001724819806", bar.getString("barcode"))
        assertEquals(setOf("name", "brand", "kcal", "proteinG", "carbsG", "fatG", "portionG", "barcode"), bar.keys().asSequence().toSet())
    }

    @Test
    fun invalidCustomFoodsAreRejected() {
        val ok = CustomFoodEntity(name = "Test", per100 = Nutrients(100.0, 1.0, 1.0, 1.0))
        for (bad in listOf(ok.copy(name = " "), ok.copy(per100 = Nutrients(4000.0)), ok.copy(portionG = 0.0), ok.copy(barcode = "123"))) {
            assertFailsWith<IllegalArgumentException> { runBlocking { repo.saveCustom(bad) } }
        }
    }

    @Test
    fun brandIsTrimmedAndShownAndStatusSurvivesDeleteAndUndo() = runBlocking {
        val id = repo.saveCustom(CustomFoodEntity(name = "Hähnchen", per100 = Nutrients(371.0, 74.0, 6.6, 6.2), barcode = "4255773600087", brand = "  Rühl "))
        val saved = repo.observeCustom().first().single()
        assertEquals("Rühl", saved.brand)
        assertEquals("Rühl", assertIs<BarcodeResult.Found>(repo.byBarcode("4255773600087")).item.brand)
        repo.saveCustom(saved.copy(brand = "  "))
        assertEquals(null, repo.observeCustom().first().single().brand)
        repo.markShared(saved, ShareStatus.CREATED, 20_000)
        val shared = repo.observeCustom().first().single()
        assertEquals(ShareStatus.CREATED, shared.shareStatus)
        repo.deleteCustom(id)
        assertEquals(0, repo.observeCustom().first().size)
        repo.restoreCustom(shared)
        assertEquals(shared, repo.observeCustom().first().single())
    }

    /** In der CSV von Open Food Facts hat dieses Produkt keinen product_name, der Name kommt aus dem JSON-Export. */
    @Test
    fun productWithoutCsvNameIsInTheBundledDatabase() = runBlocking {
        val item = assertIs<BarcodeResult.Found>(repo.byBarcode("4255773600087")).item
        assertEquals("Whey Protein Konzentrat, Milchschokolade", item.name)
        assertEquals("Rühls Bestes", item.brand)
    }
}
