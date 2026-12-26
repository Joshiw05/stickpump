package de.gymtracker.ui.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.Meal
import de.gymtracker.core.nutrition.Nutrients
import de.gymtracker.core.nutrition.photo.FoodMatch
import de.gymtracker.core.nutrition.photo.HintRules
import de.gymtracker.data.AssetSource
import de.gymtracker.data.nutrition.FoodItem
import de.gymtracker.data.nutrition.FoodRepository
import de.gymtracker.data.nutrition.MealPhotoStore
import de.gymtracker.data.nutrition.NutritionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Eine Zeile des Ergebnisses. [detected] ist der Name vom Modell, leer bei selbst hinzugefügten Lebensmitteln. */
data class PhotoRow(
    val id: Int,
    val detected: String,
    /** Null, wenn die Datenbank nichts Passendes hat. Solche Zeilen werden nicht eingetragen. */
    val food: FoodItem?,
    val grams: Double,
    /** Nur ein ähnlicher Eintrag, bis der Nutzer selbst einen auswählt. */
    val substitute: Boolean = false,
    /** Aus einer früheren Auswahl des Nutzers. */
    val remembered: Boolean = false,
    val note: String? = null,
) {
    val nutrients: Nutrients get() = food?.per100?.forAmount(grams) ?: Nutrients()
}

enum class PhotoStep { DESCRIBE, WAIT, RESULT }

/** [step] ist null, solange kein Foto gewählt ist. */
class MealPhotoState(
    val step: PhotoStep? = null,
    val photo: ByteArray? = null,
    val hint: String = "",
    val rows: List<PhotoRow> = emptyList(),
    val problem: String? = null,
) {
    val total: Nutrients get() = rows.fold(Nutrients()) { sum, r -> sum + r.nutrients }
    val loggable: List<PhotoRow> get() = rows.filter { it.food != null }

    fun copy(step: PhotoStep? = this.step, photo: ByteArray? = this.photo, hint: String = this.hint, rows: List<PhotoRow> = this.rows, problem: String? = this.problem) =
        MealPhotoState(step, photo, hint, rows, problem)
}

/** Foto wählen, freiwillig beschreiben, auswerten, prüfen, eintragen. Ins Tagebuch kommt nur, was der Nutzer bestätigt. */
class MealPhotoViewModel(
    saved: SavedStateHandle,
    private val reader: MealPhotoReader,
    private val store: MealPhotoStore,
    private val foods: FoodRepository,
    private val repo: NutritionRepository,
    private val assets: AssetSource,
) : ViewModel() {
    private val day = LocalDate.fromEpochDays(checkNotNull(saved.get<Long>("day")))
    private val _state = MutableStateFlow(MealPhotoState())
    val state: StateFlow<MealPhotoState> = _state.asStateFlow()
    private var aliases: Map<String, FoodMatch.Target>? = null
    private var job: Job? = null
    private var nextId = 0

    fun setPhoto(jpeg: ByteArray) {
        job?.cancel()
        _state.value = MealPhotoState(PhotoStep.DESCRIBE, jpeg)
    }

    fun setHint(text: String) = _state.update { it.copy(hint = text.take(MAX_HINT)) }

    fun analyze() {
        val s = _state.value
        val photo = s.photo ?: return
        _state.value = MealPhotoState(PhotoStep.WAIT, photo, s.hint)
        job = viewModelScope.launch {
            val next = try {
                val answer = reader.read(photo, s.hint)
                val rows = withContext(Dispatchers.Default) { rows(answer, s.hint) }
                if (rows.isEmpty()) {
                    MealPhotoState(PhotoStep.DESCRIBE, photo, s.hint, problem = tr("Auf dem Foto wurde nichts erkannt. Mit einer Beschreibung klappt es oft.", "Nothing was recognized in the photo. A description often helps."))
                } else MealPhotoState(PhotoStep.RESULT, photo, s.hint, rows)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive() // Ein abgebrochenes Modell meldet das als eigenen Fehler.
                MealPhotoState(PhotoStep.DESCRIBE, photo, s.hint, problem = tr("Die Auswertung hat nicht geklappt: ${e.message}", "The analysis did not work: ${e.message}"))
            }
            _state.value = next
        }
    }

    private suspend fun rows(answer: String, hint: String): List<PhotoRow> {
        val table = aliases ?: FoodMatch.loadAliases(assets.text(ALIASES).lineSequence()).also { aliases = it }
        val found = HintRules.apply(FoodMatch.parse(answer), hint, table)
        val own = found.associateWith { d -> store.remembered(d.name)?.let { foods.byId(it) } }
        // Selbst gewählte Lebensmittel bleiben unangetastet.
        return FoodMatch.withoutDoubleSauce(found.map { it to if (own[it] == null) FoodMatch.find(it.name, table) else null }).map { (d, match) ->
            val chosen = own[d]
            PhotoRow(nextId++, d.name, chosen ?: match?.let { foods.byId(it.target.foodId) }, d.grams.toDouble(), substitute = match?.exact == false, remembered = chosen != null, note = d.note)
        }
    }

    /** Einen Schritt zurück: vom Warten und vom Ergebnis zur Beschreibung, von dort zur Suche. */
    fun back() {
        job?.cancel()
        _state.update { if (it.step == PhotoStep.DESCRIBE) MealPhotoState() else MealPhotoState(PhotoStep.DESCRIBE, it.photo, it.hint) }
    }

    fun setGrams(id: Int, grams: Double) = change(id) { it.copy(grams = grams, note = null) }

    fun remove(id: Int) = _state.update { s -> s.copy(rows = s.rows.filter { it.id != id }) }

    /** Tauscht das Lebensmittel und merkt sich die Wahl für den erkannten Namen. */
    fun replace(id: Int, food: FoodItem) = change(id) {
        store.remember(it.detected, food)
        it.copy(food = food, substitute = false, remembered = false)
    }

    /** Liefert die Zeile, damit die Oberfläche gleich nach der Menge fragen kann. */
    fun addRow(food: FoodItem): PhotoRow {
        val row = PhotoRow(nextId++, "", food, food.portionG ?: 100.0)
        _state.update { it.copy(rows = it.rows + row) }
        return row
    }

    /** Vergisst die gemerkte Auswahl und nimmt wieder den Vorschlag der App. */
    fun forget(id: Int) {
        val row = _state.value.rows.firstOrNull { it.id == id } ?: return
        store.forget(row.detected)
        viewModelScope.launch {
            val match = FoodMatch.find(row.detected, aliases.orEmpty())
            val food = match?.let { foods.byId(it.target.foodId) }
            change(id) { it.copy(food = food, substitute = match?.exact == false, remembered = false) }
        }
    }

    suspend fun search(text: String): List<FoodItem> = if (text.trim().length < 2) emptyList() else foods.search(text)

    /** Trägt alles mit bekanntem Lebensmittel ein. [onDone] bekommt die neuen IDs für "Rückgängig". */
    fun log(meal: Meal, onDone: (List<Long>) -> Unit) {
        val rows = _state.value.loggable
        _state.value = MealPhotoState() // sofort leer, ein zweiter Tipp trägt nichts doppelt ein
        viewModelScope.launch { onDone(rows.map { repo.add(day, meal, checkNotNull(it.food), it.grams) }) }
    }

    private fun change(id: Int, block: (PhotoRow) -> PhotoRow) = _state.update { s -> s.copy(rows = s.rows.map { if (it.id == id) block(it) else it }) }

    override fun onCleared() = reader.release()

    private companion object {
        const val ALIASES = "food_alias.tsv"
        const val MAX_HINT = 200
    }
}
