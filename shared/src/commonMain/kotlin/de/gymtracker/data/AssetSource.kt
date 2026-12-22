package de.gymtracker.data

/** Liest mitgelieferte Textdateien. Beide Apps nutzen dieselben Dateien aus `app/src/main/assets`. */
fun interface AssetSource {
    /** Wirft, wenn die Datei fehlt. */
    fun text(name: String): String
}
