package de.gymtracker.ui.settings

import de.gymtracker.core.i18n.tr
import de.gymtracker.LocalAppGraph
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import de.gymtracker.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import de.gymtracker.ui.common.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.gymtracker.shared.resources.*

/** Ein Eintrag der Lizenzseite. */
data class LicenseEntry(val name: String, val license: String, val usage: String, val source: String? = null)

/** Quellen und Lizenzen. Die Liste gehört zu `docs/DATA_SOURCES.md` und wird dort gleich gepflegt. */
val LICENSE_ENTRIES = listOf(
    LicenseEntry(
        tr("Stickpump (eigener Code, Texte, Strichfiguren und Animationen)", "Stickpump (own code, texts, stick figures and animations)"),
        tr("Alle Rechte vorbehalten, © 2026 Joshua", "All rights reserved, © 2026 Joshua"),
        tr(
            "Privat nutzen darfst du die offiziellen Builds. Kopieren, Verändern, Weitergeben und Verkaufen ist ohne Erlaubnis nicht erlaubt. " +
                "Versionen bis einschließlich 4.4.0 wurden unter der MIT-Lizenz veröffentlicht, das bleibt für diese Kopien bestehen. " +
                "Die folgenden Quellen behalten ihre eigenen Lizenzen.",
            "You may use the official builds privately. Copying, changing, redistributing and selling is not allowed without permission. Versions up to and including 4.4.0 were released under the MIT license, which remains valid for those copies. The following sources keep their own licenses.",
        ),
        "github.com/Joshiw05/stickpump",
    ),
    LicenseEntry(
        "free-exercise-db",
        tr("Unlicense (gemeinfrei)", "Unlicense (public domain)"),
        tr("Rund 880 Übungen mit Muskeln, Equipment und Anleitung. Die Namen sind englisch. Die Animationen sind eigene Strichfiguren.", "About 880 exercises with muscles, equipment and instructions. The names are English. The animations are our own stick figures."),
        "github.com/yuhonas/free-exercise-db",
    ),
    LicenseEntry(
        tr("Gerätekatalog (Hoist, Hammer Strength, Gym80)", "Machine catalog (Hoist, Hammer Strength, Gym80)"),
        tr("eigene Zusammenstellung", "own compilation"),
        tr("Gerätenamen und Modellnummern aus den öffentlichen Herstellerkatalogen (nur Fakten, keine Texte oder Bilder). Hoist, Hammer Strength und Gym80 sind Marken ihrer Inhaber, die App steht in keiner Verbindung zu ihnen. Beschreibungen und die 2D-Ausführungsanimationen der Geräte sind eigene Arbeit.", "Machine names and model numbers from the manufacturers' public catalogs (facts only, no texts or images). Hoist, Hammer Strength and Gym80 are trademarks of their owners, the app is not affiliated with them. Descriptions and the 2D animations of the machines are our own work."),
        "hoistfitness.com, lifefitness.com, gym80.de",
    ),
    LicenseEntry(
        "AndroidX Health Connect (connect-client 1.1.0)",
        "Apache License 2.0",
        tr("Liest Körpergewicht und Körperfett aus Health Connect (Daten bleiben lokal); schreibt auf Wunsch beendete Trainings als Krafttraining-Einheit.", "Reads body weight and body fat from Health Connect (data stays local); writes finished workouts as strength training sessions if you want."),
        "developer.android.com/health-and-fitness/guides/health-connect",
    ),
    LicenseEntry(
        "react-native-body-highlighter",
        "MIT, © 2022 ELABBASSI Hicham",
        tr("Umrisse der Körperkarte (Mann und Frau, vorne und hinten). Die Pfade wurden in ein eigenes Format umgewandelt, der volle Lizenztext steht unten.", "Outlines of the body map (male and female, front and back). The paths were converted into our own format, the full license text is below."),
        "github.com/HichamELBSI/react-native-body-highlighter",
    ),
    LicenseEntry(
        "AndroidX, Jetpack Compose, Material 3, Room, Navigation, Lifecycle, WorkManager",
        "Apache License 2.0",
        tr("Oberfläche, lokale Datenbank, Navigation, geplante automatische Sicherung.", "Interface, local database, navigation, scheduled automatic backup."),
        "developer.android.com/jetpack",
    ),
    LicenseEntry("CameraX", "Apache License 2.0", tr("Kamerabild für den Barcode-Scan. Bilder werden nur im Speicher ausgewertet und nie gespeichert.", "Camera image for the barcode scan. Images are only evaluated in memory and never saved."), "developer.android.com/media/camera/camerax"),
    LicenseEntry(tr("AndroidX Wear Compose, Wear Ongoing, Wear Remote Interactions und Health Services", "AndroidX Wear Compose, Wear Ongoing, Wear Remote Interactions and Health Services"), "Apache License 2.0", tr("Uhr-App: Oberfläche, Symbol auf dem Zifferblatt, Puls und Kalorien im Training.", "Watch app: interface, icon on the watch face, heart rate and calories during workouts."), "developer.android.com/wear"),
    LicenseEntry("Google Play services Wearable", "Android Software Development Kit License", tr("Abgleich zwischen Handy und Uhr-App.", "Sync between phone and watch app."), "developer.android.com/training/wearables/data/overview"),
    LicenseEntry("kotlinx-datetime 0.8.0", "Apache License 2.0", tr("Datum und Zeit.", "Date and time."), "github.com/Kotlin/kotlinx-datetime"),
    LicenseEntry("ZXing (core 3.5.3)", "Apache License 2.0", tr("Erkennt Barcodes im Kamerabild, vollständig auf dem Gerät.", "Recognizes barcodes in the camera image, entirely on the device."), "github.com/zxing/zxing"),
    LicenseEntry(tr("LiteRT-LM (0.21.0) und LiteRT", "LiteRT-LM (0.21.0) and LiteRT"), "Apache License 2.0, © Google LLC", tr("Führt unter Android das Modell der Foto-Erkennung auf dem Gerät aus.", "Runs the photo recognition model on the device on Android."), "github.com/google-ai-edge/LiteRT-LM"),
    LicenseEntry("Gemma 4 E4B", "Apache License 2.0, © Google LLC", tr("Modell der Foto-Erkennung. Nicht Teil der App, wird erst auf Wunsch geladen.", "Photo recognition model. Not part of the app, only downloaded on request."), "huggingface.co/litert-community/gemma-4-E4B-it-litert-lm"),
    LicenseEntry("Compose Multiplatform", "Apache License 2.0", tr("Gemeinsame Oberfläche für Android, iOS und die Web-App.", "Shared interface for Android, iOS and the web app."), "jetbrains.com/compose-multiplatform"),
    LicenseEntry("SQLite Wasm", tr("SQLite gemeinfrei, Paket Apache License 2.0", "SQLite public domain, package Apache License 2.0"), tr("Datenbank der Web-App.", "Database of the web app."), "sqlite.org/wasm"),
    LicenseEntry(tr("zxing-wasm mit zxing-cpp", "zxing-wasm with zxing-cpp"), "MIT, © 2023 Ze-Zheng Wu; zxing-cpp Apache License 2.0", tr("Erkennt Barcodes in der Web-App, vollständig auf dem Gerät.", "Recognizes barcodes in the web app, entirely on the device."), "github.com/Sec-ant/zxing-wasm"),
    LicenseEntry("fflate", "MIT, © Arjun Barrett", tr("Packt und liest die Sicherung in der Web-App.", "Packs and reads the backup in the web app."), "github.com/101arrowz/fflate"),
    LicenseEntry(tr("noble-curves und noble-hashes", "noble-curves and noble-hashes"), "MIT, © Paul Miller", tr("Prüft in der Web-App den Mitwirkenden-Schlüssel.", "Checks the contributor key in the web app."), "github.com/paulmillr/noble-curves"),
    LicenseEntry(tr("DejaVu Sans, Noto Emoji und Noto Sans Symbols", "DejaVu Sans, Noto Emoji and Noto Sans Symbols"), tr("Bitstream-Vera-/DejaVu-Lizenz; SIL Open Font License 1.1, © Google LLC und The Noto Project Authors", "Bitstream Vera/DejaVu license; SIL Open Font License 1.1, © Google LLC and The Noto Project Authors"), tr("Symbole und Emojis in der Web-App.", "Symbols and emojis in the web app."), "dejavu-fonts.github.io, github.com/googlefonts/noto-emoji"),
    LicenseEntry("js-joda", tr("BSD-3-Clause, © Philipp Thürwächter, Pattrick Hüper, Stephen Colebourne und Michael Nascimento Santos", "BSD-3-Clause, © Philipp Thürwächter, Pattrick Hüper, Stephen Colebourne and Michael Nascimento Santos"), tr("Zeitzonen in der Web-App. Die vollen Lizenztexte liegen der Web-App als lizenzen.txt bei.", "Time zones in the web app. The full license texts are included in the web app as lizenzen.txt."), "github.com/js-joda/js-joda"),
    LicenseEntry(tr("Kotlin, kotlinx.coroutines und kotlinx.serialization", "Kotlin, kotlinx.coroutines and kotlinx.serialization"), "Apache License 2.0", tr("Programmiersprache, Nebenläufigkeit und JSON.", "Programming language, concurrency and JSON."), "kotlinlang.org"),
    LicenseEntry(
        tr("Kraftlevel-Tabelle", "Strength level table"),
        tr("Eigene Werte", "Own values"),
        tr("Die Schwellen für die Levels sind eigene, grobe Schätzungen in Anlehnung an gängige Kraftstandards und keine übernommene Tabelle.", "The thresholds for the levels are our own rough estimates based on common strength standards, not a copied table."),
    ),
    LicenseEntry(
        tr("Körperanalyse: Studien und Schwellen", "Body analysis: studies and thresholds"),
        tr("Wissenschaftliche Veröffentlichungen, nur Zahlen als Fakten zitiert", "Scientific publications, only figures cited as facts"),
        tr(
            "Messrauschen Körperfett und Gewicht: Kutáč et al. 2015 (Inter-daily variability in body composition among young men, " +
                "J Physiol Anthropol, Tanita BC-418): Tag-zu-Tag ca. 1 %-Punkt, Woche ca. 1,2 %-Punkte. Abnahmetempo 0,5–1 % pro Woche: " +
                "Helms et al. 2014 (JISSN). Zunahmetempo 0,25–0,5 % pro Woche: Iraki et al. 2019 (Sports). Schwelle 1 %-Punkt, " +
                "Ausreißer-Grenze 2 %-Punkte, Kraft-Schwelle 2,5 % und die Phasenerkennung sind eigene Festlegungen.",
            "Measurement noise of body fat and weight: Kutáč et al. 2015 (Inter-daily variability in body composition among young men, J Physiol Anthropol, Tanita BC-418): day to day about 1 percentage point, week about 1.2 percentage points. Rate of loss 0.5–1 % per week: Helms et al. 2014 (JISSN). Rate of gain 0.25–0.5 % per week: Iraki et al. 2019 (Sports). The 1 percentage point threshold, the 2 percentage point outlier limit, the 2.5 % strength threshold and the phase detection are our own choices.",
        ),
    ),
    LicenseEntry(
        "Bundeslebensmittelschlüssel (BLS) 4.0",
        "CC BY 4.0, Max Rubner-Institut",
        tr(
            "Nährwerte von 7.137 Grundlebensmitteln und Gerichten, gerundet und auf wenige Nährwerte gekürzt. Max Rubner-Institut (2025): " +
                "Bundeslebensmittelschlüssel (BLS), Version 4.0 – Deutsche Nährstoffdatenbank. Karlsruhe. DOI: 10.25826/Data20251217-134202-0.",
            "Nutrition values of 7,137 basic foods and dishes, rounded and reduced to a few nutrients. Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0 – Deutsche Nährstoffdatenbank. Karlsruhe. DOI: 10.25826/Data20251217-134202-0.",
        ),
        "blsdb.de",
    ),
    LicenseEntry(
        "Open Food Facts",
        tr("Open Database License (ODbL) 1.0, Inhalte Database Contents License 1.0", "Open Database License (ODbL) 1.0, contents Database Contents License 1.0"),
        tr(
            "Rund 238.000 in Deutschland verkaufte Produkte mit Barcode und Nährwerten, © Open Food Facts contributors. Auszug vom 22.12.2026; " +
                "die daraus erzeugte Datenbank steht ebenfalls unter ODbL und liegt mit dem Skript im Quellcode der App. Angaben ohne Gewähr.",
            "About 238,000 products sold in Germany with barcode and nutrition values, © Open Food Facts contributors. Extract of 2026-12-22; the database created from it is also licensed under the ODbL and is part of the app's source code together with the script. No guarantee for the data.",
        ),
        "openfoodfacts.org",
    ),
    LicenseEntry(
        tr("Kalorienbedarf und Coach: Studien", "Calorie needs and coach: studies"),
        tr("Wissenschaftliche Veröffentlichungen, nur Zahlen als Fakten zitiert", "Scientific publications, only figures cited as facts"),
        tr(
            "Ruheumsatz: Mifflin et al. 1990, mit Körperfett Cunningham (geprüft von ten Haaf und Weijs 2014). Bedarf aus dem Gewichtsverlauf: Prinzip nach " +
                "Sanghvi et al. 2015. Tempo: Helms et al. 2014, Iraki et al. 2019. Eiweiß: Morton et al. 2018. Zeitfenster, Schrittgrößen und " +
                "Untergrenzen sind eigene Festlegungen. Kein Ersatz für ärztlichen Rat.",
            "Resting metabolic rate: Mifflin et al. 1990, with body fat Cunningham (validated by ten Haaf and Weijs 2014). Needs from the weight trend: principle after Sanghvi et al. 2015. Rate: Helms et al. 2014, Iraki et al. 2019. Protein: Morton et al. 2018. Time windows, step sizes and lower limits are our own choices. Not a substitute for medical advice.",
        ),
    ),
    LicenseEntry(
        tr("Referenzprojekte", "Reference projects"),
        tr("wger (AGPL), Liftosaur (AGPL), simonalveteg/workout-tracker (ohne Lizenz)", "wger (AGPL), Liftosaur (AGPL), simonalveteg/workout-tracker (no license)"),
        tr("Nur als Anregung für Konzepte gelesen. Es wurde kein Code, keine Daten und keine Grafik daraus übernommen.", "Only read as inspiration for concepts. No code, data or graphics were taken from them."),
    ),
)

private val APACHE_NOTE =
    tr(
            "Apache License, Version 2.0: Die genannten Bibliotheken werden unter dieser Lizenz verwendet. Den Lizenztext gibt es unter " +
            "www.apache.org/licenses/LICENSE-2.0.",
            "Apache License, Version 2.0: the libraries mentioned are used under this license. The license text is available at www.apache.org/licenses/LICENSE-2.0.",
        )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val assets = LocalAppGraph.current.assets
    val mit = remember { runCatching { assets.text("bodymap_LICENSE.txt").trim() }.getOrDefault("") }
    SettingsPage(tr("Lizenzen und Quellen", "Licenses and sources"), onBack) {
        LICENSE_ENTRIES.forEach { e ->
            SettingsCard(e.name) {
                Text(e.license, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text(e.usage, style = MaterialTheme.typography.bodySmall)
                e.source?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        SettingsCard("Apache License 2.0") { Text(APACHE_NOTE, style = MaterialTheme.typography.bodySmall) }
        if (mit.isNotBlank()) {
            SettingsCard(tr("MIT-Lizenz (react-native-body-highlighter)", "MIT license (react-native-body-highlighter)")) {
                Text(mit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
