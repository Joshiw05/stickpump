package de.gymtracker.data

import de.gymtracker.stickpump
import kotlinx.browser.localStorage
import org.w3c.dom.get

/** Dateien aus `app/src/main/assets`, vor dem Start geladen, weil der gemeinsame Code sie sofort braucht. */
internal val WEB_ASSETS = listOf(
    "bodymap.json", "bodymap_female.json", "exercise_instructions_de.json", "exercise_names_de.json", "exercises.json",
    "machine_instructions_en.json", "machines.json", "strength_standards.json",
)

internal fun bundledAssets() = AssetSource { name -> checkNotNull(stickpump.asset(name)) { "$name fehlt." } }

/** Einstellungen im localStorage, je Name ein eigener Bereich "name/schlüssel". */
internal class LocalStorageStore(name: String) : KeyValueStore, KeyValueStore.Editor {
    private val prefix = "$name/"

    override val keys: Set<String>
        get() = (0 until localStorage.length).mapNotNull { localStorage.key(it) }.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.toSet()

    private fun get(key: String): String? = localStorage[prefix + key]
    override fun contains(key: String) = get(key) != null
    override fun getString(key: String, default: String?) = get(key) ?: default
    override fun getInt(key: String, default: Int) = get(key)?.toIntOrNull() ?: default
    override fun getLong(key: String, default: Long) = get(key)?.toLongOrNull() ?: default
    override fun getFloat(key: String, default: Float) = get(key)?.toFloatOrNull() ?: default
    override fun getBoolean(key: String, default: Boolean) = get(key)?.toBooleanStrictOrNull() ?: default
    override fun edit(block: KeyValueStore.Editor.() -> Unit) = block()

    override fun putString(key: String, value: String) = localStorage.setItem(prefix + key, value)
    override fun putInt(key: String, value: Int) = putString(key, value.toString())
    override fun putLong(key: String, value: Long) = putString(key, value.toString())
    override fun putFloat(key: String, value: Float) = putString(key, value.toString())
    override fun putBoolean(key: String, value: Boolean) = putString(key, value.toString())
    override fun remove(key: String) = localStorage.removeItem(prefix + key)
}

/** Der Browser führt Kotlin nur in einem Thread aus. */
actual class ConcurrentCache<K : Any, V : Any> {
    private val map = HashMap<K, V>()
    actual fun getOrPut(key: K, create: () -> V): V = map.getOrPut(key, create)
}
