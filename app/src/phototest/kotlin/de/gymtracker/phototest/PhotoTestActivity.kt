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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import de.gymtracker.GymTrackerApp
import de.gymtracker.data.nutrition.FoodItem
import org.json.JSONArray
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
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.SamplerConfig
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
@OptIn(ExperimentalMaterial3Api::class)
class PhotoTestActivity : ComponentActivity() {
    private val modelUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    private val modelFile by lazy { File(filesDir, "model.litertlm") }
    private var engine: Engine? = null

    private val prompt = "Du siehst das Foto einer Mahlzeit. Nenne nur die Lebensmittel, die du auf dem Teller als eigene Teile siehst, " +
        "mit allgemeinem deutschen Namen und Zubereitung (z. B. \"Brokkoli, gekocht\"). " +
        "Nenne keine Zutaten, die in einem anderen Teil stecken, und keine Hinweise in Klammern. Vergiss keine Beilage und keine Soße. " +
        "Gib bei Zählbarem die Anzahl an (sonst 0) und schätze die Menge in Gramm. " +
        "Antworte nur mit einer kurzen JSON-Liste: [{\"name\":\"...\",\"anzahl\":0,\"gramm\":0}]."

    private class Detected(val name: String, val count: Int, val grams: Int)

    /** Ein erkanntes Lebensmittel: Name vom Modell, Treffer aus der Datenbank (falls gefunden), Menge. */
    private class Entry(val detected: String, food: FoodItem?, grams: Int) {
        var food by mutableStateOf(food)
        var grams by mutableStateOf(grams)
    }

    private fun parse(answer: String): List<Detected> {
        val start = answer.indexOf('['); val end = answer.lastIndexOf(']')
        if (start < 0 || end < start) return emptyList()
        val arr = JSONArray(answer.substring(start, end + 1))
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val n = o.optString("name").replace(Regex("\\s*\\([^)]*\\)"), "").trim(); if (n.isEmpty()) null
            else Detected(n, o.optInt("anzahl", 0).coerceIn(0, 50), o.optDouble("gramm", 100.0).toInt().coerceIn(5, 2000))
        }
    }

    private val cooked = listOf("gekocht", "gegart", "gedünstet", "gebraten", "gebacken", "geschmort", "gegrillt", "zubereitet", "gedämpft")

    /** Bei Tellergerichten gewinnen zubereitete Einträge vor rohen. */
    private fun rank(f: FoodItem): Int {
        val n = f.name.lowercase()
        return (if (cooked.any { it in n }) 0 else 1) + (if (" roh" in n || n.endsWith("roh") || "frisch" in n) 2 else 0)
    }

    /** Nur Treffer ohne Marke und mit dem Hauptwort des Namens. Alles andere bleibt "Nicht gefunden". */
    private suspend fun lookup(name: String): FoodItem? {
        val repo = (application as GymTrackerApp).graph.foods
        val key = name.split(' ', ',').firstOrNull { it.length >= 3 }?.lowercase()?.take(5) ?: return null
        fun good(l: List<FoodItem>) = l.filter { it.brand.isBlank() && key in it.name.lowercase() }
        val hits = good(repo.search(name, 30)).ifEmpty { good(repo.search(key, 30)) }
        return hits.minByOrNull { rank(it) }
    }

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
        var status by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var waiting by remember { mutableStateOf(false) }
        var preview by remember { mutableStateOf<Bitmap?>(null) }
        var info by remember { mutableStateOf("") }
        var hasModel by remember { mutableStateOf(modelFile.exists()) }
        val entries = remember { mutableStateListOf<Entry>() }
        var editing by remember { mutableStateOf<Entry?>(null) }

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
                if (ok) { hasModel = true; status = "" }
            }
        }

        fun analyze(uri: Uri) {
            busy = true; waiting = true; info = ""; entries.clear()
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
                        val scale = 1024f / maxOf(bmp.width, bmp.height)
                        val small = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                        withContext(Dispatchers.Main) { preview = small }
                        val img = File(cacheDir, "meal.jpg").also { f -> f.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                        val t0 = System.currentTimeMillis()
                        if (engine == null) {
                            engine = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), visionBackend = Backend.CPU(), cacheDir = cacheDir.absolutePath))
                                .also { it.initialize() }
                        }
                        val answer = engine!!.createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 42))).use { c ->
                            c.sendMessage(Contents.of(Content.ImageFile(img.absolutePath), Content.Text(prompt))).toString()
                        }
                        val list = parse(answer).map { d ->
                            val food = lookup(d.name)
                            // Zählbares: Anzahl mal Portionsgewicht aus der Datenbank, sonst die Schätzung des Modells.
                            val piece = food?.portionG
                            Entry(d.name, food, if (d.count > 0 && piece != null && piece > 0) (d.count * piece).toInt() else d.grams)
                        }
                        val sec = (System.currentTimeMillis() - t0) / 1000
                        list to (if (list.isEmpty()) "Nichts erkannt. Antwort des Modells: $answer" else "Erkannt in $sec s. Rohantwort des Modells: ${answer.replace("\n", " ").take(600)}")
                    }.getOrElse { emptyList<Entry>() to "Fehler: ${it::class.simpleName}: ${it.message}" }
                }
                entries.addAll(result.first); info = result.second; waiting = false; busy = false
            }
        }

        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::analyze) }
        val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { busy = true; lifecycleScope.launch {
                withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { i -> modelFile.outputStream().use { i.copyTo(it) } } }
                hasModel = true; busy = false } }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).statusBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mahlzeit per Foto (Test)", style = MaterialTheme.typography.headlineSmall)
            if (!hasModel) {
                Text("Für die Foto-Erkennung lädt die App einmalig ein KI-Modell (ca. 2,6 GB) auf dein Handy.")
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bitte beachten", style = MaterialTheme.typography.titleSmall)
                    Text("Die Erkennung läuft komplett auf deinem Handy, deine Fotos werden nicht gesendet. Das Ergebnis ist eine Schätzung. Wie schnell sie geht und ob sie auf deinem Gerät läuft, hängt vom Handy ab: Ältere oder schwächere Geräte brauchen länger. Prüfe die Liste immer, vor allem Gerichte und Mengen.", style = MaterialTheme.typography.bodySmall)
                } }
                Text("Am besten im WLAN laden. Speicher nötig: ca. 3 GB.", style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (status.isNotEmpty()) Text(status)
                Button(onClick = ::download, enabled = !busy) { Text("Modell laden") }
                OutlinedButton(onClick = { pickModel.launch("*/*") }, enabled = !busy) { Text("Oder .litertlm-Datei wählen") }
            } else {
                Button(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) { Text("Foto einer Mahlzeit wählen") }
                preview?.let { Image(it.asImageBitmap(), contentDescription = "Gewähltes Foto", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                if (waiting) Waiting()
                if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall)
                if (entries.isNotEmpty()) {
                    Text("Erkannt auf dem Foto. Tippe auf ein Lebensmittel, um es zu ändern.", style = MaterialTheme.typography.bodySmall)
                    entries.toList().forEach { e ->
                        val n = e.food?.per100?.forAmount(e.grams.toDouble())
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { editing = e }) {
                                Text(e.food?.name ?: "Nicht gefunden: ${e.detected}", style = MaterialTheme.typography.titleSmall)
                                Text(if (n != null) "${n.kcal.toInt()} kcal · ${n.proteinG.toInt()} g Eiweiß" else "Tippen und in der Datenbank suchen", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(onClick = { e.grams = (e.grams - 10).coerceAtLeast(10) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("−") }
                            Text("${e.grams} g", Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            OutlinedButton(onClick = { e.grams += 10 }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("+") }
                            TextButton(onClick = { entries.remove(e) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("✕") }
                        }
                        HorizontalDivider()
                    }
                    OutlinedButton(onClick = { val e = Entry("", null, 100); entries.add(e); editing = e }) { Text("+ Lebensmittel hinzufügen") }
                    val sum = entries.fold(de.gymtracker.core.nutrition.Nutrients()) { acc, e -> acc + (e.food?.per100?.forAmount(e.grams.toDouble()) ?: de.gymtracker.core.nutrition.Nutrients()) }
                    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                        Text("${sum.kcal.toInt()} kcal", style = MaterialTheme.typography.titleLarge)
                        Text("Eiweiß ${sum.proteinG.toInt()} g · Kohlenhydrate ${sum.carbsG.toInt()} g · Fett ${sum.fatG.toInt()} g (aus der Stickpump-Datenbank)", style = MaterialTheme.typography.bodySmall)
                    } }
                }
            }
        }

        editing?.let { e ->
            var q by remember(e) { mutableStateOf(e.detected) }
            var hits by remember(e) { mutableStateOf<List<FoodItem>>(emptyList()) }
            LaunchedEffect(q) {
                hits = if (q.isBlank()) emptyList() else (application as GymTrackerApp).graph.foods.search(q, 20)
            }
            ModalBottomSheet(onDismissRequest = { editing = null }) {
                Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Was ist das wirklich?", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(q, { q = it }, label = { Text("Datenbank durchsuchen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        hits.forEach { f ->
                            Row(Modifier.fillMaxWidth().clickable { e.food = f; editing = null }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(f.name + if (f.brand.isNotBlank()) " (${f.brand})" else "", Modifier.weight(1f))
                                Text("${f.per100.kcal.toInt()} kcal/100 g", style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    /** Warteanimation: Strichmännchen mit Hantel, solange das Modell rechnet. */
    @Composable
    private fun Waiting() {
        val t by rememberInfiniteTransition(label = "lift").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t")
        val green = Color(0xFF1D6B4F)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Canvas(Modifier.size(120.dp)) {
                val u = size.width / 120f; val st = Stroke(5f * u, cap = StrokeCap.Round)
                fun o(x: Float, y: Float) = Offset(x * u, y * u)
                drawCircle(green, 9f * u, o(60f, 30f))
                drawLine(green, o(60f, 40f), o(60f, 80f), st.width, StrokeCap.Round)
                drawLine(green, o(60f, 80f), o(48f, 108f), st.width, StrokeCap.Round)
                drawLine(green, o(60f, 80f), o(72f, 108f), st.width, StrokeCap.Round)
                val bar = 44f - 22f * t
                drawLine(green, o(60f, 52f), o(42f, (bar + 16f)), st.width, StrokeCap.Round)
                drawLine(green, o(60f, 52f), o(78f, (bar + 16f)), st.width, StrokeCap.Round)
                drawLine(green, o(22f, bar + 14f), o(98f, bar + 14f), 6f * u, StrokeCap.Round)
                drawCircle(Color(0xFF555555), 8f * u, o(22f, bar + 14f)); drawCircle(Color(0xFF555555), 8f * u, o(98f, bar + 14f))
            }
            Text("Foto wird analysiert … das dauert je nach Handy 15 bis 30 Sekunden.", style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
