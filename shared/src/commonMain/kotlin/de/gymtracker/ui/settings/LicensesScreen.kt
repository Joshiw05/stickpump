package de.gymtracker.ui.settings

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
import androidx.compose.material3.IconButton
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
        "Stickpump (eigener Code, Texte, Strichfiguren und Animationen)",
        "Alle Rechte vorbehalten, © 2026 Joshua",
        "Privat nutzen darfst du die offiziellen Builds. Kopieren, Verändern, Weitergeben und Verkaufen ist ohne Erlaubnis nicht erlaubt. " +
            "Versionen bis einschließlich 4.4.0 wurden unter der MIT-Lizenz veröffentlicht, das bleibt für diese Kopien bestehen. " +
            "Die folgenden Quellen behalten ihre eigenen Lizenzen.",
        "github.com/Joshiw05/stickpump",
    ),
    LicenseEntry(
        "free-exercise-db",
        "Unlicense (gemeinfrei)",
        "Rund 880 Übungen mit Muskeln, Equipment und Anleitung. Die Namen sind englisch. Die Animationen sind eigene Strichfiguren.",
        "github.com/yuhonas/free-exercise-db",
    ),
    LicenseEntry(
        "Gerätekatalog (Hoist, Hammer Strength, Gym80)",
        "eigene Zusammenstellung",
        "Gerätenamen und Modellnummern aus den öffentlichen Herstellerkatalogen (nur Fakten, keine Texte oder Bilder). Hoist, Hammer Strength und Gym80 sind Marken ihrer Inhaber, die App steht in keiner Verbindung zu ihnen. Beschreibungen und die 2D-Ausführungsanimationen der Geräte sind eigene Arbeit.",
        "hoistfitness.com, lifefitness.com, gym80.de",
    ),
    LicenseEntry(
        "AndroidX Health Connect (connect-client 1.1.0)",
        "Apache License 2.0",
        "Liest Körpergewicht und Körperfett aus Health Connect (Daten bleiben lokal); schreibt auf Wunsch beendete Trainings als Krafttraining-Einheit.",
        "developer.android.com/health-and-fitness/guides/health-connect",
    ),
    LicenseEntry(
        "react-native-body-highlighter",
        "MIT, © 2022 ELABBASSI Hicham",
        "Umrisse der Körperkarte (Mann und Frau, vorne und hinten). Die Pfade wurden in ein eigenes Format umgewandelt, der volle Lizenztext steht unten.",
        "github.com/HichamELBSI/react-native-body-highlighter",
    ),
    LicenseEntry(
        "AndroidX, Jetpack Compose, Material 3, Room, Navigation, Lifecycle, WorkManager",
        "Apache License 2.0",
        "Oberfläche, lokale Datenbank, Navigation, geplante automatische Sicherung.",
        "developer.android.com/jetpack",
    ),
    LicenseEntry("CameraX", "Apache License 2.0", "Kamerabild für den Barcode-Scan. Bilder werden nur im Speicher ausgewertet und nie gespeichert.", "developer.android.com/media/camera/camerax"),
    LicenseEntry("AndroidX Wear Compose, Wear Ongoing, Wear Remote Interactions und Health Services", "Apache License 2.0", "Uhr-App: Oberfläche, Symbol auf dem Zifferblatt, Puls und Kalorien im Training.", "developer.android.com/wear"),
    LicenseEntry("Google Play services Wearable", "Android Software Development Kit License", "Abgleich zwischen Handy und Uhr-App.", "developer.android.com/training/wearables/data/overview"),
    LicenseEntry("kotlinx-datetime 0.8.0", "Apache License 2.0", "Datum und Zeit.", "github.com/Kotlin/kotlinx-datetime"),
    LicenseEntry("ZXing (core 3.5.3)", "Apache License 2.0", "Erkennt Barcodes im Kamerabild, vollständig auf dem Gerät.", "github.com/zxing/zxing"),
    LicenseEntry("Compose Multiplatform", "Apache License 2.0", "Gemeinsame Oberfläche für Android, iOS und die Web-App.", "jetbrains.com/compose-multiplatform"),
    LicenseEntry("SQLite Wasm", "SQLite gemeinfrei, Paket Apache License 2.0", "Datenbank der Web-App.", "sqlite.org/wasm"),
    LicenseEntry("zxing-wasm mit zxing-cpp", "MIT, © 2023 Ze-Zheng Wu; zxing-cpp Apache License 2.0", "Erkennt Barcodes in der Web-App, vollständig auf dem Gerät.", "github.com/Sec-ant/zxing-wasm"),
    LicenseEntry("fflate", "MIT, © Arjun Barrett", "Packt und liest die Sicherung in der Web-App.", "github.com/101arrowz/fflate"),
    LicenseEntry("noble-curves und noble-hashes", "MIT, © Paul Miller", "Prüft in der Web-App den Mitwirkenden-Schlüssel.", "github.com/paulmillr/noble-curves"),
    LicenseEntry("DejaVu Sans, Noto Emoji und Noto Sans Symbols", "Bitstream-Vera-/DejaVu-Lizenz; SIL Open Font License 1.1, © Google LLC und The Noto Project Authors", "Symbole und Emojis in der Web-App.", "dejavu-fonts.github.io, github.com/googlefonts/noto-emoji"),
    LicenseEntry("js-joda", "BSD-3-Clause, © Philipp Thürwächter, Pattrick Hüper, Stephen Colebourne und Michael Nascimento Santos", "Zeitzonen in der Web-App. Die vollen Lizenztexte liegen der Web-App als lizenzen.txt bei.", "github.com/js-joda/js-joda"),
    LicenseEntry("Kotlin, kotlinx.coroutines und kotlinx.serialization", "Apache License 2.0", "Programmiersprache, Nebenläufigkeit und JSON.", "kotlinlang.org"),
    LicenseEntry(
        "Kraftlevel-Tabelle",
        "Eigene Werte",
        "Die Schwellen für die Levels sind eigene, grobe Schätzungen in Anlehnung an gängige Kraftstandards und keine übernommene Tabelle.",
    ),
    LicenseEntry(
        "Körperanalyse: Studien und Schwellen",
        "Wissenschaftliche Veröffentlichungen, nur Zahlen als Fakten zitiert",
        "Messrauschen Körperfett und Gewicht: Kutáč et al. 2015 (Inter-daily variability in body composition among young men, " +
            "J Physiol Anthropol, Tanita BC-418): Tag-zu-Tag ca. 1 %-Punkt, Woche ca. 1,2 %-Punkte. Abnahmetempo 0,5–1 % pro Woche: " +
            "Helms et al. 2014 (JISSN). Zunahmetempo 0,25–0,5 % pro Woche: Iraki et al. 2019 (Sports). Schwelle 1 %-Punkt, " +
            "Ausreißer-Grenze 2 %-Punkte, Kraft-Schwelle 2,5 % und die Phasenerkennung sind eigene Festlegungen.",
    ),
    LicenseEntry(
        "Bundeslebensmittelschlüssel (BLS) 4.0",
        "CC BY 4.0, Max Rubner-Institut",
        "Nährwerte von 7.137 Grundlebensmitteln und Gerichten, gerundet und auf wenige Nährwerte gekürzt. Max Rubner-Institut (2025): " +
            "Bundeslebensmittelschlüssel (BLS), Version 4.0 – Deutsche Nährstoffdatenbank. Karlsruhe. DOI: 10.25826/Data20251217-134202-0.",
        "blsdb.de",
    ),
    LicenseEntry(
        "Open Food Facts",
        "Open Database License (ODbL) 1.0, Inhalte Database Contents License 1.0",
        "Rund 238.000 in Deutschland verkaufte Produkte mit Barcode und Nährwerten, © Open Food Facts contributors. Auszug vom 22.12.2026; " +
            "die daraus erzeugte Datenbank steht ebenfalls unter ODbL und liegt mit dem Skript im Quellcode der App. Angaben ohne Gewähr.",
        "openfoodfacts.org",
    ),
    LicenseEntry(
        "Kalorienbedarf und Coach: Studien",
        "Wissenschaftliche Veröffentlichungen, nur Zahlen als Fakten zitiert",
        "Ruheumsatz: Mifflin et al. 1990, mit Körperfett Cunningham (geprüft von ten Haaf und Weijs 2014). Bedarf aus dem Gewichtsverlauf: Prinzip nach " +
            "Sanghvi et al. 2015. Tempo: Helms et al. 2014, Iraki et al. 2019. Eiweiß: Morton et al. 2018. Zeitfenster, Schrittgrößen und " +
            "Untergrenzen sind eigene Festlegungen. Kein Ersatz für ärztlichen Rat.",
    ),
    LicenseEntry(
        "Referenzprojekte",
        "wger (AGPL), Liftosaur (AGPL), simonalveteg/workout-tracker (ohne Lizenz)",
        "Nur als Anregung für Konzepte gelesen. Es wurde kein Code, keine Daten und keine Grafik daraus übernommen.",
    ),
)

private const val APACHE_NOTE =
    "Apache License, Version 2.0: Die genannten Bibliotheken werden unter dieser Lizenz verwendet. Den Lizenztext gibt es unter " +
        "www.apache.org/licenses/LICENSE-2.0."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val assets = LocalAppGraph.current.assets
    val mit = remember { runCatching { assets.text("bodymap_LICENSE.txt").trim() }.getOrDefault("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lizenzen und Quellen") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LICENSE_ENTRIES.forEach { e ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(e.name, style = MaterialTheme.typography.titleSmall)
                    Text(e.license, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text(e.usage, style = MaterialTheme.typography.bodySmall)
                    e.source?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                HorizontalDivider()
            }
            Text(APACHE_NOTE, style = MaterialTheme.typography.bodySmall)
            if (mit.isNotBlank()) {
                Text("MIT-Lizenz (react-native-body-highlighter)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(mit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
