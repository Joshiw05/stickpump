package de.gymtracker.data.photo

import android.Manifest
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import de.gymtracker.core.i18n.tr
import de.gymtracker.core.nutrition.photo.PhotoPrompt
import de.gymtracker.ui.nutrition.MealPhotoReader
import de.gymtracker.ui.nutrition.PhotoModel
import de.gymtracker.ui.nutrition.PhotoPicker
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Foto-Erkennung mit Gemma 4 E4B über LiteRT-LM, vollständig auf dem Gerät. Messwerte und Begründungen: docs/FOTO-TEST.md. */
class AndroidMealPhotoReader(private val context: Context) : MealPhotoReader {
    private val files = ModelFiles.of(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Schützt [engine]: Öffnen, Rechnen und Schließen nie gleichzeitig. */
    private val lock = Mutex()
    private var engine: Engine? = null
    private val cache = File(context.cacheDir, ENGINE_CACHE)
    private val state = context.getSharedPreferences("photo_engine", Context.MODE_PRIVATE)

    override val model: StateFlow<PhotoModel> get() = files.model

    override val enoughMemory: Boolean by lazy {
        val info = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        info.totalMem >= MIN_MEMORY
    }

    override fun cancelDownload() = ModelDownloadService.stop(context)

    override fun delete() {
        ModelDownloadService.stop(context)
        scope.launch {
            lock.withLock {
                closeEngine()
                files.file.delete()
                files.partial.delete()
                cache.deleteRecursively()
                deleteOldCache()
                files.refresh()
            }
        }
    }

    override fun release() {
        scope.launch { lock.withLock { closeEngine() } }
    }

    /** Die erste Test-App legte ihren Zwischenspeicher direkt in den Cache-Ordner. */
    private fun deleteOldCache() {
        context.cacheDir.listFiles { f -> f.name.endsWith(".xnnpack_cache") }.orEmpty().forEach { it.delete() }
    }

    private fun closeEngine() {
        runCatching { engine?.close() }
        engine = null
    }

    override suspend fun read(jpeg: ByteArray, hint: String): String = withContext(Dispatchers.IO) {
        lock.withLock {
            val image = File(context.cacheDir, "meal.jpg").apply { writeBytes(jpeg) }
            try {
                val open = engine ?: openEngine().also { engine = it }
                val answer = open.createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 42), maxOutputToken = MAX_TOKENS)).use { chat ->
                    chat.askCancellable(Contents.of(Content.ImageFile(image.absolutePath), Content.Text(PhotoPrompt.build(hint))))
                }
                state.edit().remove(FAST_PENDING).apply()
                answer
            } catch (e: CancellationException) {
                state.edit().remove(FAST_PENDING).apply()
                throw e
            } catch (e: LinkageError) {
                throw IllegalStateException(tr("Das Modell läuft auf diesem Handy nicht.", "The model does not run on this phone."), e)
            } finally {
                image.delete()
            }
        }
    }

    /** Die Antwort kommt in einem blockierenden Aufruf. Wird die Coroutine abgebrochen, hält [Conversation.cancelProcess] das Rechnen an. */
    private suspend fun Conversation.askCancellable(contents: Contents): String = coroutineScope {
        val finished = AtomicBoolean()
        val watcher = launch(Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } catch (e: CancellationException) { if (!finished.get()) runCatching { cancelProcess() } }
        }
        val answer = try {
            sendMessage(contents).toString()
        } finally {
            finished.set(true)
            // Warten, damit cancelProcess nie nach dem Schließen des Gesprächs läuft.
            withContext(NonCancellable) { watcher.cancelAndJoin() }
        }
        ensureActive()
        answer
    }

    /**
     * Öffnet das Modell mit "Speculative Decoding" (gleiche Antwort, schneller). Stürzt die App dabei ab oder schlägt das Öffnen fehl,
     * steht [FAST_PENDING] beim nächsten Mal noch und das Modell läuft dauerhaft ohne diese Beschleunigung.
     */
    private fun openEngine(): Engine {
        cache.mkdirs()
        deleteOldCache()
        // Android darf den Zwischenspeicher bei Platzmangel leeren, dann entsteht er hier neu.
        val used = cache.listFiles().orEmpty().sumOf { it.length() }
        check(used + cache.usableSpace >= ModelFiles.CACHE_BYTES) {
            tr("Es ist zu wenig Speicher frei. Die Auswertung braucht rund 2,5 GB Zwischenspeicher.", "There is not enough free storage. The analysis needs about 2.5 GB of cache.")
        }
        fun open(fast: Boolean) = Engine(
            EngineConfig(
                modelPath = files.file.absolutePath, backend = Backend.CPU(), visionBackend = Backend.CPU(), cacheDir = cache.absolutePath,
                speculativeDecodingConfig = SpeculativeDecodingConfig(if (fast) SpeculativeDecodingMode.ON else SpeculativeDecodingMode.OFF),
            ),
        ).also { it.initialize() }
        // commit statt apply: Nach einem Absturz muss der Vermerk schon auf dem Speicher stehen.
        if (state.getBoolean(FAST_PENDING, false)) state.edit().putBoolean(FAST_BROKEN, true).remove(FAST_PENDING).commit()
        if (state.getBoolean(FAST_BROKEN, false)) return open(false)
        state.edit().putBoolean(FAST_PENDING, true).commit()
        return runCatching { open(true) }.getOrElse {
            state.edit().putBoolean(FAST_BROKEN, true).remove(FAST_PENDING).commit()
            open(false)
        }
    }

    @Composable
    override fun rememberDownload(): () -> Unit {
        // Ohne Erlaubnis läuft der Download trotzdem, nur die Mitteilung fehlt.
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ModelDownloadService.start(context) }
        return {
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else ModelDownloadService.start(context)
        }
    }

    @Composable
    override fun rememberPicker(onPhoto: (ByteArray) -> Unit, onProblem: (String) -> Unit): PhotoPicker {
        val ui = rememberCoroutineScope()
        val photo by rememberUpdatedState(onPhoto)
        val problem by rememberUpdatedState(onProblem)
        val target = File(File(context.cacheDir, "mealphotos").apply { mkdirs() }, "camera.jpg")
        fun load(uri: Uri, after: () -> Unit = {}) = ui.launch {
            val jpeg = withContext(Dispatchers.IO) { runCatching { uprightJpeg(uri) }.getOrNull().also { after() } }
            if (jpeg != null) photo(jpeg) else problem(tr("Das Bild lässt sich nicht lesen.", "The image cannot be read."))
        }
        val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) load(uri) }
        val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) load(Uri.fromFile(target)) { target.delete() } else target.delete() }
        fun shoot() = try {
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.updates", target))
        } catch (e: ActivityNotFoundException) {
            problem(tr("Es gibt keine Kamera-App. Wähle ein Foto aus der Galerie.", "There is no camera app. Choose a photo from the gallery."))
        }
        // Weil die App die Kamera für den Barcode-Scan anmeldet, verlangt Android die Erlaubnis auch für die Kamera-App.
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) shoot() else problem(tr("Ohne Kamera-Freigabe geht nur ein Foto aus der Galerie.", "Without camera access you can only choose a photo from the gallery."))
        }
        return PhotoPicker(
            take = { if (granted(Manifest.permission.CAMERA)) shoot() else permission.launch(Manifest.permission.CAMERA) },
            choose = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Lädt das Foto aufrecht (Handys speichern die Drehung oft nur als Vermerk) und verkleinert. */
    internal fun uprightJpeg(uri: Uri): ByteArray {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
        val options = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= MAX_EDGE) inSampleSize *= 2 }
        val raw = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
        val degrees = when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = minOf(1f, MAX_EDGE.toFloat() / maxOf(raw.width, raw.height))
        val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postScale(scale, scale); postRotate(degrees) }, true)
        return ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    companion object {
        /** Die Bibliothek gibt es in der App nur für 64-Bit-ARM. */
        val supported: Boolean get() = Process.is64Bit() && "arm64-v8a" in Build.SUPPORTED_64_BIT_ABIS

        private const val MAX_EDGE = 1024
        private const val MAX_TOKENS = 300
        /** Geräte mit 8 GB melden wegen reserviertem Speicher rund 7,3 GB. */
        private const val MIN_MEMORY = 7_000_000_000L
        private const val ENGINE_CACHE = "photo_model"
        private const val FAST_PENDING = "fast_pending"
        private const val FAST_BROKEN = "fast_broken"
    }
}
