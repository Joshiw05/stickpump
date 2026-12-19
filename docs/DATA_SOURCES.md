# Datenquellen und Lizenzen

| Quelle | Verwendung | Lizenz | Status |
|---|---|---|---|
| yuhonas/free-exercise-db | Seed-Übungen (Namen, Muskeln, Anleitungen); Bilder seit 1.1.1 nicht mehr verwendet | Unlicense (Public Domain) | verwendet |
| Eigene Übersetzung (exercise_names_de.json) | Deutsche Übungs- und Gerätenamen, selbst erstellt | eigene Arbeit | verwendet |
| HichamELBSI/react-native-body-highlighter | SVG-Pfade der Body-Map (männliche Figur, Vorder-/Rückseite), per `scripts/convert_bodymap.py` nach `assets/bodymap.json` konvertiert | MIT, Hinweis unter der Körperkarte, Lizenztext in `assets/bodymap_LICENSE.txt` | verwendet (Phase 9) |
| Volumen-Landmarks (MV/MEV/MAV/MRV) | Default-Werte, vom Nutzer editierbar (Einstellungen > Volumen-Richtwerte) | eigene Defaults, an gängige Hypertrophie-Literatur angelehnt | verwendet (Phase 10) |
| Gerätekatalog Hoist (ROC-IT Selectorized), Hammer Strength (MTS, Plate-Loaded), Gym80 (Sygnum, Pure Kraft) | `assets/machines.json`, erzeugt von `scripts/build_machines.py`: nur Gerätenamen und Modellnummern (Fakten) aus hoistfitness.com, lifefitness.com, gym80.de (Stand 2026-12-19); Beschreibungen eigene deutsche Texte; keine Herstellerbilder. Markennamen nur zur Identifikation | eigene Zusammenstellung, Marken gehören den Herstellern | verwendet |
| Bewegungsanimationen | Geräte: eigene 2D-Animationen (`core/.../machines/MotionLibrary.kt`, selbst entworfen, Canvas). Alle übrigen Übungen ebenfalls eigene Strichfiguren (`FreeMotions`, Zuordnung `MotionResolver`) | eigene Arbeit | verwendet |
| androidx.health.connect:connect-client 1.1.0 | Lesen von Körpergewicht und Körperfett aus Health Connect (nur Lesezugriff, lokale Speicherung in `body_metric`) | Apache License 2.0 | verwendet (Phase 12) |
| AndroidX/Compose/Room/Hilt/WorkManager/Kotlin | Bibliotheken (siehe `gradle/libs.versions.toml`) | Apache License 2.0 | verwendet |
| Stärkestandards (Levels) | `assets/strength_standards.json`: eigene, grobe Richtwerte (Vielfaches des Körpergewichts fürs geschätzte 1RM), keine Übernahme proprietärer Tabellen; Hantelübungen je Hantel; Frauen-Faktor 0,6 (Oberkörper) / 0,75 (Unterkörper) | selbst erstellt, frei editierbar | verwendet (Phase 9) |

Nur als Konzept-Referenz gelesen, kein Code übernommen: wger (AGPL-3.0), Liftosaur (AGPL-3.0),
simonalveteg/workout-tracker (keine Lizenzdatei).

Die Lizenzseite in der App (Einstellungen > Lizenzen und Quellen, `ui/settings/LicensesScreen.kt`, Liste `LICENSE_ENTRIES`)
spiegelt diese Tabelle. Wer eine Quelle ergänzt, pflegt beide Stellen.

Geprüft und bewusst NICHT verwendet: wger-Bilder/Daten (AGPL/CC-BY-SA), ExerciseDB-Animationen (Lizenz/Quelle unklar), Lottie-/GIF-Pakete ohne klare Lizenz.
Entwicklungswerkzeuge (nicht in der App, kein Code übernommen, daher nicht auf der Lizenzseite): compose-rules (mrmans0n/compose-rules, Apache-2.0) mit ktlint (MIT) als lokale Compose-Prüfung.
