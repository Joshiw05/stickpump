package de.gymtracker.ui.settings

import androidx.lifecycle.ViewModel
import de.gymtracker.data.settings.SupportStore
import kotlinx.coroutines.flow.StateFlow

class SupportViewModel(private val store: SupportStore) : ViewModel() {
    val contributor: StateFlow<String?> = store.contributor
    val dismissedAt: StateFlow<Int> = store.dismissedAt

    val developerOptions: StateFlow<Boolean> = store.developerOptions

    fun setDeveloperOptions(enabled: Boolean) = store.setDeveloperOptions(enabled)
    fun dismiss(finishedWorkouts: Int) = store.dismiss(finishedWorkouts)
    fun submitKey(token: String): Boolean = store.setContributorKey(token)
    fun clearKey() = store.clearContributorKey()
}
