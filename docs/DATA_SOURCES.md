# Datenquellen und Lizenzen

| Quelle | Verwendung | Lizenz | Status |
|---|---|---|---|
| yuhonas/free-exercise-db | Seed-Übungen (Namen, Muskeln, Anleitungen); Bilder seit 1.1.1 nicht mehr verwendet | Unlicense (Public Domain) | verwendet |
| Eigene Übersetzung (exercise_names_de.json) | Deutsche Übungs- und Gerätenamen, selbst erstellt | eigene Arbeit | verwendet |
| HichamELBSI/react-native-body-highlighter | SVG-Pfade der Body-Map (männliche Figur, Vorder-/Rückseite), per `scripts/convert_bodymap.py` nach `assets/bodymap.json` konvertiert | MIT, Hinweis unter der Körperkarte, Lizenztext in `assets/bodymap_LICENSE.txt` | verwendet (Phase 9) |
| Volumen-Landmarks (MV/MEV/MAV/MRV) | Default-Werte, vom Nutzer editierbar (Einstellungen > Volumen-Richtwerte) | eigene Defaults, an gängige Hypertrophie-Literatur angelehnt | verwendet (Phase 10) |
| Gerätekatalog Hoist (ROC-IT Selectorized), Hammer Strength (MTS, Plate-Loaded), Gym80 (Sygnum, Pure Kraft) | `assets/machines.json`, erzeugt von `scripts/build_machines.py`: nur Gerätenamen und Modellnummern (Fakten) aus hoistfitness.com, lifefitness.com, gym80.de (Stand 2026-12-19); Beschreibungen eigene deutsche Texte; keine Herstellerbilder. Markennamen nur zur Identifikation | eigene Zusammenstellung, Marken gehören den Herstellern | verwendet |
| Bewegungsanimationen | Geräte: eigene 2D-Animationen (`core/.../machines/MotionLibrary.kt`, selbst entworfen, Canvas). Alle übrigen Übungen ebenfalls eigene Strichfiguren (`FreeMotions`, Zuordnung `MotionResolver`) | eigene Arbeit | verwendet |
| androidx.health.connect:connect-client 1.1.0 | Lesen von Körpergewicht und Körperfett aus Health Connect (lokale Speicherung in `body_metric`); seit Phase 16b optional Schreiben beendeter Trainings als `ExerciseSessionRecord` | Apache License 2.0 | verwendet (Phase 12) |
| AndroidX/Compose/Room/Hilt/WorkManager/Kotlin | Bibliotheken (siehe `gradle/libs.versions.toml`) | Apache License 2.0 | verwendet |
| Stärkestandards (Levels) | `assets/strength_standards.json`: eigene, grobe Richtwerte (Vielfaches des Körpergewichts fürs geschätzte 1RM), keine Übernahme proprietärer Tabellen; Hantelübungen je Hantel; Frauen-Faktor 0,6 (Oberkörper) / 0,75 (Unterkörper) | selbst erstellt, frei editierbar | verwendet (Phase 9) |
| CSV-Formate Strong und Hevy (Phase 16b) | Nur Spaltennamen, Datums-/Dauerformate und Satztyp-Kürzel als Fakten für den eigenen Parser (`core/.../io/WorkoutCsv.kt`). Geprüft am 2026-12-20 an: repstack.pages.dev/tools/strong-csv-template (Strong-Kopfzeile, Komma), aebel-shajan.github.io/notes/projects/gym-data-analysis (Strong mit Semikolon, `Weight Unit`, `Workout Duration`), gist.github.com/jaimergp/3d5a858a2d09954a834cc193b5f3766e (Strong-Datum `yyyy-MM-dd HH:mm:ss`, Dauer "1h 05m"), help.hevyapp.com (Hevy: Gewichte in kg). Hevy-Spalten (`title, start_time, …, weight_kg/weight_lbs, rpe`) und Datum "26 Jul 2024, 07:32" nach bekannten Exporten; der Parser liest kopfzeilenbasiert und toleriert Varianten | kein Code, keine Daten übernommen (nur Formatbeschreibung) | verwendet (Phase 16b) |
| Programmvorlagen (Phase 16b) | `core/.../program/ProgramTemplates.kt`: Ganzkörper, Ober/Unter, Push/Pull/Beine, Kraftblock im 5/3/1-Stil. Nur allgemein bekannte Aufbauprinzipien (Split, Wochenwelle 5/3/1 mit Trainingsmaximum), Übungsauswahl und alle Texte eigene Formulierung; Übungen über free-exercise-db-IDs | eigene Arbeit | verwendet |
| Erholungsmodell (Phase 16b) | `core/.../stats/Recovery.kt`: eigene, grobe Heuristik (linearer Abbau 48/60/72 h je Muskelgröße), keine übernommene Formel oder Tabelle | eigene Arbeit | verwendet |
| hammaadworks/stickfit (Phase 17) | Nur Konzepte für die Strichfiguren gelesen: Tempo mit Haltephasen und kubischem Easing, Bodenschatten, Schein auf den arbeitenden Gliedmaßen, Bewegungsspur. Eigene Umsetzung in `MotionEngine.progress`, `MotionEngine.frame` (Schatten) und `ui/common/MotionAnimation.kt`; keine Animationen, Posen oder Code übernommen | Code MIT, Animationen CC BY 4.0; nichts davon in der App | nur Konzepte |
| android/compose-samples, android/snippets (Phase 17) | Nur Konzepte gelesen: Material-Motion-Übergänge (Fade through, Shared axis), `animateItem` in Listen, federnde Bestätigung. Eigene Umsetzung in `ui/nav/NavMotion.kt`, Listen und Satz-Abschluss | Apache-2.0; kein Code übernommen | nur Konzepte |

Nur Konzepte, kein Code übernommen: wger (AGPL-3.0), Liftosaur (AGPL-3.0),
simonalveteg/workout-tracker (keine Lizenzdatei).

Die Lizenzseite in der App (Einstellungen > Lizenzen und Quellen, `ui/settings/LicensesScreen.kt`, Liste `LICENSE_ENTRIES`)
spiegelt diese Tabelle. Wer eine Quelle ergänzt, pflegt beide Stellen.

Geprüft und bewusst NICHT verwendet: wger-Bilder/Daten (AGPL/CC-BY-SA), ExerciseDB-Animationen (Lizenz/Quelle unklar), Lottie-/GIF-Pakete ohne klare Lizenz.
Entwicklungswerkzeuge (nicht in der App, kein Code übernommen, daher nicht auf der Lizenzseite): compose-rules (mrmans0n/compose-rules, Apache-2.0) mit ktlint (MIT) als lokale Compose-Prüfung.
