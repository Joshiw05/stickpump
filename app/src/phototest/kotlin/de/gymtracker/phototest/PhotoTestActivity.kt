package de.gymtracker.phototest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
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
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Test-Werkzeug (nur Build-Typ "phototest"): Foto wählen, lokales Modell (Gemma 4 E4B über LiteRT-LM) nennt
 * die Lebensmittel mit geschätzten Gramm. Misst Ladezeit und Antwortzeit. Gehört nicht zur ausgelieferten App.
 */
@OptIn(ExperimentalMaterial3Api::class)
class PhotoTestActivity : ComponentActivity() {
    private val modelUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm"
    private val modelFile by lazy { File(filesDir, "model-e4b.litertlm") }
    private var engine: Engine? = null

    private fun prompt(hint: String) = PhotoPrompt.build(hint)
    /** Ein erkanntes Lebensmittel: Name vom Modell, Treffer aus der Datenbank (falls gefunden), Menge und übliche Portion. */
    private class Entry(val detected: String, food: FoodItem?, grams: Int, val portionG: Int? = null, substitute: Boolean = false, remembered: Boolean = false, val note: String? = null) {
        /** Nur ein ähnlicher Eintrag, bis der Nutzer selbst einen auswählt. */
        var substitute by mutableStateOf(substitute)
        /** Aus einer früheren Auswahl des Nutzers. */
        var remembered by mutableStateOf(remembered)
        var food by mutableStateOf(food)
        var grams by mutableStateOf(grams)
    }

    private val aliases by lazy { assets.open("food_alias.tsv").bufferedReader().useLines(FoodMatch::loadAliases) }
    /** Merkt sich, welchen Eintrag der Nutzer für einen erkannten Namen ausgewählt hat. Bleibt auf dem Handy, je Name in der Liste löschbar. */
    private val corrections by lazy { getSharedPreferences("photo_corrections", MODE_PRIVATE) }

    private suspend fun remembered(name: String): FoodItem? {
        val key = FoodMatch.normalize(name)
        val food = corrections.getLong(key, 0L).takeIf { it != 0L }?.let { (application as GymTrackerApp).graph.foods.byId(it) } ?: return null
        // Aus früheren Fassungen kann hier noch ein Belag statt des Gerichts stehen.
        if (FoodMatch.isToppingOnly(name, food.name)) { corrections.edit().remove(key).apply(); return null }
        return food
    }

    private fun remember(name: String, food: FoodItem) {
        val id = food.foodId ?: return
        if (name.isNotBlank() && !FoodMatch.isToppingOnly(name, food.name)) corrections.edit().putLong(FoodMatch.normalize(name), id).apply()
    }

    private suspend fun toEntries(found: List<FoodMatch.Detected>): List<Entry> {
        val repo = (application as GymTrackerApp).graph.foods
        val own = found.associateWith { remembered(it.name) }
        // Selbst gewählte Lebensmittel bleiben unangetastet.
        val auto = FoodMatch.withoutDoubleSauce(found.map { it to if (own[it] == null) FoodMatch.find(it.name, aliases) else null })
        return auto.map { (d, match) ->
            val chosen = own[d]
            Entry(d.name, chosen ?: match?.let { repo.byId(it.target.foodId) }, d.grams, match?.target?.portionG, substitute = match?.exact == false, remembered = chosen != null, note = d.note)
        }
    }

    /** Vergisst die gemerkte Auswahl und nimmt wieder den Vorschlag der App. */
    private suspend fun forget(e: Entry) {
        corrections.edit().remove(FoodMatch.normalize(e.detected)).apply()
        val match = FoodMatch.find(e.detected, aliases)
        e.food = match?.let { (application as GymTrackerApp).graph.foods.byId(it.target.foodId) }
        e.substitute = match?.exact == false; e.remembered = false
    }

    private val engineState by lazy { getSharedPreferences("photo_engine", MODE_PRIVATE) }

    /**
     * Öffnet das Modell mit "Speculative Decoding" (gleiche Antwort, schneller). Stürzt die App dabei ab oder schlägt das Öffnen fehl,
     * steht [FAST_PENDING] beim nächsten Mal noch und das Modell läuft dauerhaft ohne diese Beschleunigung.
     */
    private fun openEngine(): Engine {
        fun open(fast: Boolean) = Engine(EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), visionBackend = Backend.CPU(), cacheDir = cacheDir.absolutePath,
            speculativeDecodingConfig = SpeculativeDecodingConfig(if (fast) SpeculativeDecodingMode.ON else SpeculativeDecodingMode.OFF))).also { it.initialize() }
        if (engineState.getBoolean(FAST_PENDING, false)) engineState.edit().putBoolean(FAST_BROKEN, true).remove(FAST_PENDING).commit()
        if (engineState.getBoolean(FAST_BROKEN, false)) return open(false)
        engineState.edit().putBoolean(FAST_PENDING, true).commit()
        return runCatching { open(true) }.getOrElse {
            engineState.edit().putBoolean(FAST_BROKEN, true).remove(FAST_PENDING).commit()
            open(false)
        }
    }

    /** Lädt das Foto aufrecht (Handys speichern die Drehung oft nur als Vermerk) und auf höchstens [max] Pixel verkleinert. */
    private fun loadUpright(uri: Uri, max: Int): Bitmap {
        val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, it) }
        val options = BitmapFactory.Options().apply { inSampleSize = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= max) inSampleSize *= 2 }
        val raw = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "Das Bild lässt sich nicht lesen." }
        val degrees = when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = minOf(1f, max.toFloat() / maxOf(raw.width, raw.height))
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postScale(scale, scale); postRotate(degrees) }, true)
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
        var photo by remember { mutableStateOf<Uri?>(null) }
        var hint by remember { mutableStateOf("") }
        var info by remember { mutableStateOf("") }
        var hasModel by remember { mutableStateOf(modelFile.exists()) }
        val entries = remember { mutableStateListOf<Entry>() }
        var editing by remember { mutableStateOf<Entry?>(null) }

        val dl by ModelDownloadService.state.collectAsState()
        LaunchedEffect(dl.finished) { if (dl.finished && modelFile.exists()) { hasModel = true; status = "" } }
        val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

        fun download() {
            // Ohne Benachrichtigungserlaubnis läuft der Dienst trotzdem, nur die Anzeige fehlt.
            if (android.os.Build.VERSION.SDK_INT >= 33) notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            ModelDownloadService.start(this@PhotoTestActivity, modelUrl, modelFile)
        }

        fun analyze(uri: Uri) {
            busy = true; waiting = true; info = ""; entries.clear()
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val full = loadUpright(uri, 1024)
                        withContext(Dispatchers.Main) { preview = full }
                        val img = File(cacheDir, "meal.jpg").also { f -> f.outputStream().use { full.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                        val t0 = System.currentTimeMillis()
                        if (engine == null) {
                            engine = openEngine()
                        }
                        val answer = engine!!.createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 42), maxOutputToken = 300)).use { c ->
                            c.sendMessage(Contents.of(Content.ImageFile(img.absolutePath), Content.Text(PhotoPrompt.build(hint)))).toString()
                        }
                        engineState.edit().remove(FAST_PENDING).apply()
                        val list = toEntries(HintRules.apply(FoodMatch.parse(answer), hint, aliases))
                        val sec = (System.currentTimeMillis() - t0) / 1000
                        list to (if (list.isEmpty()) "Nichts erkannt. Antwort des Modells: $answer" else "Erkannt in $sec s. Rohantwort des Modells: ${answer.replace("\n", " ").take(600)}")
                    }.getOrElse { emptyList<Entry>() to "Fehler: ${it::class.simpleName}: ${it.message}" }
                }
                entries.addAll(result.first); info = result.second; waiting = false; busy = false
            }
        }

        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                photo = uri; entries.clear(); info = ""
                lifecycleScope.launch { preview = withContext(Dispatchers.IO) { runCatching { loadUpright(uri, 1024) }.getOrNull() } }
            }
        }
        val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) { busy = true; lifecycleScope.launch {
                withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { i -> modelFile.outputStream().use { i.copyTo(it) } } }
                hasModel = true; busy = false } }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).statusBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mahlzeit per Foto (Test)", style = MaterialTheme.typography.headlineSmall)
            if (!hasModel) {
                Text("Für die Foto-Erkennung lädt die App einmalig ein KI-Modell (ca. 3,7 GB) auf dein Handy.")
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bitte beachten", style = MaterialTheme.typography.titleSmall)
                    Text("Die Erkennung läuft komplett auf deinem Handy, deine Fotos werden nicht gesendet. Das Ergebnis ist eine Schätzung. Wie schnell sie geht und ob sie auf deinem Gerät läuft, hängt vom Handy ab: Ältere oder schwächere Geräte brauchen länger. Prüfe die Liste immer, vor allem Gerichte und Mengen.", style = MaterialTheme.typography.bodySmall)
                } }
                Text("Am besten im WLAN laden. Speicher nötig: ca. 4,5 GB.", style = MaterialTheme.typography.bodySmall)
                if (busy || dl.running) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (dl.running || dl.message.isNotEmpty()) Text(dl.message)
                if (File(filesDir, "model-e4b.litertlm.part").exists() && !dl.running) Text("Angefangener Download vorhanden, er wird fortgesetzt.", style = MaterialTheme.typography.bodySmall)
                Text("Der Download läuft weiter, auch wenn das Display sich sperrt. Bei einem Abbruch geht er an der gleichen Stelle weiter.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = ::download, enabled = !busy && !dl.running) { Text(if (File(filesDir, "model-e4b.litertlm.part").exists()) "Download fortsetzen" else "Modell laden") }
                OutlinedButton(onClick = { pickModel.launch("*/*") }, enabled = !busy) { Text("Oder .litertlm-Datei wählen") }
            } else {
                Button(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) { Text("Foto einer Mahlzeit wählen") }
                preview?.let { Image(it.asImageBitmap(), contentDescription = "Gewähltes Foto", modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                photo?.let { uri ->
                    OutlinedTextField(hint, { hint = it.take(200) }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Hinweis (freiwillig)") }, placeholder = { Text("z. B. Pizza, 30 cm oder Braten, 3 Klöße") },
                        supportingText = { Text("Hilft beim Erkennen und Schätzen: Gericht, Größe, Gewicht oder was man nicht sieht.") })
                    Button(onClick = { analyze(uri) }, enabled = !busy) { Text(if (entries.isEmpty()) "Foto auswerten" else "Neu auswerten") }
                }
                if (waiting) Waiting()
                if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall)
                if (entries.isNotEmpty()) {
                    Text("Erkannt auf dem Foto. Tippe auf ein Lebensmittel, um es zu ändern.", style = MaterialTheme.typography.bodySmall)
                    entries.toList().forEach { e ->
                        val n = e.food?.per100?.forAmount(e.grams.toDouble())
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { editing = e }) {
                                Text(e.food?.name ?: "Nicht gefunden: ${e.detected}", style = MaterialTheme.typography.titleSmall)
                                if (e.substitute && e.food != null) Text("Ersatz für „${e.detected}“, bitte prüfen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                if (e.remembered) Text("Deine gemerkte Auswahl für „${e.detected}“", style = MaterialTheme.typography.bodySmall)
                                e.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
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
                    Text("Menge", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(if (e.grams == 0) "" else e.grams.toString(), { t -> e.grams = t.filter(Char::isDigit).take(4).toIntOrNull() ?: 0 },
                        suffix = { Text("g") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    e.portionG?.let { p -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Klein" to p * 2 / 3, "Mittel" to p, "Groß" to p * 3 / 2).forEach { (label, g) ->
                            FilterChip(selected = e.grams == g, onClick = { e.grams = g }, label = { Text("$label, $g g") })
                        }
                    } }
                    if (e.remembered) TextButton(onClick = { editing = null; lifecycleScope.launch { forget(e) } }) { Text("Gemerkte Auswahl löschen und Vorschlag der App nehmen") }
                    Text("Was ist das wirklich?", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(q, { q = it }, label = { Text("Datenbank durchsuchen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                        hits.forEach { f ->
                            Row(Modifier.fillMaxWidth().clickable {
                                e.food = f; e.substitute = false; e.remembered = false; editing = null
                                remember(e.detected, f)
                            }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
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
            Text("Foto wird analysiert … das kann je nach Handy bis zu einer Minute dauern.", style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

private const val FAST_PENDING = "fast_pending"
private const val FAST_BROKEN = "fast_broken"
