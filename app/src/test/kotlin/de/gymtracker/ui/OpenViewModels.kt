package de.gymtracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

/** Beendet ViewModels vor `db.close()`. Sonst greifen sie im Hintergrund auf die geschlossene Datenbank zu, und der nächste Test schlägt fehl. */
class OpenViewModels {
    private val open = mutableListOf<ViewModel>()

    fun add(vm: ViewModel) { open += vm }

    fun close() = runBlocking { open.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
}
