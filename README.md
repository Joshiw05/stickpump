# Stickpump

Private, offline-first Android-App zum Tracken von Krafttraining (Kraft und Muskelaufbau).
Kein Backend, kein Account, keine Cloud: Alle Daten bleiben auf dem Gerät.

## Funktionen
- Pläne: Smart-Generator (Kraft, Hypertrophie oder beides, wöchentliche Periodisierung, Fokus-Muskelgruppen), eigener Plan-Builder, JSON-Import/Export
- Mehrere Gym-Profile mit unterschiedlichem Equipment, Gewichtsstapel-Bereiche bei Maschinen
- Übungsdatenbank mit Demo-Videos (eigener Link oder lokale Datei)
- Regelbasierte Progression inkl. Smart Progression, RIR 0 bis 6+, volle/Teilwiederholungen, Drop-Sets, Supersätze, Smart Warm-ups
- Scheibenrechner, Pausen- und Session-Timer, Übungstausch im Training, einfaches Cardio-Tracking
- Auswertung: Dashboard, Levels-Körperkarte, Volumen je Körperregion, Historie nachträglich bearbeiten
- Einstellungen (kg/lb), Backup/Restore

Nicht-Ziele: automatisches Conditioning, Mobility, Power-Training, Ernährung, Social.

## Status
**Beta** (Version siehe Releases). Ab 2.3.0 gibt es signierte APKs an den GitHub-Releases, ältere Versionen (bis 2.2.0) sind **Alpha** ohne APK. Es ist noch kein voller Release. Unit-Tests laufen in `:core` und `:app`. Fehlerberichte sind willkommen.

## Bauen
Voraussetzungen: JDK 21, Android SDK (`scripts/setup_android_sdk.sh`), Gradle 8.14.
```
gradle :core:test :app:testDebugUnitTest
gradle :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```
Ein signierter Release-Build braucht eine eigene `keystore.properties` außerhalb des Repos
(`-PsigningProps=/pfad/keystore.properties`). Schlüssel gehören nie ins Repository.

## Aufbau
- `core/`: reines Kotlin/JVM (Domain, Regeln, Progression, Plangenerator, Tests)
- `app/`: Jetpack Compose, Room, Hilt
- `docs/`: Fortschritt, Backlog, Datenquellen und Lizenzen

## Drittquellen
Siehe `docs/DATA_SOURCES.md` und die Lizenzseite in der App.

## Versionen
Alle Versionen stehen als Git-Tags und unter Releases. Änderungen je Version: [CHANGELOG.md](CHANGELOG.md).
