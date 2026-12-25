package de.gymtracker.phototest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Test-Werkzeug (nur Build-Typ "phototest"): Foto wählen, lokales Modell (Gemma 4 E2B über LiteRT-LM) nennt
 * die Lebensmittel mit geschätzten Gramm. Misst Ladezeit und Antwortzeit. Gehört nicht zur ausgelieferten App.
 */
class PhotoTestActivity : ComponentActivity() {
    private val modelUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    private val modelFile by lazy { File(filesDir, "model.litertlm") }
    private var engine: Engine? = null

    private val prompt = "Du siehst das Foto einer Mahlzeit. Nenne jedes erkennbare Lebensmittel mit geschätzter Menge in Gramm. " +
        "Antworte nur als JSON-Liste, ohne weiteren Text: [{\"name\":\"deutscher Name\",\"gramm\":Zahl}]. " +
        "Nenne nur, was sichtbar ist."

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    override fun onDestroy() {
        runCatching { engine?.close() }
        super.onDestroy()
    }

    @Composable
    private fun Screen() {
        var status by remember { mutableStateOf(if (modelFile.exists()) "Modell vorhanden (${modelFile.length() / 1_000_000} MB)." else "Modell fehlt.") }
        var busy by remember { mutableStateOf(false) }
        var preview by remember { mutableStateOf<Bitmap?>(null) }
        var result by remember { mutableStateOf("") }
        var hasModel by remember { mutableStateOf(modelFile.exists()) }

        fun download() {
            busy = true
            lifecycleScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val tmp = File(filesDir, "model.part")
                        val c = URL(modelUrl).openConnection() as HttpURLConnection
                        c.instanceFollowRedirects = true
                        val total = c.contentLengthLong
                        var last = 0L
                        c.inputStream.use { i -> tmp.outputStream().use { o ->
                            val buf = ByteArray(1 shl 16); var n: Int; var done = 0L
                            while (i.read(buf).also { n = it } > 0) {
                                o.write(buf, 0, n); done += n
                                if (done - last > 20_000_000) { last = done; val pct = if (total > 0) done * 100 / total else -1
                                    withContext(Dispatchers.Main) { status = "Lade Modell … ${done / 1_000_000} MB ($pct %)" } }
                            }
                        } }
                        tmp.renameTo(modelFile)
                    }.fold({ true }, { e -> withContext(Dispatchers.Main) { status = "Download fehlgeschlagen: ${e.message}" }; false })
                }
                busy = false
                if (ok) { hasModel = true; status = "Modell geladen (${modelFile.length() / 1_000_000} MB)." }
            }
        }

        fun analyze(uri: Uri) {
            busy = true; result = ""
            lifecycleScope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                        val scale = 1024f / maxOf(bmp.width, bmp.height)
                        val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                        withContext(Dispatchers.Main) { preview = small }
                        val img = File(cacheDir, "meal.jpg").also { f -> f.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                        val t0 = System.currentTimeMillis()
                        if (engine == null) {
                            withContext(Dispatchers.Main) { status = "Lade Modell in den Speicher …" }
                            engine = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), visionBackend = Backend.CPU(), cacheDir = cacheDir.absolutePath))
                                .also { it.initialize() }
                        }
                        val t1 = System.currentTimeMillis()
                        withContext(Dispatchers.Main) { status = "Analysiere …" }
                        val answer = engine!!.createConversation().use { c ->
                            c.sendMessage(Contents.of(Content.ImageFile(img.absolutePath), Content.Text(prompt))).toString()
                        }
                        val t2 = System.currentTimeMillis()
                        "$answer\n\n— Laden: ${(t1 - t0) / 1000.0} s, Antwort: ${(t2 - t1) / 1000.0} s"
                    }.getOrElse { "Fehler: ${it::class.simpleName}: ${it.message}" }
                }
                result = text; status = "Fertig."; busy = false
            }
        }

        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::analyze) }
        val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { busy = true; lifecycleScope.launch {
                withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { i -> modelFile.outputStream().use { i.copyTo(it) } } }
                hasModel = true; busy = false; status = "Modell kopiert (${modelFile.length() / 1_000_000} MB)." } }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).statusBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Foto-Test (Stickpump)", style = MaterialTheme.typography.headlineSmall)
            Text("Lokales Modell Gemma 4 E2B. Nichts verlässt das Handy, nur der Modell-Download kommt aus dem Netz.")
            Text(status)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!hasModel) {
                Button(onClick = ::download, enabled = !busy) { Text("Modell laden (ca. 2,6 GB, am besten WLAN)") }
                OutlinedButton(onClick = { pickModel.launch("*/*") }, enabled = !busy) { Text("Oder .litertlm-Datei wählen") }
            } else {
                Button(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) { Text("Foto einer Mahlzeit wählen") }
            }
            preview?.let { Image(it.asImageBitmap(), contentDescription = "Gewähltes Foto", modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) }
            if (result.isNotEmpty()) Text(result)
        }
    }
}
