# Datenquellen und Lizenzen

Der eigene Code, die Texte, Strichfiguren und Animationen von Stickpump stehen seit Dezember 2026 unter „Alle Rechte vorbehalten“ (siehe `LICENSE`). Versionen bis einschließlich 4.4.0 wurden unter MIT veröffentlicht (Text: `docs/LICENSE-MIT-bis-4.4.0.txt`). Die Lizenzen der unten genannten Quellen bleiben unverändert, ihre Hinweise und Pflichten (MIT-Hinweis der Körperkarte, ODbL für `assets/foods.db` samt `scripts/build_foods.py`, CC BY 4.0 für BLS, Apache-2.0-Bibliotheken) gelten weiter.

| Quelle | Verwendung | Lizenz | Status |
|---|---|---|---|
| yuhonas/free-exercise-db | Seed-Übungen (Namen, Muskeln, Anleitungen); Bilder seit 1.1.1 nicht mehr verwendet | Unlicense (Public Domain) | verwendet |
| Eigene Übersetzung (exercise_names_de.json) | Deutsche Übungs- und Gerätenamen, selbst erstellt | eigene Arbeit | verwendet |
| HichamELBSI/react-native-body-highlighter | SVG-Pfade der Body-Map (männliche und weibliche Figur, Vorder-/Rückseite), per `scripts/convert_bodymap.py` nach `assets/bodymap.json` und `assets/bodymap_female.json` konvertiert | MIT, Hinweis unter der Körperkarte, Lizenztext in `assets/bodymap_LICENSE.txt` | verwendet (Phase 9) |
| Volumen-Landmarks (MV/MEV/MAV/MRV) | Default-Werte, vom Nutzer editierbar (Einstellungen > Volumen-Richtwerte) | eigene Defaults, an gängige Hypertrophie-Literatur angelehnt | verwendet (Phase 10) |
| Gerätekatalog Hoist (ROC-IT Selectorized und Plate Loaded), Hammer Strength (MTS, Plate-Loaded), Gym80 (Sygnum, Pure Kraft) | `assets/machines.json`, erzeugt von `scripts/build_machines.py`: nur Gerätenamen und Modellnummern (Fakten) aus hoistfitness.com, lifefitness.com, gym80.de (Stand 2026-12-19); Beschreibungen eigene deutsche Texte; keine Herstellerbilder. Markennamen nur zur Identifikation | eigene Zusammenstellung, Marken gehören den Herstellern | verwendet |
| Volumen-Landmarks, vordere Schulter | Renaissance Periodization, "Front Delt Hypertrophy Training Tips" (https://rpstrength.com/front-delt-training-tips-hypertrophy/), abgerufen 2026-12-25: MV 0-2, MEV 0-2, MAV 4-8, MRV 8-12 Sätze/Woche; Brust-Übungen liefern oft schon den ganzen Reiz. Unsere Defaults 0 / 2 / 8 / 12 liegen in diesen Spannen (nur Zahlen als Orientierung, nichts kopiert). MV 0 ist gewollt: Jeder Satz über Brustpressen zählt als Erhalt, "Aufbau" braucht mindestens 2 gewichtete Sätze. | Richtwerte, editierbar | verwendet |
| Volumen-Landmarks MEV für Nacken (2), Gesäß (4), Adduktoren (3), Abduktoren (3) | Keine Quelle gefunden (RP-Hauptseite nennt dafür keine Zahlen). Eigene Schätzung, damit ein einzelner Nebenmuskel-Satz nicht schon als Aufbau gilt. | eigene Schätzung, editierbar | verwendet |
| Volumen-Landmarks MEV für Bauch (4) | Keine Quelle, eigene Schätzung nach Wahl von Joshua (Dezember 2026): Aufbau ab 4 gewichteten Sätzen pro Woche (vorher 2). Seitlicher Bauch ist keine eigene Muskelgruppe und zählt mit. | eigene Schätzung, editierbar | verwendet |
| Gerätekatalog Hoist (ROC-IT Selectorized), Hammer Strength (MTS, Plate-Loaded), Gym80 (Sygnum, Pure Kraft) | `assets/machines.json`, erzeugt von `scripts/build_machines.py`: nur Gerätenamen und Modellnummern (Fakten) aus hoistfitness.com, lifefitness.com, gym80.de (Stand 2026-12-19); Beschreibungen eigene deutsche Texte; keine Herstellerbilder. Markennamen nur zur Identifikation | eigene Zusammenstellung, Marken gehören den Herstellern | verwendet |
| Bewegungsanimationen | Geräte: eigene 2D-Animationen (`core/.../machines/MotionLibrary.kt`, selbst entworfen, Canvas). Alle übrigen Übungen ebenfalls eigene Strichfiguren (`FreeMotions`, Zuordnung `MotionResolver`) | eigene Arbeit | verwendet |
| androidx.health.connect:connect-client 1.1.0 | Lesen von Körpergewicht und Körperfett aus Health Connect (lokale Speicherung in `body_metric`); seit Phase 16b optional Schreiben beendeter Trainings als `ExerciseSessionRecord` | Apache License 2.0 | verwendet (Phase 12) |
| androidx.camera (CameraX) 1.4.2 | Kamerabild für den Barcode-Scan, Auswertung nur im Speicher | Apache License 2.0 | verwendet (Ernährung E5) |
| com.google.zxing:core 3.5.3 | Erkennt EAN- und UPC-Codes auf dem Gerät. Statt ML Kit, weil quelloffen, klein und ohne Google-Dienste | Apache License 2.0 | verwendet (Ernährung E5) |
| com.google.android.gms:play-services-wearable 19.0.0 | Abgleich zwischen Handy und Uhr-App über Bluetooth (Wearable Data Layer) | Android Software Development Kit License | verwendet (Uhren-App) |
| androidx.health:health-services-client 1.1.0 | Puls und Kalorien auf der Uhr | Apache License 2.0 | verwendet (Uhren-App) |
| androidx.wear.compose 1.5.6, androidx.wear:wear-ongoing 1.1.0, androidx.wear:wear-remote-interactions 1.2.0 | Oberfläche der Uhr-App, Symbol auf dem Zifferblatt, Öffnen der Uhr-App vom Handy aus | Apache License 2.0 | verwendet (Uhren-App) |
| org.jetbrains.kotlinx:kotlinx-datetime 0.8.0 | Datum und Zeit ohne java.time, damit der Code auch auf iOS läuft | Apache License 2.0 | verwendet |
| org.jetbrains.kotlinx:kotlinx-serialization-json 1.9.0 | Liest und schreibt JSON auf Android und iOS (statt org.json) | Apache License 2.0 | verwendet |
| JetBrains Compose Multiplatform 1.10.3, Web-App 1.13.0 (mit Navigation, Lifecycle, Ressourcen) | Gemeinsame Oberfläche für Android, iOS und die Web-App | Apache License 2.0 | verwendet |
| SQLite Wasm (@sqlite.org/sqlite-wasm 3.55.0) | Datenbank der Web-App im Browser | SQLite gemeinfrei, Paket Apache License 2.0 | verwendet (nur Web-App) |
| zxing-wasm 3.1.9 (enthält zxing-cpp) | Barcode-Scan der Web-App, Auswertung nur im Speicher | MIT, © 2023 Ze-Zheng Wu; zxing-cpp Apache License 2.0 | verwendet (nur Web-App) |
| fflate 0.8.4 | Sicherungs-ZIP der Web-App packen und lesen | MIT, © Arjun Barrett | verwendet (nur Web-App) |
| @noble/curves 2.5.2 mit @noble/hashes 2.5.1 | Prüft in der Web-App die Signatur der Mitwirkenden-Schlüssel (P-256) | MIT, © Paul Miller | verwendet (nur Web-App) |
| DejaVu Sans, Noto Emoji, Noto Sans Symbols (Auszüge) | Symbole und Emojis in der Web-App | Bitstream-Vera-/DejaVu-Lizenz; SIL Open Font License 1.1, © Google LLC und The Noto Project Authors | verwendet (nur Web-App), Texte in `web/fonts/` |
| js-joda | Zeitzonen für kotlinx-datetime in der Web-App | BSD-3-Clause, © Philipp Thürwächter, Pattrick Hüper, Stephen Colebourne, Michael Nascimento Santos | verwendet (nur Web-App) |
| androidx.sqlite:sqlite-bundled 2.6.2 | Mitgelieferte SQLite-Version, nur in der iOS-App | Apache License 2.0, SQLite gemeinfrei | verwendet |
| AndroidX/Compose/Room/WorkManager/Kotlin | Bibliotheken (siehe `gradle/libs.versions.toml`) | Apache License 2.0 | verwendet |
| Stärkestandards (Levels) | `assets/strength_standards.json`: eigene, grobe Richtwerte (Vielfaches des Körpergewichts fürs geschätzte 1RM), keine Übernahme proprietärer Tabellen; Hantelübungen je Hantel; Frauen-Faktor 0,6 (Oberkörper) / 0,75 (Unterkörper) | selbst erstellt, frei editierbar | verwendet (Phase 9) |
| CSV-Formate Strong und Hevy (Phase 16b) | Nur Spaltennamen, Datums-/Dauerformate und Satztyp-Kürzel als Fakten für den eigenen Parser (`core/.../io/WorkoutCsv.kt`). Geprüft am 2026-12-20 an: repstack.pages.dev/tools/strong-csv-template (Strong-Kopfzeile, Komma), aebel-shajan.github.io/notes/projects/gym-data-analysis (Strong mit Semikolon, `Weight Unit`, `Workout Duration`), gist.github.com/jaimergp/3d5a858a2d09954a834cc193b5f3766e (Strong-Datum `yyyy-MM-dd HH:mm:ss`, Dauer "1h 05m"), help.hevyapp.com (Hevy: Gewichte in kg). Hevy-Spalten (`title, start_time, …, weight_kg/weight_lbs, rpe`) und Datum "26 Jul 2024, 07:32" nach bekannten Exporten; der Parser liest kopfzeilenbasiert und toleriert Varianten | kein Code, keine Daten übernommen (nur Formatbeschreibung) | verwendet (Phase 16b) |
| Programmvorlagen (Phase 16b) | `core/.../program/ProgramTemplates.kt`: Ganzkörper, Ober/Unter, Push/Pull/Beine, Kraftblock im 5/3/1-Stil. Nur allgemein bekannte Aufbauprinzipien (Split, Wochenwelle 5/3/1 mit Trainingsmaximum), Übungsauswahl und alle Texte eigene Formulierung; Übungen über free-exercise-db-IDs | eigene Arbeit | verwendet |
| Erholungsmodell (Phase 16b) | `core/.../stats/Recovery.kt`: eigene, grobe Heuristik (linearer Abbau 48/60/72 h je Muskelgröße), keine übernommene Formel oder Tabelle | eigene Arbeit | verwendet |
| hammaadworks/stickfit (Phase 17) | Nur Konzepte für die Strichfiguren gelesen: Tempo mit Haltephasen und kubischem Easing, Bodenschatten, Schein auf den arbeitenden Gliedmaßen, Bewegungsspur. Eigene Umsetzung in `MotionEngine.progress`, `MotionEngine.frame` (Schatten) und `ui/common/MotionAnimation.kt`; keine Animationen, Posen oder Code übernommen | Code MIT, Animationen CC BY 4.0; nichts davon in der App | nur Konzepte |
| android/compose-samples, android/snippets (Phase 17) | Nur Konzepte gelesen: Material-Motion-Übergänge (Fade through, Shared axis), `animateItem` in Listen, federnde Bestätigung. Eigene Umsetzung in `ui/nav/NavMotion.kt`, Listen und Satz-Abschluss | Apache-2.0; kein Code übernommen | nur Konzepte |
| Körperanalyse (Phase 18) | `core/.../health/BodyAnalysis.kt`: Messrauschen einer Impedanzwaage nach Kutáč et al. 2015, *Inter-daily variability in body composition among young men*, J Physiol Anthropol 34:4 (pmc.ncbi.nlm.nih.gov/articles/PMC4580369): Tag-zu-Tag-Fehler Körperfett ca. 0,9–1,0 %-Punkte, Woche 1,2–1,6, Gewicht 0,4 kg / 0,6 kg. Tempo-Richtwerte zur Einordnung: Helms, Aragon, Fitschen 2014, JISSN 11:20 (0,5–1 % KG/Woche in der Diät, PMC4033492); Iraki et al. 2019, Sports 7:154 (0,25–0,5 % KG/Woche im Aufbau, PMC6680710). Eigene Festlegungen ohne Studie: Rausch-Schwelle 1,0 %-Punkt, Ausreißer ab 2 %-Punkten zur Umgebungswoche, Kraft-Schwelle 2,5 %, mindestens 3 Körperfettmessungen bzw. 2 Trainingstage, Phasenerkennung (Douglas-Peucker auf dem 7-Tage-Schnitt, 1 kg Toleranz, 21 Tage, 2 kg Mindestschwung, 0,15 %/Woche Halten) | nur Zahlen als Fakten zitiert, kein Text oder Code übernommen | verwendet |
| Bundeslebensmittelschlüssel (BLS) 4.0, Max Rubner-Institut | 7.137 Grundlebensmittel und Gerichte in `assets/foods.db` (Name, kcal, Eiweiß, Kohlenhydrate, Fett, Zucker, gesättigte Fettsäuren, Ballaststoffe, Salz; Lebensmittelgruppe aus dem BLS-Code; Spuren als 0 gewertet, Werte gerundet). Max Rubner-Institut (2025): Bundeslebensmittelschlüssel (BLS), Version 4.0 – Deutsche Nährstoffdatenbank. Karlsruhe. DOI: 10.25826/Data20251217-134202-0, blsdb.de/download | CC BY 4.0 | verwendet (E2) |
| Open Food Facts | 241.732 Produkte mit Verkaufsland Deutschland in `assets/foods.db` (Barcode, Name, Marke, kcal, Makros, Zucker, gesättigte Fettsäuren, Ballaststoffe, Salz, Portion, Getränk/Obst/Alkohol aus den Kategorien), Export vom 2026-12-24, unplausible Einträge entfernt. Fehlt in der CSV der `product_name`, gilt `abbreviated_product_name`, dann `generic_name`, dann der deutsche Name aus dem JSON-Export (`openfoodfacts-products.jsonl.gz`, `scripts/off_missing_names.py`, selbe Lizenz), erzeugt mit `scripts/build_foods.py`. Die abgeleitete Datenbank steht ebenfalls unter ODbL und liegt mit dem Skript offen im Repo | Datenbank ODbL 1.0, Inhalte DbCL 1.0 | verwendet (E2) |
| Kalorienbedarf (E1) | `core/.../nutrition/EnergyNeeds.kt`. Ruheumsatz: Mifflin et al. 1990, Am J Clin Nutr 51:241 (498 Personen). Körperfett fließt seit 4.0.1 nicht mehr ein: Cunningham trifft Freizeitsportler zwar am besten (ten Haaf & Weijs 2014, PMC4183531), aber mit im Labor gemessener fettfreier Masse. Drei smarte Waagen lagen beim Fett im Median 2,2 bis 4,4 kg zu niedrig (PMC8122302), der Ruheumsatz fällt damit zu hoch aus. Gegenprobe des Bedarfs: Gleichungen der National Academies 2023 (Dietary Reference Intakes for Energy, Tabelle 5-5, Messungen mit doppelt markiertem Wasser, Standardfehler 339 kcal bei Männern). Aktivitätsfaktoren 1,4 bis 2,0 nach den üblichen PAL-Bereichen (DGE, FAO/WHO/UNU), nur für den Alltag. Krafttraining extra mit 3,0 kcal je kg und Einheit: 3,5 MET (2024 Adult Compendium, Code 02054, mehrere Übungen mit 8–15 Wdh.) abzüglich 1 MET Ruhe über gut 70 Minuten. Bewusst niedriger als der pauschale DGE-Zuschlag von 0,3 PAL für 4–5 × 30–60 Minuten Sport. Tempo: Helms et al. 2014 (0,5–1 %/Woche, PMC4033492) und die dort zitierte Garthe-Studie (0,7 %/Woche besser für die Magermasse als 1,4 %); Aufbau 0,25–0,5 %/Woche: Iraki et al. 2019 (PMC6680710), davon das untere Ende, weil schnellere Zunahme vor allem mehr Fett brachte (Helms et al. 2023, PMC10620361, 17 Personen, 5–20 % Überschuss empfohlen). Protein seit 5.5.1 2,0 g/kg beim Aufbauen und Halten, 2,2 g/kg beim Abnehmen (vorher 1,8): Morton et al. 2018 (Zuwachs flacht bei 1,62 g/kg ab, Konfidenzintervall bis 2,20, PMC5867436; Modell nicht signifikant, p = 0,079), Iraki et al. 2019 (Off-Season 1,6–2,2 g/kg, PMC6680710), Jäger et al. 2017 (ISSN, PMC5477153) und Antonio et al. 2024 (ISSN, 1,4–2,0 g/kg, PMC11022925); beim Abnehmen Helms et al. 2014 (2,3–3,1 g/kg fettfreie Masse für schlanke Trainierte, PMC4033492). Fett seit 5.5.1 30 % der Kalorien beim Aufbauen und Halten, 25 % beim Abnehmen (Helms 2014: 15–30 %; Iraki 2019: 0,5–1,5 g/kg), mindestens 0,6 g/kg. Kohlenhydrate sind der Rest; Iraki nennt mindestens 3–5 g/kg, eine Obergrenze gibt es nicht, der niedrigere Wert ist eine Festlegung von Joshua im Rahmen des Belegten | nur Zahlen als Fakten | verwendet |
| Adaptiver Bedarf und Coach (E1) | `NeedEstimator.kt`, `NutritionCoach.kt`. Prinzip "Aufnahme aus Gewichtsverlauf" nach Sanghvi et al. 2015 (PMC4515869; Abweichung im Mittel unter 40 kcal/Tag, bei Einzelpersonen meist unter 250), hier umgekehrt nach dem Bedarf aufgelöst. Eigene Festlegungen ohne Studie: 7.700 kcal/kg (dieselbe Zahl in Schätzung und Ziel, daher hebt sich ein Fehler am Zieltempo auf), 28-Tage-Fenster, erste Woche nach Zielwechsel ausgelassen, Mindestdaten, Unsicherheit der Formel 300 kcal, höchstens 250 kcal Änderung pro Woche, höchstens 25 % Defizit, Untergrenzen 1.200/1.500 kcal, kein Defizit bei BMI unter 18,5 oder unter 18 Jahren | eigene Umsetzung | verwendet |
| Nährwert-Ampel | `FoodQuality.kt`. Zucker, gesättigte Fettsäuren und Salz je 100 g: Schwellen für niedrig/mittel/hoch der britischen Lebensmittelampel (Department of Health/FSA, Front-of-pack labelling guidance). Ballaststoffe: Verordnung (EG) Nr. 1924/2006 (Quelle ab 3 g je 100 g oder 1,5 g je 100 kcal, hoch ab 6 g oder 3 g). Zucker in Getränken: niedrig nach der Lebensmittelampel (2,5 g je 100 ml), hoch ab der oberen Stufe der britischen Softdrink-Abgabe (8 g je 100 ml). Eiweiß 6 und 9,9 g je 100 kcal: Vorgabe von Joshua. Eigene Festlegungen ohne Studie: Punktegewichte, Anteil gesättigter Fettsäuren bei Ölen (20 und 40 %), eigener Zucker in Obst und Gemüse zählt nicht. Gegengeprüft am 22.12.2026 bei nhs.uk, legislation.gov.uk und gov.uk, bis auf die 2,5 g für Getränke | nur Zahlen als Fakten | verwendet |

Nur Konzepte, kein Code übernommen: wger (AGPL-3.0), Liftosaur (AGPL-3.0),
simonalveteg/workout-tracker (keine Lizenzdatei).

Die Lizenzseite in der App (Einstellungen > Lizenzen und Quellen, `ui/settings/LicensesScreen.kt`, Liste `LICENSE_ENTRIES`)
spiegelt diese Tabelle. Wer eine Quelle ergänzt, pflegt beide Stellen.

Geprüft und bewusst NICHT verwendet: wger-Bilder/Daten (AGPL/CC-BY-SA), ExerciseDB-Animationen (Lizenz/Quelle unklar), Lottie-/GIF-Pakete ohne klare Lizenz.
Entwicklungswerkzeuge (nicht in der App, kein Code übernommen, daher nicht auf der Lizenzseite): compose-rules (mrmans0n/compose-rules, Apache-2.0) mit ktlint (MIT) als lokale Compose-Prüfung.

## Geräte-Bewegungen: Herstellerabgleich (Phase 18a)

Für die Geräteanimationen wurden nur **Fakten** übernommen (Körperlage, Bewegungsrichtung, Lage der Drehpunkte,
Sitz-/Lehnenwinkel, Schaukelrichtung der Hoist-ROC-IT-Schlitten, offizielle Produktcodes). Alle Zeichnungen sind eigene
Strichfiguren; es wurden keine Herstellerbilder, -videos oder -texte kopiert. Recherche-Notizen: `research_hammer_strength.md`,
`research_hoist_gym80.md` (außerhalb des Repos, Stand 2026-12-20). Hauptquellen:

- Hammer Strength (Life Fitness): Produktseiten unter https://www.lifefitness.com/en-us/catalog/strength-training/plate-loaded
  und https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/motion-technology-selectorised (Produktcodes, Sitzwinkel,
  Körperlage), dazu https://shop.lifefitness.com (Horizontal Bench Press, Chest/Back, Reverse V-Squat, Seated Dip, Super Fly, Squat Press),
  https://www.lifefitness.com/en-us/customer-support/education-hub/blog/pendulum-x-deep-dive,
  https://www.lifefitness.com.au/product/hammer-strength-plate-loaded-super-squat-press-pl-ssp/,
  https://www.fitmetrics.ch/en/exercise/6522abac9941b-reverse-v-squat-machine (Übungsanleitung Dritter).
- Hoist ROC-IT: https://www.hoistfitness.com/collections/roc-it und die offiziellen How-to-Seiten (z. B.
  https://www.hoistfitness.com/pages/rs-1103-triceps-extension, …/rs-2408-prone-leg-curl, …/rs-2601-abdominals, …/rs-2412-glute-master,
  …/rs-2204-low-back), https://www.johnsonfitness.com/Hoist-ROC-IT-Selectorized-C17037.aspx (alle RS-Modelle),
  ROC-IT-Broschüre https://cdn.shopify.com/s/files/1/0641/9732/9141/files/Hoist_ROC-IT_Product_Brochure.pdf,
  https://gymstore.com/hoist-roc-it-shoulder-press, https://gymstore.com/hoist-roc-it-leg-curl.
- Gym80: Herstellereinträge auf https://www.archiexpo.com/prod/gym80-international-gmbh-4635313.html (u. a. 3005, 4018, 4307, 4318, 4324),
  https://jomla.ae/en/product/gym80-total-hip-machine-cn003006/, https://danksport.de (3004, 3005, 3012),
  https://gymkee.com/exercises/chest/chest-crossover-gym80/, https://fitinn.at/training/bauch5b_abswing.html.

Angaben, die die Quellen nicht belegen (in den Notizen mit [A] markiert), sind als übliche Bauform des Gerätetyps gezeichnet,
siehe `docs/PROGRESS.md`, Phase 18a.

## Deutsche Ausführungshinweise der Seed-Übungen
`app/src/main/assets/exercise_instructions_de.json`: eigene Übersetzung der englischen Anleitungstexte aus free-exercise-db
(Unlicense, `exercises.json`). Quelle des Inhalts ist ausschließlich dieser Datensatz. Es wurden keine Texte aus AGPL-/GPL-Projekten
(wger, Liftosaur) oder von Herstellerseiten übernommen. Maßeinheiten sind in metrische Werte umgerechnet (Zoll in cm, Pfund in kg,
Fuß und Meilen in m und km). Die Texte sind frei editierbar; Für `Iron_Cross` und `Side_Jackknife` (im Original ohne Text) sind die Anleitungen frei selbst geschrieben.

## Neue Kabel- und Geräteübungen (3.1.0)
Die Übungen mit ID `SP_…` in `exercises.json` und die neuen Geräte (Hoist RPL-5201/5601, Gym80 4116, 4016, 3040, 3034, 3124) in `machines.json`
haben frei selbst geschriebene deutsche Anleitungen. Von den Herstellerseiten wurden nur Gerätename, Modellnummer und Bauform übernommen,
keine Texte oder Bilder.
Die Übungen `SP_Side_Bend_45…` und `SP_Dragon_Flag…` haben frei selbst geschriebene Anleitungen auf Deutsch und Englisch und keine Bilder (Stickman-Animation aus `FreeMotions`). Das Foto von fitundattraktiv.de diente nur als Anhaltspunkt für die Bewegung und ist nicht übernommen.

## Foto-Erkennung (nur Android)
- Modell Gemma 4 E4B in der Fassung `litert-community/gemma-4-E4B-it-litert-lm` (Hugging Face), Apache-2.0. Lädt erst auf Wunsch des Nutzers aufs Handy, liegt weder im Repo noch in der APK.
- LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android`), Google, Apache-2.0.
- `app/src/main/assets/food_alias.tsv`: eigene Tabelle (Alltagsname, Eintrag im BLS 4.0, Stück- und Portionsgewicht). Die Gewichte sind eigene Schätzwerte.
  Die Kennungen verweisen auf den Bundeslebensmittelschlüssel (CC BY 4.0, siehe oben), bei Pizzen auf Open Food Facts (ODbL, siehe oben).
- Testfotos für die Messung, nicht im Repo: Nutrition5k (Google, CC BY 4.0), Flavoria (CC BY 4.0), January Food Benchmark (CC BY 4.0, Code MIT).

## Gym80 3024 bis 5012
Gerätenummern und Ausstattung: Produktseiten bei ArchiExpo und Danksport (Stand 30.12.2026). Nur Fakten übernommen,
Zeichnungen und Texte sind eigene. Winkel und Abläufe sind geschätzte Richtwerte.
