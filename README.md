# Stickpump

Private, offline-first App für Android, iPhone und Wear-OS-Uhren zum Tracken von Krafttraining (Kraft und Muskelaufbau) und Ernährung.
Kein Backend, kein Account, keine Cloud: Alle Daten bleiben auf dem Gerät.
Die App gibt es auf Deutsch und Englisch (Auswahl im Onboarding und in den Einstellungen).

> **Mit Claude entwickelt:** Die komplette App (Code, Tests, Dokumentation, Build- und Release-Pipeline) wird vollständig mit [Claude](https://claude.ai) von Anthropic entwickelt.

## Download
<!-- latest-start -->
**[Neueste Beta-APK 6.3.5 herunterladen](https://github.com/Joshiw05/stickpump/releases/latest/download/Stickpump.apk)** (Version 6.3.5 Beta vom 2027-01-02, signiert, Android 8 oder neuer)
<!-- latest-end -->

Alle Versionen: [Releases](https://github.com/Joshiw05/stickpump/releases). Downloads gibt es nur ab Version 5.0.0, ältere Releases zeigen nur noch die Patchnotes.

**Installieren:** [Android](#installation-auf-android) · [iPhone](#installation-auf-dem-iphone) · [Uhr (Wear OS)](#installation-auf-der-uhr)

## Installation auf Android
Du brauchst Android 8 oder neuer.

1. Oben auf **Neueste Beta-APK herunterladen** tippen und die Datei nach dem Download öffnen.
2. Android fragt beim ersten Mal, ob dein Browser Apps installieren darf. Auf **Einstellungen** tippen, die Erlaubnis einschalten und zurückgehen.
3. **Installieren** tippen. Meldet Play Protect eine unbekannte App oder empfiehlt einen Scan: Das liegt daran, dass die App nicht aus dem Play Store kommt.
4. Stickpump öffnen und der Einrichtung folgen.

**Updates:** In der App unter Mehr (Zahnrad) > Stickpump (ganz unten) auf **Nach Update suchen** tippen. Ab 5.0 sucht die App auch beim Start (abschaltbar) und prüft jede neue Version vor dem Installieren auf Echtheit. Deine Daten bleiben erhalten.

**Du kommst von 4.7.2 oder älter?** Ab 5.0 ist Stickpump für Android eine neue App (App-ID `de.stickpump.app`). Sie wird neben der alten installiert und startet leer. Erstelle erst in der alten App eine Sicherung, lies sie in der neuen ein und lösche die alte App erst, wenn alles da ist: [Umzugsanleitung](docs/UMZUG-5.0.md).

**Meldet Android einen Konflikt mit einer vorhandenen App?** Dann ist noch eine unsignierte Version (bis 2.2.0) installiert. Erst in der App eine Sicherung erstellen, dann deinstallieren und neu installieren.

## Installation auf dem iPhone
Auf dem iPhone läuft Stickpump als Web-App, ohne App Store und ohne Sideloading. Du brauchst iOS 18.2 oder neuer.

1. **https://app.stickpump.de** in Safari öffnen. Chrome und andere Browser gehen ab iOS 16.4 genauso.
2. Auf **Teilen** tippen (das Quadrat mit dem Pfeil, je nach Safari-Ansicht im Menü neben der Adresse) und **Zum Home-Bildschirm** wählen.
3. Stickpump über das neue Symbol öffnen und der Einrichtung folgen. Danach läuft die App auch ohne Internet.

**Umzug:** Sicherungen aus der Android- und der bisherigen iPhone-App lassen sich in der Einrichtung einlesen.
**Wichtig:** Die Daten liegen nur auf dem iPhone. Löschst du das Symbol, sind sie weg. Die App erinnert dich deshalb an Sicherungen.

Apple Health und Mitteilungen bei gesperrtem Bildschirm gibt es für Web-Apps nicht: [Funktionsvergleich](docs/PWA.md#funktionsvergleich).
Neue Versionen kommen von selbst. Die bisherige App zum Sideloaden wird nicht mehr weiterentwickelt.

## Installation auf der Uhr
Du brauchst eine Uhr mit Wear OS 3 oder neuer (zum Beispiel Galaxy Watch 4 bis 8 oder Pixel Watch), gekoppelt mit deinem Android-Handy. Uhr und Handy müssen im selben WLAN sein. Die Menünamen gelten für Samsung.

**1. Dateien holen**
1. Auf dem Handy Stickpump **5.0 oder neuer** installieren. Uhr und Handy brauchen beide 5.0, die alte Uhr-App danach entfernen ([Umzugsanleitung](docs/UMZUG-5.0.md)).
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
shell appops set de.stickpump.app REQUEST_INSTALL_PACKAGES allow
```

**Klappt das Koppeln nicht?** Der Code gilt nur, solange die Seite auf der Uhr offen ist. Sonst "Debugging über WLAN" aus- und wieder einschalten. In Gast- oder Firmennetzen dürfen sich Geräte oft nicht sehen, dann hilft ein Hotspot. Ein VPN auf dem Handy ausschalten. Hilft das nicht, Handy und Uhr neu starten.

## Screenshots
<!-- screenshots-start -->
| Dashboard | Training | Plan |
|---|---|---|
| <img src="docs/screenshots/dashboard.jpg" width="240" alt="Dashboard mit nächstem Training und Überblick"> | <img src="docs/screenshots/workout.jpg" width="240" alt="Workout-Screen mit Smart Progression"> | <img src="docs/screenshots/plan.jpg" width="240" alt="Plan-Generator: Erfahrung, Ziel, Trainingstage"> |

| Übungen | Training geschafft | Einstellungen |
|---|---|---|
| <img src="docs/screenshots/exercises.jpg" width="240" alt="Übungsdatenbank nach Muskelgruppen"> | <img src="docs/screenshots/finished.jpg" width="240" alt="Training geschafft mit Zusammenfassung"> | <img src="docs/screenshots/settings.jpg" width="240" alt="Einstellungen"> |

Aufgenommen mit Version 4.4.0 auf einem echten Android-Gerät, Statusleiste und persönliche Werte (Gewicht, Größe, Daten, Marken) sind durch Beispieldaten ersetzt. „Einstellungen“ und „Daten und Sicherung“ zeigen Version 5.2.0 aus der simulierten App.

| Schritte | Daten und Sicherung |
|---|---|
| <img src="docs/screenshots/steps.jpg" width="240" alt="Schritte-Seite mit Wochenverlauf, Ziellinie und Kennzahlen"> | <img src="docs/screenshots/settings-data.jpg" width="240" alt="Daten und Sicherung mit Karten für Sicherung, CSV und automatische Sicherung"> |

Schritte (Version 4.7.0) auf einem echten Android-Gerät mit Health Connect aufgenommen, Statusleiste abgeschnitten. Seit 5.2.0 steht das Tagesziel als Karte darunter.

| Ernährung: Heute | Lebensmittel suchen | Nährwert-Ampel | Menge in Gramm oder Portion | Coach Floribär |
|---|---|---|---|---|
| <img src="docs/screenshots/nutrition-today.jpg" width="240" alt="Tagesbilanz mit Kalorien, Makros und aufgeklappter Mahlzeit"> | <img src="docs/screenshots/nutrition-search.jpg" width="240" alt="Lebensmittelsuche mit Barcode-Scan"> | <img src="docs/screenshots/nutrition-quality.jpg" width="240" alt="Menge eintragen mit Nährwert-Ampel, Begründung und allen Nährwerten"> | <img src="docs/screenshots/nutrition-amount.jpg" width="240" alt="Menge eintragen mit Umschalter Gramm oder Portion"> | <img src="docs/screenshots/nutrition-coach.jpg" width="240" alt="Wochen-Check-in mit begründetem Vorschlag"> |

| Foto aufnehmen und beschreiben (nur Android) | Vorschlag prüfen und eintragen |
|---|---|
| <img src="docs/screenshots/nutrition-photo.jpg" width="240" alt="Foto einer Mahlzeit mit freiwilliger Beschreibung"> | <img src="docs/screenshots/nutrition-photo-result.jpg" width="240" alt="Erkannte Lebensmittel mit Mengen, Kalorien und Summe"> |

Foto-Erkennung (Version 5.4.0): aus der simulierten App, das Foto ist gezeichnet.

| Körperdaten: Muskelmasse als Verlauf, umschaltbar kg oder % |
|---|
| <img src="docs/screenshots/body-muscle.jpg" width="240" alt="Karte Muskelmasse mit Verlauf und Schalter kg oder Prozent"> |

Muskelmasse (Version 5.5.0): aus der simulierten App mit Beispielwerten.


Ernährung: aus der simulierten App mit Beispieldaten, nicht auf einem Gerät aufgenommen. „Heute“ und „Menge“ zeigen Version 5.3.0 (Vortag übernehmen, Vorlagen-Stern, Gramm oder Portion). Das Training mit dem Haken beim Satz ist noch das Foto von 4.4.0, es lässt sich nicht aus der simulierten App erzeugen.

| Web-App fürs iPhone | Lebensmittel teilen |
|---|---|
| <img src="docs/screenshots/web-app.jpg" width="240" alt="Dashboard in der Web-App"> | <img src="docs/screenshots/food-share.jpg" width="240" alt="Vorschau vor dem Senden an Open Food Facts"> |

Web-App und Teilen (Version 5.1.0): im Browser mit Beispieldaten aufgenommen, nicht auf einem iPhone.

<img src="docs/screenshots/watch.png" width="720" alt="Uhr-App: Satz eintragen, Pause mit Puls, Training starten, Spindnummer">

Uhr-App (Version 4.3.0): simuliert mit Beispieldaten, nicht auf einer Uhr aufgenommen.
<!-- screenshots-end -->

## Status
**Beta.** Aktuelle Version und Downloads: [Releases](https://github.com/Joshiw05/stickpump/releases). Dateien zum Herunterladen gibt es nur ab 5.0.0 (mit dem Release-Schlüssel signiert). Frühere Versionen sind nur noch als Patchnotes lesbar, ohne Download. Versionen bis 2.2.0 waren **Alpha** (vor der Signierung, nur Quellcode). Es gibt noch keinen vollen Release: Die neueste Beta ist auf GitHub als "Latest" markiert, ältere sind Vorabversionen. Änderungen je Version: [CHANGELOG.md](CHANGELOG.md).

## Funktionen
- **Pläne:** Smart-Generator (Kraft, Hypertrophie oder beides, wöchentliche Periodisierung, optionaler Deload, Fokus-Muskelgruppen), eigener Plan-Builder, Vorlagen, Pläne als .stickpump-Datei teilen und importieren, JSON-Import/Export, Onboarding mit Vorlage, eigenem Plan oder Generator
- **Training:** nächstes Training nach Wochentag, Übungstausch (Ersatz nach Bewegung), Drop-Sets, Supersätze mit automatischem Wechsel, Smart Warm-ups, Scheibenrechner, Pausen- und Session-Timer, RIR 0 bis 6+, volle und Teilwiederholungen, einfaches Cardio-Tracking, am Ende jedes Trainings das bewegte Gesamtgewicht mit wechselndem lustigem Vergleich (z. B. "10.000 Döner gehoben")
- **Uhr (Wear OS):** Training starten und beenden, Sätze mit einem Tipp bestätigen und nachträglich ändern, Pausen-Timer mit Vibration, Puls live, Spindnummer am Ende, funktioniert auch ohne Verbindung zum Handy
- **Geräte und Gyms:** mehrere Gym-Profile, Maschinen (Hoist, Hammer Strength, Gym80) nach Bewegung mit optionalem Hersteller, Gewichtsstapel, Hantelbank als Equipment, Spindnummer
- **Übungen:** Übungsdatenbank mit Varianten (einarmig, beidarmig, abwechselnd) und eigenen 2D-Animationen, Suche auf Deutsch und Englisch
- **Progression:** regelbasiert und erklärbar (Double Progression, linear, RIR-Autoregulation), Anfänger-Planlogik
- **Auswertung:** Dashboard, Levels-Körperkarte (Mann und Frau), Volumen je Körperregion, Rekorde, Phasenvergleich, Körperdaten und Körperzusammensetzung (Fettanteil, Muskel-, Knochenmasse, Grundumsatz) mit Health Connect, Schritte-Karte im Dashboard (nur Android, aus Health Connect), Historie nachträglich bearbeiten, CSV-Export
- **Ernährung:** Tagebuch mit Kalorien und Makros (Mahlzeiten als Vorlage, Vortag übernehmen), 245.000 Lebensmittel offline (BLS 4.0, Open Food Facts Deutschland), Barcode-Scan, auf Wunsch Mahlzeiten per Foto erkennen (nur Android, läuft auf dem Gerät, Modell mit 3,5 GB wird erst nach dem Einschalten geladen und belegt danach rund 6 GB), Nährwert-Ampel mit Begründung und alle Nährwerte (Zucker, gesättigtes Fett, Ballaststoffe, Salz) beim Eintragen, eigene Lebensmittel (exportierbar als Datei, mit Barcode auf Wunsch an Open Food Facts teilbar), Kalorienziel für Abnehmen, Halten oder Aufbauen, Coach Floribär mit wöchentlichem, begründetem Vorschlag
- **Daten:** In-App-Update (Suche nach neuerer Version in den GitHub-Releases, Installation der signierten APK), Backup/Restore (mit eigenen Übungsvideos), automatische Sicherung in einen Ordner oder optional direkt in Google Drive (versteckter App-Bereich), Wiederherstellen der letzten Sicherung direkt im Onboarding, Import-Dialog für die Google-Sicherung, kg/lb

Nicht-Ziele: automatisches Conditioning, Mobility, Power-Training, Social.

## Bauen
Voraussetzungen: JDK 21, Android SDK (`scripts/setup_android_sdk.sh`), Gradle 8.14.
```
gradle :core:jvmTest :app:testDebugUnitTest :wear:testDebugUnitTest
gradle :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
gradle -p web wasmJsBrowserDistribution && python3 scripts/build_pwa.py   # web/build/Stickpump-PWA-….zip
```
Ein signierter Release-Build braucht eine eigene `keystore.properties` außerhalb des Repos (`-PsigningProps=/pfad/keystore.properties`). Schlüssel gehören nie ins Repository. Die Beta-APKs baut der Workflow [Release APK](.github/workflows/release.yml) automatisch mit Secrets.

## Aufbau
- `core/`: reines Kotlin/JVM (Domain, Regeln, Progression, Plangenerator, Tests)
- `shared/`: gemeinsame Bildschirme, Datenbank und Texte für Android und iOS (Compose Multiplatform, Room)
- `app/`: Android-Hülle (Code-Package `de.gymtracker`, App-ID `de.stickpump.app`)
- `wear/`: Uhr-App für Wear OS, getestet auf einer Galaxy Watch 6 ([Plan](docs/UHR-PLAN.md))
- `web/`: Web-App fürs iPhone, eigener Gradle-Bau mit denselben Bildschirmen ([Aufbau und Vergleich](docs/PWA.md))
- `docs/`: Fortschritt, Backlog, Datenquellen und Lizenzen

## Datenschutz

Siehe [PRIVACY.md](PRIVACY.md): Daten bleiben auf dem Gerät. Gesendet wird nur, was du selbst anstößt: die optionale Google-Drive-Sicherung in deinen privaten App-Ordner und das freiwillige Teilen einzelner Lebensmittel mit Open Food Facts.

## Lizenz und Drittquellen
**Alle Rechte vorbehalten** (© 2026 Joshua), siehe [LICENSE](LICENSE). Der Quellcode ist öffentlich einsehbar, darf aber ohne Erlaubnis nicht kopiert, verändert, weitergegeben oder verkauft werden, auch nicht in App-Stores. Die offiziellen, signierten Builds aus den [Releases](https://github.com/Joshiw05/stickpump/releases) darfst du privat nutzen.

Frühere Versionen (bis einschließlich 4.4.0 und der Stand davor) wurden unter der MIT-Lizenz veröffentlicht. Das lässt sich für bereits bezogene Kopien nicht zurücknehmen, der Text liegt in [docs/LICENSE-MIT-bis-4.4.0.txt](docs/LICENSE-MIT-bis-4.4.0.txt). Die Umstellung gilt für neuen Code, der Git-Verlauf bleibt unverändert.

Drittquellen behalten ihre eigenen Lizenzen und Pflichten (zum Beispiel Open Food Facts und die daraus erzeugte Lebensmitteldatenbank unter ODbL, BLS unter CC BY 4.0, Bibliotheken unter Apache-2.0): `docs/DATA_SOURCES.md` und die Lizenzseite in der App.
