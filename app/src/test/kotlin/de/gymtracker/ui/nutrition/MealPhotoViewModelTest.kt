package de.gymtracker.ui.nutrition

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.photo.FoodMatch
import de.gymtracker.data.db.GymDatabase
import de.gymtracker.data.keyValueStore
import de.gymtracker.data.nutrition.FoodDatabase
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.MealPhotoStore
import de.gymtracker.data.nutrition.NutritionRepository
import de.gymtracker.data.nutrition.open
import de.gymtracker.data.stats.ProfileStore
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Der ganze Weg vom Foto ins Tagebuch mit der echten Lebensmitteldatenbank. Nur das Modell ist ersetzt. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MealPhotoViewModelTest {
    private val viewModels = de.gymtracker.ui.OpenViewModels()
    private class FakeReader : MealPhotoReader {
        var answer: suspend () -> String = { "Sauerbraten | 250\nRotkohl | 150\nKlöße | 200\nBraune Soße | 100" }
        var released = false
        override val model = MutableStateFlow<PhotoModel>(PhotoModel.Ready)
        override val enoughMemory = true
        override fun cancelDownload() = Unit
        override fun delete() = Unit
        override suspend fun read(jpeg: ByteArray, hint: String) = answer()
        override fun release() { released = true }
        @Composable override fun rememberDownload(): () -> Unit = {}
        @Composable override fun rememberPicker(onPhoto: (ByteArray) -> Unit, onProblem: (String) -> Unit) = PhotoPicker({}, {})
    }

    private val ctx = ApplicationProvider.getApplicationContext<Application>()
    private val day = LocalDate(2026, 12, 26)
    private val reader = FakeReader()
    private val store by lazy { MealPhotoStore(ctx.keyValueStore(MealPhotoStore.PREFS)) }
    private lateinit var foodDb: FoodDatabase
    private lateinit var db: GymDatabase
    private lateinit var foods: FoodRepository
    private lateinit var diary: NutritionRepository

    private fun asset(name: String) = ctx.assets.open(name).bufferedReader().readText()
    private fun model() = MealPhotoViewModel(SavedStateHandle(mapOf("day" to day.toEpochDays())), reader, store, foods, diary, ::asset).also(viewModels::add)

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        foodDb = FoodDatabase.open(ctx)
        db = Room.inMemoryDatabaseBuilder(ctx, GymDatabase::class.java).allowMainThreadQueries().build()
        foods = FoodRepository(foodDb, db.nutritionDao())
        diary = NutritionRepository(db.nutritionDao(), db.bodyMetricDao(), db.sessionDao(), ProfileStore(ctx.keyValueStore(ProfileStore.PREFS)))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        foodDb.close()
        viewModels.close()
        db.close()
    }

    private suspend fun MealPhotoViewModel.analyzed(hint: String = ""): MealPhotoState {
        setPhoto(byteArrayOf(1))
        setHint(hint)
        analyze()
        return withTimeout(20_000) { state.first { it.step != PhotoStep.WAIT } }
    }

    @Test
    fun `photo with description ends up in the diary and can be undone`() = runBlocking<Unit> {
        val vm = model()
        val s = vm.analyzed("Sauerbraten mit Rotkohl und 3 Klößen")
        assertEquals(PhotoStep.RESULT, s.step)
        assertEquals(listOf(250.0, 150.0, 270.0, 100.0), s.rows.map { it.grams })
        assertTrue(s.rows.all { it.food != null })
        assertEquals(s.rows.sumOf { it.nutrients.kcal }, s.total.kcal, 0.01)
        assertTrue(diary.observeDay(day).first().isEmpty(), "Vor dem Bestätigen darf nichts im Tagebuch stehen")

        val ids = CompletableDeferred<List<Long>>()
        vm.log(Meal.DINNER) { ids.complete(it) }
        vm.log(Meal.DINNER) {} // zweiter Tipp
        val logged = withTimeout(5_000) { ids.await() }
        val entries = diary.observeDay(day).first()
        assertEquals(4, entries.size)
        assertTrue(entries.all { it.meal == Meal.DINNER })
        assertNull(vm.state.value.step)
        diary.deleteAll(logged)
        assertTrue(diary.observeDay(day).first().isEmpty())
    }

    @Test
    fun `unknown foods stay visible but are not logged`() = runBlocking<Unit> {
        reader.answer = { "Reis | 200\nDunkles Etwas | 50" }
        val s = model().analyzed()
        assertEquals(2, s.rows.size)
        assertEquals(1, s.loggable.size)
    }

    @Test
    fun `own choice is remembered until it is deleted`() = runBlocking<Unit> {
        reader.answer = { "Putengeschnetzeltes | 150" }
        val vm = model()
        val before = vm.analyzed().rows.single()
        val other = foods.search("Apfel").first()
        vm.replace(before.id, other)
        assertFalse(vm.state.value.rows.single().substitute)

        val again = model()
        val row = again.analyzed().rows.single()
        assertEquals(other.foodId, row.food?.foodId)
        assertTrue(row.remembered)
        again.forget(row.id)
        val back = withTimeout(5_000) { again.state.first { !it.rows.single().remembered } }.rows.single()
        assertEquals(before.food?.foodId, back.food?.foodId)
        assertFalse(model().analyzed().rows.single().remembered)
    }

    @Test
    fun `rows can be changed added and removed`() = runBlocking<Unit> {
        val vm = model()
        val first = vm.analyzed().rows.first()
        vm.setGrams(first.id, 300.0)
        assertEquals(300.0, vm.state.value.rows.first().grams)
        vm.addRow(foods.search("Apfel").first())
        assertEquals(5, vm.state.value.rows.size)
        vm.remove(first.id)
        assertTrue(vm.state.value.rows.none { it.id == first.id })
    }

    @Test
    fun `errors and empty answers lead back to the description`() = runBlocking<Unit> {
        reader.answer = { throw IllegalStateException("kaputt") }
        val failed = model().analyzed("Reis")
        assertEquals(PhotoStep.DESCRIBE, failed.step)
        assertEquals("Reis", failed.hint)
        assertTrue(assertNotNull(failed.problem).contains("kaputt"))
        reader.answer = { "Ich sehe kein Essen." }
        assertNotNull(model().analyzed().problem)
    }

    @Test
    fun `cancelling keeps photo and description and ignores the late answer`() = runBlocking<Unit> {
        val gate = CompletableDeferred<String>()
        reader.answer = { gate.await() }
        val vm = model()
        vm.setPhoto(byteArrayOf(1)); vm.setHint("Reis"); vm.analyze()
        assertEquals(PhotoStep.WAIT, vm.state.value.step)
        vm.back()
        gate.complete("Reis | 200")
        assertEquals(PhotoStep.DESCRIBE, vm.state.value.step)
        assertEquals("Reis", vm.state.value.hint)
        assertNotNull(vm.state.value.photo)
        vm.back()
        assertNull(vm.state.value.step)
    }

    @Test
    fun `photo recognition is off by default`() {
        assertFalse(MealPhotoStore(ctx.keyValueStore("fresh")).enabled.value)
    }

    /** Schlägt an, wenn ein Datenbank-Update einen Eintrag entfernt, auf den die Zuordnung zeigt. */
    @Test
    fun `every alias points to an existing food`() = runBlocking<Unit> {
        val ids = FoodMatch.loadAliases(asset("food_alias.tsv").lineSequence()).values.map { it.foodId }.toSet()
        assertEquals(emptyList(), ids.filter { foods.byId(it) == null })
    }
}
