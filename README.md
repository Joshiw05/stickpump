# Stickpump

Private, offline-first Android-App zum Tracken von Krafttraining (Kraft und Muskelaufbau) und Ernährung.
Kein Backend, kein Account, keine Cloud: Alle Daten bleiben auf dem Gerät.

> **Mit Claude entwickelt:** Die komplette App (Code, Tests, Dokumentation, Build- und Release-Pipeline) wird vollständig mit [Claude](https://claude.ai) von Anthropic entwickelt.

## Download
<!-- latest-start -->
**[Neueste Beta-APK 4.0.1 herunterladen](https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk)** (Version 4.0.1 Beta vom 2026-12-21, signiert, Android 8 oder neuer)
<!-- latest-end -->

Alle Versionen: [Releases](https://github.com/Joshiw05/stickpump/releases).

## Screenshots
<!-- screenshots-start -->
| Dashboard | Training | Plan |
|---|---|---|
| <img src="docs/screenshots/dashboard.jpg" width="240" alt="Dashboard mit nächstem Training und Überblick"> | <img src="docs/screenshots/workout.jpg" width="240" alt="Workout-Screen mit Smart Progression"> | <img src="docs/screenshots/plan.jpg" width="240" alt="Trainingsplan mit Übungen"> |

| Übungen | Rekorde | Körperanalyse |
|---|---|---|
| <img src="docs/screenshots/exercises.jpg" width="240" alt="Übungsdatenbank nach Muskelgruppen"> | <img src="docs/screenshots/records.jpg" width="240" alt="Persönliche Rekorde"> | <img src="docs/screenshots/body-analysis.jpg" width="240" alt="Körperanalyse mit Gewicht und Phasen"> |

Aufgenommen mit Version 3.1.0, auf einem echten Android-Gerät.

| Ernährung: Heute | Lebensmittel suchen | Coach Floribär |
|---|---|---|
| <img src="docs/screenshots/nutrition-today.jpg" width="240" alt="Tagesbilanz mit Kalorien, Makros und Mahlzeiten"> | <img src="docs/screenshots/nutrition-search.jpg" width="240" alt="Lebensmittelsuche mit Barcode-Scan"> | <img src="docs/screenshots/nutrition-coach.jpg" width="240" alt="Wochen-Check-in mit begründetem Vorschlag"> |

Ernährung (Version 4.0.0): aus der simulierten App mit Beispieldaten, noch nicht auf einem Gerät aufgenommen.
<!-- screenshots-end -->

## Status
**Beta.** Aktuelle Version und Downloads: [Releases](https://github.com/Joshiw05/stickpump/releases). Ab 2.3.0 hängt an jedem Release eine mit dem Release-Schlüssel signierte APK (Beta). Versionen bis 2.2.0 sind **Alpha** (vor der Signierung, nur Quellcode). Es gibt noch keinen vollen Release: Die neueste Beta ist auf GitHub als "Latest" markiert, ältere sind Vorabversionen. Änderungen je Version: [CHANGELOG.md](CHANGELOG.md).

Hinweis zur Installation: Die APK kommt nicht aus dem Play Store. Android kann beim Installieren nachfragen oder Play Protect meldet "App-Scan empfohlen". Updates funktionieren nur zwischen signierten Versionen (gleiche Signatur); wer eine unsignierte Alpha-/Debug-Version installiert hat, muss vorher in der App ein Backup machen und deinstallieren.

## Funktionen
- **Pläne:** Smart-Generator (Kraft, Hypertrophie oder beides, wöchentliche Periodisierung, optionaler Deload, Fokus-Muskelgruppen), eigener Plan-Builder, Vorlagen, JSON-Import/Export, Onboarding mit Vorlage, eigenem Plan oder Generator
- **Training:** nächstes Training nach Wochentag, Übungstausch (Ersatz nach Bewegung), Drop-Sets, Supersätze mit automatischem Wechsel, Smart Warm-ups, Scheibenrechner, Pausen- und Session-Timer, RIR 0 bis 6+, volle und Teilwiederholungen, einfaches Cardio-Tracking, am Ende jedes Trainings das bewegte Gesamtgewicht mit wechselndem lustigem Vergleich (z. B. "10.000 Döner gehoben")
- **Geräte und Gyms:** mehrere Gym-Profile, Maschinen (Hoist, Hammer Strength, Gym80) nach Bewegung mit optionalem Hersteller, Gewichtsstapel, Hantelbank als Equipment, Spindnummer
- **Übungen:** Übungsdatenbank mit Varianten (einarmig, beidarmig, abwechselnd) und eigenen 2D-Animationen, Suche auf Deutsch und Englisch
- **Progression:** regelbasiert und erklärbar (Double Progression, linear, RIR-Autoregulation), Anfänger-Planlogik
- **Auswertung:** Dashboard, Levels-Körperkarte (Mann und Frau), Volumen je Körperregion, Rekorde, Phasenvergleich, Körperdaten mit Health Connect, Historie nachträglich bearbeiten, CSV-Export
- **Ernährung:** Tagebuch mit Kalorien und Makros, 245.000 Lebensmittel offline (BLS 4.0, Open Food Facts Deutschland), Barcode-Scan, eigene Lebensmittel, Kalorienziel für Abnehmen, Halten oder Aufbauen, Coach Floribär mit wöchentlichem, begründetem Vorschlag
- **Daten:** In-App-Update (Suche nach neuerer Version in den GitHub-Releases, Installation der signierten APK), Backup/Restore, automatische Sicherung in einen Ordner oder optional direkt in Google Drive (versteckter App-Bereich), Wiederherstellen der letzten Sicherung direkt im Onboarding, Import-Dialog für die Google-Sicherung, kg/lb

Nicht-Ziele: automatisches Conditioning, Mobility, Power-Training, Social.

## Bauen
Voraussetzungen: JDK 21, Android SDK (`scripts/setup_android_sdk.sh`), Gradle 8.14.
```
gradle :core:jvmTest :app:testDebugUnitTest
gradle :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```
Ein signierter Release-Build braucht eine eigene `keystore.properties` außerhalb des Repos (`-PsigningProps=/pfad/keystore.properties`). Schlüssel gehören nie ins Repository. Die Beta-APKs baut der Workflow [Release APK](.github/workflows/release.yml) automatisch mit Secrets.

## Aufbau
- `core/`: reines Kotlin/JVM (Domain, Regeln, Progression, Plangenerator, Tests)
- `shared/`: gemeinsame Bildschirme, Datenbank und Texte für Android und iOS (Compose Multiplatform, Room)
- `app/`: Android-Hülle (Package `de.gymtracker`)
- `iosApp/`: iOS-Hülle, gleicher Funktionsumfang ([Vergleich](docs/IOS-PLAN.md#funktionsvergleich)). Bisher nur im Simulator gelaufen, noch nicht veröffentlicht. Installation später über [AltStore](docs/IOS-INSTALL.md)
- `docs/`: Fortschritt, Backlog, Datenquellen und Lizenzen

## Datenschutz

Siehe [PRIVACY.md](PRIVACY.md): Daten bleiben auf dem Gerät, kein Server, optionale Google-Drive-Sicherung nur im privaten App-Ordner.

## Lizenz und Drittquellen
MIT, siehe [LICENSE](LICENSE). Drittquellen und deren Lizenzen: `docs/DATA_SOURCES.md` und die Lizenzseite in der App.
