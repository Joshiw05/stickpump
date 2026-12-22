package de.gymtracker.wear

import android.app.Application

class WearApp : Application() {
    val phone by lazy { PhoneLink(this) }
    val updater by lazy { WatchUpdater(this) }
    val store by lazy { WatchStore(getSharedPreferences(WatchStore.PREFS, MODE_PRIVATE), phone::push) }
}
