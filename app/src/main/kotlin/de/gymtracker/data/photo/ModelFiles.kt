package de.gymtracker.data.photo

import android.content.Context
import de.gymtracker.ui.nutrition.PhotoModel
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

/** Wo das Modell liegt und ob es vollständig ist. Der Ordner ist von der Android-Sicherung ausgenommen, sonst sprengt die Datei deren Grenze. */
class ModelFiles private constructor(context: Context) {
    val file = File(context.noBackupFilesDir, "model-e4b.litertlm")
    val partial = File(file.path + ".part")
    val partialMb: Long get() = partial.length() / 1_000_000
    val model = MutableStateFlow<PhotoModel>(PhotoModel.Missing())

    init {
        // Die Test-App hatte das Modell in filesDir. Umbenennen spart einen neuen Download, die App-ID dieser Fassung gibt es nur zum Testen.
        File(context.filesDir, file.name).let { old -> if (old.length() == SIZE && !file.exists()) old.renameTo(file) }
        refresh()
    }

    fun refresh(problem: String? = null) {
        model.value = if (file.length() == SIZE) PhotoModel.Ready else PhotoModel.Missing(partial.length() > 0, problem)
    }

    companion object {
        /** Feste Fassung von litert-community/gemma-4-E4B-it-litert-lm (Apache-2.0). Wechselt sie, müssen Größe und Prüfsumme mit. */
        const val URL = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm"
        const val SIZE = 3_486_040_064L
        const val SIZE_MB = SIZE / 1_000_000
        const val SHA256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d"
        /**
         * Zwischenspeicher der Laufzeit, entsteht beim ersten Scan: die Gewichte in der Anordnung, mit der der Prozessor rechnet (gemessen 2,48 GB).
         * Er wird direkt von der Platte eingeblendet. Ohne ihn lägen rund 7 GB mehr im Arbeitsspeicher (docs/FOTO-TEST.md), darum bleibt er an.
         */
        const val CACHE_BYTES = 2_500_000_000L
        /** Muss neben dem Modell frei sein: der Zwischenspeicher und etwas Luft. */
        const val SPARE_BYTES = CACHE_BYTES + 500_000_000L

        @Volatile private var instance: ModelFiles? = null
        fun of(context: Context): ModelFiles = instance ?: synchronized(this) { instance ?: ModelFiles(context.applicationContext).also { instance = it } }
    }
}
