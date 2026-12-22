package de.gymtracker.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.gymtracker.data.db.dao.ProgramDao
import de.gymtracker.data.db.dao.SessionDao
import de.gymtracker.data.settings.OnboardingStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Aus dem Google-Konto wiederhergestellte Daten, die beim ersten Start gefunden wurden. */
data class RestoredData(val sessions: Int, val programs: Int)

/**
 * Entscheidet beim Start, ob das Onboarding gezeigt wird. Bestehende Nutzer mit Daten sehen es nie.
 * Nach einer Neuinstallation mit Daten aus der Android-Sicherung (Google-Konto) wird erst gefragt,
 * ob sie übernommen werden sollen.
 */
class OnboardingGateViewModel(
    private val store: OnboardingStore,
    private val install: de.gymtracker.data.settings.InstallStore,
    private val sessions: SessionDao,
    private val programDao: ProgramDao,
    private val db: de.gymtracker.data.db.GymDatabase,
    private val context: android.content.Context,
) : ViewModel() {
    private val _needed = MutableStateFlow<Boolean?>(null)
    val needed: StateFlow<Boolean?> = _needed.asStateFlow()
    private val _healthNeeded = MutableStateFlow(install.healthConsentPending)
    /** Nach einer Wiederherstellung: Health-Connect-Zustimmung einholen, bevor die App startet (nicht überspringbar). */
    val healthNeeded: StateFlow<Boolean> = _healthNeeded.asStateFlow()

    fun healthDone() {
        install.setHealthConsentPending(false)
        _healthNeeded.value = false
    }

    private val _restored = MutableStateFlow<RestoredData?>(null)
    /** Gesetzt, solange der Import-Dialog offen ist. */
    val restored: StateFlow<RestoredData?> = _restored.asStateFlow()

    init {
        val firstRun = !install.known
        val fresh = firstRun && install.freshInstall
        if (firstRun) install.markKnown()
        if (!fresh && store.done) {
            _needed.value = false
        } else {
            viewModelScope.launch {
                val s = runCatching { sessions.sessionCount() }.getOrDefault(0)
                val p = runCatching { programDao.programCount() }.getOrDefault(0)
                val n = runCatching { db.nutritionDao().latestTarget() != null }.getOrDefault(false)
                val hasData = s > 0 || p > 0 || n
                when {
                    fresh && hasData -> _restored.value = RestoredData(s, p)
                    hasData -> { store.markDone(); _needed.value = false }
                    else -> _needed.value = !store.done
                }
            }
        }
    }

    /** "Übernehmen": wiederhergestellte Daten behalten, Onboarding überspringen. */
    fun keepRestored() {
        store.markDone()
        install.setHealthConsentPending(true)
        _healthNeeded.value = true
        _restored.value = null
        _needed.value = false
    }

    /**
     * "Neu beginnen": löscht die wiederhergestellten Daten (Datenbank und Einstellungen, außer dem Installationsmerker)
     * und meldet sich danach; die App startet dann neu, damit alle Speicher leer geladen werden und der Katalog neu entsteht.
     */
    fun startFresh(onWiped: () -> Unit) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                db.clearAllTables()
                val dir = java.io.File(context.applicationInfo.dataDir, "shared_prefs")
                dir.listFiles()?.map { it.name.removeSuffix(".xml") }
                    ?.filter { it != de.gymtracker.data.settings.InstallStore.PREFS }
                    ?.forEach { context.getSharedPreferences(it, android.content.Context.MODE_PRIVATE).edit().clear().commit() }
            }
            _restored.value = null
            onWiped()
        }
    }

    fun finished() {
        store.markDone()
        _needed.value = false
    }
}
