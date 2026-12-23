# Stickpump

Private, offline-first App für Android, iPhone und Wear-OS-Uhren zum Tracken von Krafttraining (Kraft und Muskelaufbau) und Ernährung.
Kein Backend, kein Account, keine Cloud: Alle Daten bleiben auf dem Gerät.

> **Mit Claude entwickelt:** Die komplette App (Code, Tests, Dokumentation, Build- und Release-Pipeline) wird vollständig mit [Claude](https://claude.ai) von Anthropic entwickelt.

## Download
<!-- latest-start -->
**[Neueste Beta-APK 4.4.0 herunterladen](https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk)** (Version 4.4.0 Beta vom 2026-12-23, signiert, Android 8 oder neuer)
<!-- latest-end -->

Alle Versionen: [Releases](https://github.com/Joshiw05/stickpump/releases).

**Installieren:** [Android](#installation-auf-android) · [iPhone](#installation-auf-dem-iphone) · [Uhr (Wear OS)](#installation-auf-der-uhr)

## Installation auf Android
Du brauchst Android 8 oder neuer.

1. Oben auf **Neueste Beta-APK herunterladen** tippen und die Datei nach dem Download öffnen.
2. Android fragt beim ersten Mal, ob dein Browser Apps installieren darf. Auf **Einstellungen** tippen, die Erlaubnis einschalten und zurückgehen.
3. **Installieren** tippen. Meldet Play Protect eine unbekannte App oder empfiehlt einen Scan: Das liegt daran, dass die App nicht aus dem Play Store kommt.
4. Stickpump öffnen und der Einrichtung folgen.

**Updates:** In der App unter Mehr > Einstellungen > Stickpump (oberster Eintrag) auf **Nach Update suchen** tippen. Deine Daten bleiben erhalten.

**Meldet Android einen Konflikt mit einer vorhandenen App?** Dann ist noch eine unsignierte Version (bis 2.2.0) installiert. Erst in der App eine Sicherung erstellen, dann deinstallieren und neu installieren.

## Installation auf dem iPhone
> Die iPhone-App ist neu. Auf einem echten iPhone lief sie bisher einmal (Version 4.1.0, installiert mit Sideloadly).

Du brauchst iOS 16 oder neuer, einen Computer (Windows oder Mac), ein Kabel und eine kostenlose Apple-ID. Die App kommt nicht aus dem App Store, sondern über eines dieser zwei Programme. **Wähle eins und tippe darauf:**

| | Sideloadly | AltStore |
|---|---|---|
| Einrichtung | nur ein Programm am Computer | Programm am Computer und App auf dem iPhone |
| Neue Versionen | Datei selbst laden und installieren | erscheinen in AltStore auf dem iPhone |
| Mit Stickpump getestet | ja | noch nicht |

<details name="iphone">
<summary><b>Anleitung mit Sideloadly</b></summary>

1. [Sideloadly](https://sideloadly.io) auf dem Computer installieren. Unter Windows braucht es iTunes und iCloud in der Version von der Apple-Website, nicht aus dem Microsoft Store.
2. Am Computer die [Releases](https://github.com/Joshiw05/stickpump/releases) öffnen und beim neuesten Release mit IPA die Datei **Stickpump-….ipa** laden.
3. iPhone per Kabel anschließen, entsperren und **Vertrauen** tippen.
4. Die IPA in Sideloadly ziehen, deine Apple-ID eintragen und auf **Start** klicken. Sideloadly signiert die App dabei mit deiner Apple-ID.
5. Auf dem iPhone unter Einstellungen > Allgemein > VPN und Geräteverwaltung deiner Apple-ID vertrauen. Dann unter Einstellungen > Datenschutz und Sicherheit den **Entwicklermodus** einschalten.
6. In Stickpump unter Mehr > Einstellungen > Daten und Sicherung eine automatische Sicherung einrichten, am besten in iCloud Drive.

**Alle 7 Tage erneuern:** So lange gilt die Signatur mit einer kostenlosen Apple-ID. Sideloadly erneuert sie selbst, wenn die automatische Erneuerung neben **Start** eingeschaltet ist, der Computer läuft und das iPhone per Kabel oder eingerichtetem WLAN-Sync erreichbar ist. Sonst Schritt 3 und 4 mit derselben Apple-ID wiederholen, deine Daten bleiben erhalten.

**App startet nicht mehr?** Dann ist die Signatur abgelaufen. Schritt 3 und 4 wiederholen und die App **nicht löschen**, sonst sind deine Daten weg.

**Updates:** Die neue IPA laden und mit derselben Apple-ID über die alte installieren. Die Hinweise auf AltStore in der App gelten für dich nicht.

</details>

<details name="iphone">
<summary><b>Anleitung mit AltStore</b></summary>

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

</details>

**Umzug von Android:** Unter Android eine Sicherung erstellen, die Datei auf das iPhone bringen und dort unter Daten und Sicherung wiederherstellen.

**Apple Health:** Mit Sideloadly fehlt die Verbindung, weil beim Signieren das Recht dafür verloren geht. Mit AltStore ist das wahrscheinlich genauso, aber ungetestet. Der Rest der App läuft ohne, dein Gewicht trägst du dann selbst ein.

**Gut zu wissen:** Mit einer kostenlosen Apple-ID sind höchstens drei so installierte Apps gleichzeitig möglich.

## Installation auf der Uhr
Du brauchst eine Uhr mit Wear OS 3 oder neuer (zum Beispiel Galaxy Watch 4 bis 8 oder Pixel Watch), gekoppelt mit deinem Android-Handy. Uhr und Handy müssen im selben WLAN sein. Die Menünamen gelten für Samsung.

**1. Dateien holen**
1. Stickpump auf dem Handy auf **4.2.0 oder neuer** aktualisieren.
2. Auf dem Handy die [neueste Beta](https://github.com/Joshiw05/stickpump/releases/latest) öffnen und **Stickpump-Uhr-….zip** laden.
3. Die ZIP in der Dateien-App entpacken. Darin liegt `Stickpump-Uhr.apk`. Diese Datei nicht auf dem Handy öffnen, sie gehört auf die Uhr.

**2. Uhr vorbereiten**
1. Einstellungen > Info zur Uhr > Softwareinformationen: fünfmal auf **Softwareversion** tippen. Danach gibt es in den Einstellungen die **Entwickleroptionen**.
2. Dort **ADB-Debugging** und dann **Debugging über WLAN** einschalten und für dieses WLAN erlauben.
3. Auf der Seite "Debugging über WLAN" steht jetzt eine IP-Adresse mit einem fünfstelligen Port, zum Beispiel `192.168.1.7:41234`.

**3. Installieren**, entweder nur mit dem Handy:
1. `Stickpump-Uhr.apk` in den Ordner **Download** legen, falls sie woanders entpackt wurde.
2. Die App **Wear Installer 2** (von Freepoc) aus dem Play Store installieren und öffnen.
3. Ganz unten bei **IP Address** nur die IP-Adresse eintragen, ohne Port, und auf **Done** tippen.
4. Auf der Uhr **Neues Gerät koppeln** öffnen. Dort stehen ein sechsstelliger Code und ein Kopplungsport.
5. In der App im Menü **Pair with watch** und dann **Enable** wählen. Code, Leerzeichen und Kopplungsport eingeben, zum Beispiel `123456 37099`, und auf **Done** tippen.
6. Nach "Pairing successful" auf der Uhr eine Seite zurückgehen. Den Port hinter der IP-Adresse (nicht den Kopplungsport) auf der Startseite der App in das Feld nach der IP-Adresse eintragen.
7. **Custom APK** wählen, `Stickpump-Uhr.apk` auswählen und auf **Install** tippen.

Fragt die Uhr nach einer Erlaubnis, bestätigen. Mehr dazu: [Hilfe von Wear Installer 2](https://freepoc.org/wear-installer-2-help-page/) (Englisch).

Oder mit einem Computer und den [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools):
```
adb pair IP:KOPPLUNGSPORT
adb connect IP:PORT
adb -s IP:PORT install -r Stickpump-Uhr.apk
```
Der Kopplungsport steht unter "Neues Gerät koppeln", der andere Port eine Seite davor unter "Debugging über WLAN".

**4. Starten**
1. Stickpump auf der Uhr öffnen und Puls und Mitteilungen erlauben. Dein Plan erscheint, sobald das Handy in der Nähe ist. Sonst Stickpump einmal auf dem Handy öffnen.
2. Auf der Uhr **ADB-Debugging** wieder ausschalten. Das schont den Akku und niemand im WLAN kann darauf zugreifen.

**Updates (Uhr-App ab 4.3.0):** Erst Stickpump auf dem Handy aktualisieren. Danach steht auf der Uhr über den Trainingstagen **Uhr-App aktualisieren**. Antippen, fertig. Beim ersten Mal fragt die Uhr, ob Stickpump Apps installieren darf.

Zeigt die Uhr diese Erlaubnis nicht an, hilft einmalig dieser Befehl, am Computer mit `adb` davor oder in Wear Installer 2 über **Send**:
```
shell appops set de.gymtracker REQUEST_INSTALL_PACKAGES allow
```
Von 4.2.0 aus klappt das noch nicht: Installiere die neue ZIP einmal wie in Schritt 2 und 3, ohne die alte Uhr-App zu löschen.

**Klappt das Koppeln nicht?** Der Code gilt nur, solange die Seite auf der Uhr offen ist. Sonst "Debugging über WLAN" aus- und wieder einschalten. In Gast- oder Firmennetzen dürfen sich Geräte oft nicht sehen, dann hilft ein Hotspot. Ein VPN auf dem Handy ausschalten. Hilft das nicht, Handy und Uhr neu starten.

## Screenshots
<!-- screenshots-start -->
| Dashboard | Training | Plan |
|---|---|---|
| <img src="docs/screenshots/dashboard.jpg" width="240" alt="Dashboard mit nächstem Training und Überblick"> | <img src="docs/screenshots/workout.jpg" width="240" alt="Workout-Screen mit Smart Progression"> | <img src="docs/screenshots/plan.jpg" width="240" alt="Trainingsplan mit Übungen"> |

| Übungen | Rekorde | Körperanalyse |
|---|---|---|
| <img src="docs/screenshots/exercises.jpg" width="240" alt="Übungsdatenbank nach Muskelgruppen"> | <img src="docs/screenshots/records.jpg" width="240" alt="Persönliche Rekorde"> | <img src="docs/screenshots/body-analysis.jpg" width="240" alt="Körperanalyse mit Gewicht und Phasen"> |

Aufgenommen mit Version 3.1.0, auf einem echten Android-Gerät.

| Ernährung: Heute | Lebensmittel suchen | Nährwert-Ampel | Coach Floribär |
|---|---|---|---|
| <img src="docs/screenshots/nutrition-today.jpg" width="240" alt="Tagesbilanz mit Kalorien, Makros und Mahlzeiten"> | <img src="docs/screenshots/nutrition-search.jpg" width="240" alt="Lebensmittelsuche mit Barcode-Scan"> | <img src="docs/screenshots/nutrition-quality.jpg" width="240" alt="Menge eintragen mit Nährwert-Ampel, Begründung und allen Nährwerten"> | <img src="docs/screenshots/nutrition-coach.jpg" width="240" alt="Wochen-Check-in mit begründetem Vorschlag"> |

Ernährung: aus der simulierten App mit Beispieldaten, noch nicht auf einem Gerät aufgenommen.

<img src="docs/screenshots/watch.png" width="720" alt="Uhr-App: Satz eintragen, Pause mit Puls, Training starten, Spindnummer">

Uhr-App (Version 4.3.0): simuliert mit Beispieldaten, nicht auf einer Uhr aufgenommen.
<!-- screenshots-end -->

## Status
**Beta.** Aktuelle Version und Downloads: [Releases](https://github.com/Joshiw05/stickpump/releases). Ab 2.3.0 hängt an jedem Release eine mit dem Release-Schlüssel signierte APK (Beta). Versionen bis 2.2.0 sind **Alpha** (vor der Signierung, nur Quellcode). Es gibt noch keinen vollen Release: Die neueste Beta ist auf GitHub als "Latest" markiert, ältere sind Vorabversionen. Änderungen je Version: [CHANGELOG.md](CHANGELOG.md).

## Funktionen
- **Pläne:** Smart-Generator (Kraft, Hypertrophie oder beides, wöchentliche Periodisierung, optionaler Deload, Fokus-Muskelgruppen), eigener Plan-Builder, Vorlagen, Pläne als .stickpump-Datei teilen und importieren, JSON-Import/Export, Onboarding mit Vorlage, eigenem Plan oder Generator
- **Training:** nächstes Training nach Wochentag, Übungstausch (Ersatz nach Bewegung), Drop-Sets, Supersätze mit automatischem Wechsel, Smart Warm-ups, Scheibenrechner, Pausen- und Session-Timer, RIR 0 bis 6+, volle und Teilwiederholungen, einfaches Cardio-Tracking, am Ende jedes Trainings das bewegte Gesamtgewicht mit wechselndem lustigem Vergleich (z. B. "10.000 Döner gehoben")
- **Uhr (Wear OS):** Training starten und beenden, Sätze mit einem Tipp bestätigen und nachträglich ändern, Pausen-Timer mit Vibration, Puls live, Spindnummer am Ende, funktioniert auch ohne Verbindung zum Handy
- **Geräte und Gyms:** mehrere Gym-Profile, Maschinen (Hoist, Hammer Strength, Gym80) nach Bewegung mit optionalem Hersteller, Gewichtsstapel, Hantelbank als Equipment, Spindnummer
- **Übungen:** Übungsdatenbank mit Varianten (einarmig, beidarmig, abwechselnd) und eigenen 2D-Animationen, Suche auf Deutsch und Englisch
- **Progression:** regelbasiert und erklärbar (Double Progression, linear, RIR-Autoregulation), Anfänger-Planlogik
- **Auswertung:** Dashboard, Levels-Körperkarte (Mann und Frau), Volumen je Körperregion, Rekorde, Phasenvergleich, Körperdaten und Körperzusammensetzung (Fettanteil, Muskel-, Knochenmasse, Grundumsatz) mit Health Connect oder Apple Health, Schritte-Karte im Dashboard (nur Android, aus Health Connect), Historie nachträglich bearbeiten, CSV-Export
- **Ernährung:** Tagebuch mit Kalorien und Makros, 245.000 Lebensmittel offline (BLS 4.0, Open Food Facts Deutschland), Barcode-Scan, Nährwert-Ampel mit Begründung und alle Nährwerte (Zucker, gesättigtes Fett, Ballaststoffe, Salz) beim Eintragen, eigene Lebensmittel (exportierbar als Datei, um sie in die mitgelieferte Datenbank aufzunehmen), Kalorienziel für Abnehmen, Halten oder Aufbauen, Coach Floribär mit wöchentlichem, begründetem Vorschlag
- **Daten:** In-App-Update (Suche nach neuerer Version in den GitHub-Releases, Installation der signierten APK), Backup/Restore, automatische Sicherung in einen Ordner oder optional direkt in Google Drive (versteckter App-Bereich), Wiederherstellen der letzten Sicherung direkt im Onboarding, Import-Dialog für die Google-Sicherung, kg/lb

Nicht-Ziele: automatisches Conditioning, Mobility, Power-Training, Social.

## Bauen
Voraussetzungen: JDK 21, Android SDK (`scripts/setup_android_sdk.sh`), Gradle 8.14.
```
gradle :core:jvmTest :app:testDebugUnitTest :wear:testDebugUnitTest
gradle :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```
Ein signierter Release-Build braucht eine eigene `keystore.properties` außerhalb des Repos (`-PsigningProps=/pfad/keystore.properties`). Schlüssel gehören nie ins Repository. Die Beta-APKs baut der Workflow [Release APK](.github/workflows/release.yml) automatisch mit Secrets.

## Aufbau
- `core/`: reines Kotlin/JVM (Domain, Regeln, Progression, Plangenerator, Tests)
- `shared/`: gemeinsame Bildschirme, Datenbank und Texte für Android und iOS (Compose Multiplatform, Room)
- `app/`: Android-Hülle (Package `de.gymtracker`)
- `wear/`: Uhr-App für Wear OS, getestet auf einer Galaxy Watch 6 ([Plan](docs/UHR-PLAN.md))
- `iosApp/`: iOS-Hülle, gleicher Funktionsumfang ([Vergleich](docs/IOS-PLAN.md#funktionsvergleich)). Lief einmal auf einem echten iPhone, sonst nur im Simulator. Installation: [oben](#installation-auf-dem-iphone)
- `docs/`: Fortschritt, Backlog, Datenquellen und Lizenzen

## Datenschutz

Siehe [PRIVACY.md](PRIVACY.md): Daten bleiben auf dem Gerät, kein Server, optionale Google-Drive-Sicherung nur im privaten App-Ordner.

## Lizenz und Drittquellen
**Alle Rechte vorbehalten** (© 2026 Joshua), siehe [LICENSE](LICENSE). Der Quellcode ist öffentlich einsehbar, darf aber ohne Erlaubnis nicht kopiert, verändert, weitergegeben oder verkauft werden, auch nicht in App-Stores. Die offiziellen, signierten Builds aus den [Releases](https://github.com/Joshiw05/stickpump/releases) darfst du privat nutzen.

Frühere Versionen (bis einschließlich 4.4.0 und der Stand davor) wurden unter der MIT-Lizenz veröffentlicht. Das lässt sich für bereits bezogene Kopien nicht zurücknehmen, der Text liegt in [docs/LICENSE-MIT-bis-4.4.0.txt](docs/LICENSE-MIT-bis-4.4.0.txt). Die Umstellung gilt für neuen Code, der Git-Verlauf bleibt unverändert.

Drittquellen behalten ihre eigenen Lizenzen und Pflichten (zum Beispiel Open Food Facts und die daraus erzeugte Lebensmitteldatenbank unter ODbL, BLS unter CC BY 4.0, Bibliotheken unter Apache-2.0): `docs/DATA_SOURCES.md` und die Lizenzseite in der App.
