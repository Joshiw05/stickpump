package de.gymtracker.data

/** Kleine Einstellungen als Schlüssel und Wert. Android: SharedPreferences, iOS: NSUserDefaults, je Name eine eigene Datei. */
interface KeyValueStore {
    val keys: Set<String>
    fun contains(key: String): Boolean
    fun getString(key: String, default: String?): String?
    fun getInt(key: String, default: Int): Int
    fun getLong(key: String, default: Long): Long
    fun getFloat(key: String, default: Float): Float
    fun getBoolean(key: String, default: Boolean): Boolean
    fun edit(block: Editor.() -> Unit)

    interface Editor {
        fun putString(key: String, value: String)
        fun putInt(key: String, value: Int)
        fun putLong(key: String, value: Long)
        fun putFloat(key: String, value: Float)
        fun putBoolean(key: String, value: Boolean)
        fun remove(key: String)
    }
}
