# Stickpump

Private, offline-first App für Android (und bald iPhone) zum Tracken von Krafttraining (Kraft und Muskelaufbau) und Ernährung.
Kein Backend, kein Account, keine Cloud: Alle Daten bleiben auf dem Gerät.

> **Mit Claude entwickelt:** Die komplette App (Code, Tests, Dokumentation, Build- und Release-Pipeline) wird vollständig mit [Claude](https://claude.ai) von Anthropic entwickelt.

## Download
<!-- latest-start -->
**[Neueste Beta-APK 4.0.1 herunterladen](https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk)** (Version 4.0.1 Beta vom 2026-12-21, signiert, Android 8 oder neuer)
<!-- latest-end -->

Alle Versionen: [Releases](https://github.com/Joshiw05/stickpump/releases).

**Installieren:** [Android](#installation-auf-android) · [iPhone](#installation-auf-dem-iphone)

## Installation auf Android
Du brauchst Android 8 oder neuer.

1. Oben auf **Neueste Beta-APK herunterladen** tippen und die Datei nach dem Download öffnen.
2. Android fragt beim ersten Mal, ob dein Browser Apps installieren darf. Auf **Einstellungen** tippen, die Erlaubnis einschalten und zurückgehen.
3. **Installieren** tippen. Meldet Play Protect eine unbekannte App oder empfiehlt einen Scan: Das liegt daran, dass die App nicht aus dem Play Store kommt.
4. Stickpump öffnen und der Einrichtung folgen.

**Updates:** In der App unter Mehr > Einstellungen > Stickpump (oberster Eintrag) auf **Nach Update suchen** tippen. Deine Daten bleiben erhalten.

**Meldet Android einen Konflikt mit einer vorhandenen App?** Dann ist noch eine unsignierte Version (bis 2.2.0) installiert. Erst in der App eine Sicherung erstellen, dann deinstallieren und neu installieren.

## Installation auf dem iPhone
> Die iPhone-App ist noch nicht veröffentlicht. Sie lief bisher nur im Simulator, noch nie auf einem echten iPhone. Bis zum ersten Release ist die Quelle in Schritt 3 noch nicht erreichbar.

Du brauchst iOS 16 oder neuer, einen Computer (Windows oder Mac) und eine kostenlose Apple-ID. Installiert wird über [AltStore](https://altstore.io), nicht über den App Store.

1. AltServer auf dem Computer und damit AltStore auf dem iPhone installieren: [Anleitung von AltStore](https://faq.altstore.io).
2. Auf dem iPhone unter Einstellungen > Allgemein > VPN und Geräteverwaltung deiner Apple-ID vertrauen. Dann unter Einstellungen > Datenschutz und Sicherheit den **Entwicklermodus** einschalten.
3. In AltStore unter **Sources** diese Quelle hinzufügen:
   ```
   https://raw.githubusercontent.com/Joshiw05/stickpump/main/altstore.json
   ```
4. Stickpump aus der Quelle installieren. AltStore signiert die App dabei mit deiner Apple-ID.
5. In Stickpump unter Mehr > Einstellungen > Daten und Sicherung eine automatische Sicherung einrichten, am besten in iCloud Drive.

**Alle 7 Tage erneuern:** So lange gilt die Signatur mit einer kostenlosen Apple-ID. AltStore erneuert sie selbst, wenn iPhone und Computer im selben WLAN sind und AltServer läuft. Sonst in AltStore auf **Refresh** tippen. Stickpump warnt dich vor dem Ablauf.

**App startet nicht mehr?** Dann ist die Signatur abgelaufen. In AltStore erneuern und die App **nicht löschen**, sonst sind deine Daten weg.

**Updates:** Neue Versionen erscheinen in AltStore.

**Umzug von Android:** Unter Android eine Sicherung erstellen, die Datei auf das iPhone bringen und dort unter Daten und Sicherung wiederherstellen.

**Gut zu wissen:** Mit einer kostenlosen Apple-ID sind höchstens drei so installierte Apps gleichzeitig möglich. Ob Apple Health damit funktioniert, ist noch ungeprüft, der Rest der App läuft auch ohne.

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

## Funktionen
- **Pläne:** Smart-Generator (Kraft, Hypertrophie oder beides, wöchentliche Periodisierung, optionaler Deload, Fokus-Muskelgruppen), eigener Plan-Builder, Vorlagen, JSON-Import/Export, Onboarding mit Vorlage, eigenem Plan oder Generator
- **Training:** nächstes Training nach Wochentag, Übungstausch (Ersatz nach Bewegung), Drop-Sets, Supersätze mit automatischem Wechsel, Smart Warm-ups, Scheibenrechner, Pausen- und Session-Timer, RIR 0 bis 6+, volle und Teilwiederholungen, einfaches Cardio-Tracking, am Ende jedes Trainings das bewegte Gesamtgewicht mit wechselndem lustigem Vergleich (z. B. "10.000 Döner gehoben")
- **Geräte und Gyms:** mehrere Gym-Profile, Maschinen (Hoist, Hammer Strength, Gym80) nach Bewegung mit optionalem Hersteller, Gewichtsstapel, Hantelbank als Equipment, Spindnummer
- **Übungen:** Übungsdatenbank mit Varianten (einarmig, beidarmig, abwechselnd) und eigenen 2D-Animationen, Suche auf Deutsch und Englisch
- **Progression:** regelbasiert und erklärbar (Double Progression, linear, RIR-Autoregulation), Anfänger-Planlogik
- **Auswertung:** Dashboard, Levels-Körperkarte (Mann und Frau), Volumen je Körperregion, Rekorde, Phasenvergleich, Körperdaten mit Health Connect oder Apple Health, Historie nachträglich bearbeiten, CSV-Export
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
- `iosApp/`: iOS-Hülle, gleicher Funktionsumfang ([Vergleich](docs/IOS-PLAN.md#funktionsvergleich)). Bisher nur im Simulator gelaufen, noch nicht veröffentlicht. Installation: [oben](#installation-auf-dem-iphone)
- `docs/`: Fortschritt, Backlog, Datenquellen und Lizenzen

## Datenschutz

Siehe [PRIVACY.md](PRIVACY.md): Daten bleiben auf dem Gerät, kein Server, optionale Google-Drive-Sicherung nur im privaten App-Ordner.

## Lizenz und Drittquellen
MIT, siehe [LICENSE](LICENSE). Drittquellen und deren Lizenzen: `docs/DATA_SOURCES.md` und die Lizenzseite in der App.
