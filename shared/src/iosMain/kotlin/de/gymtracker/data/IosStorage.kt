package de.gymtracker.data

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.stringWithContentsOfFile

fun keyValueStore(name: String): KeyValueStore = UserDefaultsStore(name)

/** Dateien im App-Paket. */
fun bundledAssets() = AssetSource { name -> readText(bundledPath(name)) }

internal fun bundledPath(name: String): String =
    checkNotNull(NSBundle.mainBundle.pathForResource(name, null)) { "$name fehlt im App-Paket." }

@OptIn(ExperimentalForeignApi::class)
internal fun readText(path: String): String =
    checkNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)) { "$path ist nicht lesbar." }

private class UserDefaultsStore(private val name: String) : KeyValueStore, KeyValueStore.Editor {
    private val defaults = NSUserDefaults(suiteName = name)

    override val keys: Set<String> get() = defaults.persistentDomainForName(name)?.keys.orEmpty().filterIsInstance<String>().toSet()
    override fun contains(key: String) = defaults.objectForKey(key) != null
    override fun getString(key: String, default: String?) = defaults.stringForKey(key) ?: default
    override fun getInt(key: String, default: Int) = getLong(key, default.toLong()).toInt()
    override fun getLong(key: String, default: Long) = if (contains(key)) defaults.integerForKey(key) else default
    override fun getFloat(key: String, default: Float) = if (contains(key)) defaults.floatForKey(key) else default
    override fun getBoolean(key: String, default: Boolean) = if (contains(key)) defaults.boolForKey(key) else default
    override fun edit(block: KeyValueStore.Editor.() -> Unit) = block()

    override fun putString(key: String, value: String) = defaults.setObject(value, key)
    override fun putInt(key: String, value: Int) = putLong(key, value.toLong())
    override fun putLong(key: String, value: Long) = defaults.setInteger(value, key)
    override fun putFloat(key: String, value: Float) = defaults.setFloat(value, key)
    override fun putBoolean(key: String, value: Boolean) = defaults.setBool(value, key)
    override fun remove(key: String) = defaults.removeObjectForKey(key)
}
