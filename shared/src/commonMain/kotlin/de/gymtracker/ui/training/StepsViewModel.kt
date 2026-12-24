package de.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.data.health.StepsHistory
import de.gymtracker.data.health.StepsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Schritte-Seite: liest den Verlauf frisch aus dem Gesundheitsdienst. */
class StepsViewModel(private val steps: StepsRepository) : ViewModel() {
    /** Null, solange noch nichts gelesen wurde oder der Dienst nichts liefert; [loaded] unterscheidet beides. */
    private val _history = MutableStateFlow<StepsHistory?>(null)
    val history: StateFlow<StepsHistory?> = _history
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    val stepsPermission: String? get() = steps.permission

    fun refresh() {
        viewModelScope.launch {
            _history.value = steps.loadHistory()
            _loaded.value = true
        }
    }
}
