package de.gymtracker.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

fun Context.keyValueStore(name: String): KeyValueStore = PreferencesStore(getSharedPreferences(name, Context.MODE_PRIVATE))

fun Context.assetSource() = AssetSource { name -> assets.open(name).bufferedReader().use { it.readText() } }

private class PreferencesStore(private val prefs: SharedPreferences) : KeyValueStore {
    override val keys: Set<String> get() = prefs.all.keys
    override fun contains(key: String) = prefs.contains(key)
    override fun getString(key: String, default: String?) = prefs.getString(key, default)
    override fun getInt(key: String, default: Int) = prefs.getInt(key, default)
    override fun getLong(key: String, default: Long) = prefs.getLong(key, default)
    override fun getFloat(key: String, default: Float) = prefs.getFloat(key, default)
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun edit(block: KeyValueStore.Editor.() -> Unit) = prefs.edit { Changes(this).block() }

    private class Changes(private val editor: SharedPreferences.Editor) : KeyValueStore.Editor {
        override fun putString(key: String, value: String) { editor.putString(key, value) }
        override fun putInt(key: String, value: Int) { editor.putInt(key, value) }
        override fun putLong(key: String, value: Long) { editor.putLong(key, value) }
        override fun putFloat(key: String, value: Float) { editor.putFloat(key, value) }
        override fun putBoolean(key: String, value: Boolean) { editor.putBoolean(key, value) }
        override fun remove(key: String) { editor.remove(key) }
    }
}
