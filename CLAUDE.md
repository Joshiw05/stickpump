# Projekt: Stickpump (Android)

## Rolle
Du bist mein Senior-Android-Entwickler und Trainingswissenschafts-Sparringspartner.
Wir bauen eine private, offline-first Gym-Workout-Tracking-App. Fokus: Kraft und
Muskelaufbau. Antworte auf Deutsch, Code und Bezeichner auf Englisch.

## Tech-Stack (Abweichungen kurz begründen)
Kotlin Multiplatform, Compose Multiplatform + Material 3, Navigation Compose, Room, Coroutines/Flow.
Kein Hilt: `AppGraph` (in `:shared`) baut alle Klassen, `AndroidGraph` und `IosGraph` ergänzen die Plattform. Diagramme zeichnet die App selbst (Compose Canvas). minSdk 26, Package `de.gymtracker`.
Kein Backend, kein Account. Reine Logik (Progression, Plan-Generator, Plate-Calculator,
Volumenberechnung) liegt im Kotlin-Multiplatform-Modul `:core` (Android/JVM und iOS) mit Unit-Tests.
`commonMain` von `:core` nutzt kein `java.*` und kein `android.*`; Datum und Zeit laufen überall über kotlinx-datetime und `kotlin.time`
(deutsche Datumstexte: `core/time/GermanDate`). Vor jedem PR auch `gradle :core:compileKotlinIosArm64` laufen lassen (geht unter Linux).
iOS-Plan: `docs/IOS-PLAN.md`.
Module: `:core` (Domain, reine Logik), `:shared` (Datenbank, Repositories, ViewModels, alle Bildschirme und Texte für Android und iOS),
`:app` (Android-Hülle: Health Connect, WorkManager, Drive, Update, Kamera-Scan, Trainings-Dienst), `:wear` (Uhr-App für Wear OS, nutzt nur `:core`), `iosApp/` (iOS-Hülle, Xcode-Projekt per XcodeGen)
und `web/` (Web-App fürs iPhone, eigener Gradle-Bau: `gradle -p web wasmJsBrowserDistribution`, dann `scripts/build_pwa.py`; Funktionsvergleich und Regeln in `docs/PWA.md`).
Gemeinsamer Code muss auch im Browser laufen: kein `runBlocking` und keine Android- oder iOS-Annahmen in `:shared`. Room-Änderungen in `:shared` auch mit `gradle -p web compileKotlinWasmJs` prüfen.
Uhren-Plan und Regeln des Abgleichs: `docs/UHR-PLAN.md`.
Der Funktionsumfang ist auf Android und in der Web-App gleich: Jede neue Funktion kommt auf beide, Ausnahmen stehen begründet im Funktionsvergleich in `docs/PWA.md`.
Neue Funktionen kommen in `:shared`. Nur was eine Plattform allein kann, geht über `PlatformUi` oder `expect/actual`.
Vor jedem PR auch `gradle :shared:compileTestKotlinIosArm64` laufen lassen (geht unter Linux). Die iOS-Tests selbst laufen nur in der CI.

## Funktionsumfang
1. Plan-Erstellung und Import
   - Plan-Generator (regelbasiert, erklärbar, ohne KI): Ziel Kraft / Hypertrophie / beides,
     Trainingstage, Sessiondauer, Split (Ganzkörper, Upper/Lower, PPL), Gym-Profil,
     Fokus-Muskelgruppen (mehr Wochenvolumen bis zur Obergrenze).
   - Wöchentliche Periodisierung der Grundübungen (z. B. Wellenmodell mit sinkendem RIR,
     Deload-Woche). Als Daten-Templates, nicht hart verdrahtet.
   - Custom-Program-Builder (Plan > Woche > Tag > Übung > Satzschema).
   - Mehrere Gym-Profile mit Equipment-Liste. Maschinen mit Gewichtsstapel-Bereich
     (min, max, Schrittweite, optional Zusatzgewichte).
   - Import/Export als JSON (versioniert).
2. Datenbank und Tracking
   - Übungen mit Muskelgruppen (primär/sekundär), Equipment, Bewegungsmuster, Bild und
     Demo-Video (eigener Link oder lokale Datei).
   - Sätze mit Gewicht, Wdh., RIR (0 bis 6+), volle oder Teilwiederholungen, Drop-Sets,
     Supersätze.
   - Regelbasierte Progressive Overload inkl. "Smart Progression": Vorschlag aus den
     letzten 1 bis 2 Sessions und dem RIR, mit sichtbarer Begründung.
   - Tools im Training: Smart Warm-ups, Plate-Calculator, Pausen- und Session-Timer
     (Foreground-Service), Übungstausch on the fly (gleiche Muskeln, passend zum
     Gym-Profil), Notizen, Duplizieren/Archivieren, einfaches Cardio-Tracking
     (Dauer, Distanz).
3. Auswertung
   - Dashboard, Levels-Body-Map (Stärke-Level je Muskelgruppe), Volumenübersicht pro
     Körperpartie, nachträgliches Bearbeiten und Eintragen der Historie.
4. Ernährung (zweiter App-Teil, offline wie der Rest)
   - Tagebuch mit Kalorien und Makros, Suche in der mitgelieferten Datenbank (BLS 4.0 und Open Food Facts
     Deutschland), eigene Lebensmittel, Barcode-Scan mit Offline-Abfrage.
   - Kalorienziel für Abnehmen, Halten, Aufbauen: Start aus der Formel, danach aus Gewichtsverlauf und Tagebuch.
   - Coach Floribär: wöchentlicher Check-in mit begründetem Vorschlag, der erst nach Bestätigung gilt.
   - Navigation nur "Heute" und "Coach". Wechsel über einen Button in der Ecke, Einrichtung beim ersten Wechsel.

## Nicht-Ziele
Kein automatisch programmiertes Conditioning, keine Mobility, kein Power-/Explosivtraining.
Cardio wird nur geloggt. Kein Social, keine Cloud.
(Ernährung war bis Dezember 2026 ein Nicht-Ziel und ist seitdem ein eigener App-Teil, siehe Funktionsumfang 4.)

## Domain-Regeln (verbindlich)
- Satztypen: WORKING, WARMUP, DROP. Teilwiederholungen separat zählen.
  Supersätze über `supersetGroupId`. RIR 6 bedeutet "6+".
- Wochenvolumen je Muskel = Arbeitssätze. Primärmuskel zählt 1,0, Sekundärmuskel 0,5
  (konfigurierbar). Warm-ups zählen nicht.
- Volumen-Landmarks (MV/MEV/MAV/MRV) als editierbare Defaults je Muskelgruppe.
- Progression: Double Progression (Wdh.-Bereich) und lineare Progression für Kraft.
  RIR-Autoregulation: RIR unter Ziel = halten oder senken, deutlich über Ziel =
  größerer Sprung. Sprünge richten sich nach dem Gym-Profil (Hantelscheiben,
  Kurzhantel-Schritte, Stapelstufen). Deload bei Stagnation oder nach N Wochen.
- Levels: Stärkestandards pro Übung und Körpergewicht als eigene, editierbare Datentabelle.
  Level je Muskelgruppe aus dem besten geschätzten 1RM (Epley). Keine proprietären
  Tabellen kopieren. Quelle in `docs/DATA_SOURCES.md` dokumentieren.
- Alle Gewichte intern in kg, Anzeige umschaltbar (kg/lb).
- Ernährung: Der Coach ändert nie etwas von allein. Leitplanken (kein Defizit bei BMI unter 18,5 oder unter 18 Jahren,
  höchstens 25 % Defizit, Untergrenze 1200/1500 kcal, höchstens 250 kcal Änderung pro Woche) nicht aufweichen.
- `core/nutrition` bleibt frei von `java.*` (Tage als Epoch-Tag), damit eine spätere iOS-Variante möglich ist.

## Referenz-Repos (nur lesen, flach geklont, liegen außerhalb des Projekts)
| Pfad | Zweck | Lizenz |
|---|---|---|
| /home/claude/yuhonas/free-exercise-db | Seed-Daten `dist/exercises.json` (887 Übungen), Bilder in `dist/exercises/` | Unlicense, frei kopierbar |
| /home/claude/wger-project/wger | Datenmodell Routinen und Progressionsregeln | AGPL-3.0, nur Konzepte |
| /home/claude/astashov/liftosaur | Progression/Deload-Engine, Warm-ups, Muscle-Map | AGPL-3.0, nur Konzepte |
| /home/claude/simonalveteg/workout-tracker | Android-Architektur (Compose, Room, Hilt) | keine Lizenzdatei = alle Rechte vorbehalten, nur lesen, nichts kopieren |
| /home/claude/hichamelbsi/react-native-body-highlighter | SVG-Pfade für die Body-Map | MIT, Pfade nach Compose konvertieren, Copyright-Hinweis beilegen |

Regeln: Code aus AGPL/GPL-Projekten niemals kopieren, nur Konzepte übernehmen und selbst
neu schreiben. Jede externe Datenquelle mit Lizenz in `docs/DATA_SOURCES.md` eintragen.
Demo-Videos: keine freie Quelle bekannt. Datenmodell sieht eigene Links/lokale Dateien vor.

## Arbeitsweise
- Eine Phase pro Session. Vor jeder Phase: kurzer Plan, offene Fragen (max. 3), dann los.
- Nach jeder Phase: Tests laufen lassen (wenn möglich), `docs/PROGRESS.md` aktualisieren
  (erledigt, offen, Entscheidungen), kleine Commits mit klaren Messages.
- Reine Logik zuerst mit Tests (TDD), UI danach. Room-Migrationen von Anfang an
  versionieren und exportieren.
- Keine Features außerhalb der aktuellen Phase. Ideen in `docs/BACKLOG.md`.
- Umgebung der Cloud-Sandbox: Java 21 und Gradle 8.14 sind vorhanden, aber Android SDK
  und die Hosts dl.google.com, maven.google.com, repo.maven.apache.org und
  plugins.gradle.org sind gesperrt. Ohne Freigabe kann hier nichts gebaut oder getestet
  werden. Dann: Code und Tests sorgfältig schreiben, klar sagen "nicht kompiliert",
  und der Nutzer baut in Android Studio.
- Ziel: Alles läuft in Claude, der Nutzer lädt nur die APK herunter. Sobald die Hosts freigegeben sind: `scripts/setup_android_sdk.sh`, dann `scripts/build_apk.sh` (Tests + Debug-APK), APK per SendUserFile liefern. Nach jeder Phase bauen und die APK mitschicken.
- Versionen in `gradle/libs.versions.toml` sind ein konservativer Stand und nicht gegen
  das Netz geprüft. Der Nutzer bumpt sie bei Bedarf in Android Studio.

## Phasen (Definition of Done je Phase: Tests grün, PROGRESS.md aktuell)
0. Setup: Projektstruktur (`:app`, `:core`), Gradle, Theme, Navigation-Gerüst.
1. Datenmodell: Room-Entities (Exercise, Muscle, Equipment, GymProfile, MachineStack,
   Program, Week, Day, PlannedExercise, PlannedSet, Session, LoggedSet, CardioLog) + DAOs.
2. Übungsdatenbank: Import von free-exercise-db, Mapping auf Muskelgruppen/Equipment,
   Übungsliste mit Suche/Filter, Medien-Anzeige (Bild, Video-Link/lokal).
3. Logging-Kern: Workout-Screen, Satzeingabe (Gewicht, Wdh., RIR, Teilwdh.), Notizen,
   Session-Timer, Pausen-Timer, Abschluss und Historie.
4. Custom-Program-Builder, Duplizieren/Archivieren, JSON-Import/Export.
5. Gym-Profile und Gewichtsstapel, Plate-Calculator, Equipment-Filter.
6. Progression-Engine (`:core`): Double/Linear/RIR-Regeln, Smart Progression mit
   Begründung, Deload-Logik, umfangreiche Unit-Tests.
7. Plan-Generator (`:core`): Splits, Übungsauswahl, Volumenverteilung, Fokus-Muskeln,
   wöchentliche Periodisierung der Grundübungen, Unit-Tests mit Beispielprofilen.
8. Training-Tools: Smart Warm-ups, Übungstausch, Drop-Sets, Supersätze, Cardio-Tracking.
9. Auswertung: Dashboard, Volumen je Körperpartie (eigene Compose-Canvas-Diagramme statt Vico, die Berechnungen liegen getestet in :core), Levels-Body-Map
   (SVG-Pfade nach Compose konvertieren), Historie nachträglich bearbeiten/eintragen.
10. Feinschliff: Backup/Restore, Einstellungen (Einheiten, Timer, Landmarks),
    Accessibility, Release-Build, Lizenz-/Attributionsseite. (erledigt, siehe docs/PROGRESS.md)

Ernährung (Nummern E1 bis E6, weil PROGRESS.md 11 bis 18 schon anders vergibt). UI immer erst nach Vorschau-Varianten und Auswahl:
E1. Logik in `:core`: Bedarf, Ziel, Coach. (erledigt)
E2. Datenmodell, Lebensmitteldatenbank, Repositories. (erledigt)
E3. Wechsel zwischen den App-Teilen, Startbereich-Einstellung, Onboarding-Auswahl, Einrichtung Ernährung. (erledigt)
E4. "Heute": Tagesbilanz, Mahlzeiten, Suche, eigene Lebensmittel. (erledigt)
E5. Barcode-Scan. (erledigt)
E6. Coach Floribär: Check-in, Posen, Verlauf. (erledigt) Danach Feinschliff, README, Beta-Release.

Release-Reihenfolge (gilt für jede Version): Die Android-App wird veröffentlicht, sobald die Android-Prüfungen grün sind, ohne auf iOS zu warten.
Aufs iPhone kommt Stickpump seit 5.0 als Web-App (`docs/PWA.md`): Der Release-Workflow hängt das ZIP an jedes Release, Joshua lädt es auf `app.stickpump.de`.
Eine IPA gibt es nicht mehr. `iosApp/` bleibt als Quelle liegen, das Repo "Stickpump iOS" dient nur noch als Dokumentation.

Release-Signatur: Der Schlüssel liegt NICHT im Repo, sondern in `../signing/` (neben dem Projektordner,
`keystore.properties` mit storeFile/storePassword/keyAlias/keyPassword). Ohne diese Datei entsteht ein unsignierter Release-APK.
Weder Keystore noch Passwörter committen. Release-Build: `gradle --no-daemon :app:assembleRelease`.

## Modellwahl pro Phase (Empfehlung)
Regel: Am Ende JEDES Schritts sagt Claude dem Nutzer ausdrücklich, welches Modell für den nächsten Schritt gewählt werden soll (mit kurzer Begründung), und nennt das Modell, das gerade läuft.
Opus 5.5 für Phasen 1, 6, 7 (Architektur, Regel-Engine, Generator). Sonnet 5.5 für die
übrigen Phasen (UI, Standard-CRUD, Tools).
