package de.gymtracker.wear

import android.app.Application
import de.gymtracker.core.i18n.AppLanguage
import de.gymtracker.core.i18n.AppLocale
import java.util.Locale

class WearApp : Application() {
    val phone by lazy { PhoneLink(this) }
    val updater by lazy { WatchUpdater(this) }
    val store by lazy { WatchStore(getSharedPreferences(WatchStore.PREFS, MODE_PRIVATE), phone::push) }

    override fun onCreate() {
        super.onCreate()
        // Die Uhr hat keine eigene Sprachwahl: Sie folgt der Handy-App (zuletzt empfangener Stand), sonst der Sprache der Uhr.
        AppLocale.language = store.client.value.snapshot?.language?.takeIf { it.isNotEmpty() }?.let(AppLanguage::fromTag)
            ?: AppLanguage.fromTag(Locale.getDefault().language)
    }
}
