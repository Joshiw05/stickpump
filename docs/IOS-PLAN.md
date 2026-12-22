# Stickpump iOS: Phasenplan

## Stand 2026-12-22
| Phase | Stand |
|---|---|
| I0 Vorbereitung | fertig |
| I1 KMP-Gerüst | fertig |
| I2 Daten | fertig, eigene Klasse `AppGraph` statt Koin, `NSUserDefaults` statt DataStore |
| I3 UI-Portierung | fertig, alle Bildschirme liegen in `:shared` |
| I4 Plattformfunktionen | Mitteilung zum Pausenende, Haptik, Dateidialoge, Sicherung und Barcode-Scan gebaut. Offen: Apple Health, automatische Sicherung, eigene Videos vom Gerät |
| I5 Verteilung | CI baut eine unsignierte IPA als Build-Artefakt. Offen: IPA an Releases hängen, iOS-Screenshots |
| I6 Gerätetest | offen, braucht ein iPhone |
| I7 App Store | offen, braucht ein Entwicklerkonto |

Der Plan darunter ist der ursprüngliche Stand vom 21.12.2026.

## Entschieden (mit Joshua)
1. Architektur: Compose Multiplatform komplett (Logik und UI geteilt, kein SwiftUI-Neubau).
2. Build ohne Mac: GitHub-Actions-macOS-Runner (Build, Tests, unsignierte IPA).
3. Verteilung: erst Sideloading (AltStore, SideStore, ggf. EU-Alternativ-Marktplätze), App Store/TestFlight später.

## Annahmen (Vorschläge von Claude, noch nicht bestätigt)
- Ersatz Hilt: Koin (KMP-fähig). Room: Room KMP (SQLite-Bundled-Driver). DataStore: KMP-Version.
- Navigation Compose, ViewModel, Coroutines/Flow sind KMP-fähig.
- Zeit in :core: kotlinx-datetime statt java.time.
- Ein Monorepo, ein Release-Prozess, Version gemeinsam für Android und iOS.
- Feature-Parität pro Änderung ist Pflicht: Definition of Done enthält grünen iOS-CI-Build.

## Ist-Stand (geprüft)
- :core: 51 Dateien, davon 11 mit java.* (java.time in 10, java.util.Locale, String.format in 6 Stellen). Sonst reines Kotlin.
- :app: 155 Dateien, Compose, Room, Hilt, Health Connect, Auto-Backup (Google Drive), Media3, Foreground-Service-Timer.

## Ersatz für Android-Teile
| Android | iOS / KMP |
|---|---|
| Room | Room KMP (gleiches Schema, Migrationen bleiben) |
| Hilt (KSP) | Koin |
| DataStore | DataStore KMP |
| Health Connect | HealthKit (expect/actual). Achtung: HealthKit braucht ein Entitlement, das kostenlose Apple-IDs nicht bekommen. Mit Sideloading ohne Dev-Konto erst mal ohne Health-Sync. |
| Google Drive Auto-Backup | iCloud Drive/Dateien-App (Dokumentenordner) oder manuelles Export/Import der Sicherungs-ZIP. iCloud-Container braucht ebenfalls Dev-Konto. |
| Foreground-Service (Pausen-/Session-Timer) | iOS hat keinen Foreground-Service: Zeitstempel speichern + lokale Benachrichtigung zum Ablauf, optional Live Activity (Dev-Konto/Swift-Teil). |
| Media3 (Videos) | AVPlayer via expect/actual |
| Datei-/Bild-Picker, Share, In-App-Update | expect/actual; In-App-Update entfällt auf iOS (AltStore aktualisiert), stattdessen Hinweis |
| Benachrichtigungen | UNUserNotificationCenter |
| Haptik/Töne | UIImpactFeedbackGenerator / AudioToolbox |

## Phasen
Jede Phase: Android bleibt grün, Tests laufen, PROGRESS.md aktualisiert, eigene Version/Beta-Release.

**I0 Vorbereitung (noch vor iOS, Android-only, geringes Risiko)**
- :core von java.* befreien (kotlinx-datetime, Formatierung in die UI), Regel in CLAUDE.md: kein java.*/android.* in :core.
- Test-Check: alle :core-Tests laufen weiter. Ernährungslogik von Anfang an so gebaut (Hinweis an Ernährungs-Thread ist raus).

**I1 KMP-Gerüst**
- :core zu KMP-Modul (commonMain, jvm + iosArm64 + iosSimulatorArm64). Tests in commonTest.
- Neues Modul :shared (UI + Daten) neben :app; :app wird dünne Android-Hülle. iosApp-Xcode-Projekt (minimal, Wrapper).
- CI: macOS-Runner baut Framework und führt iOS-Simulator-Tests aus. Ziel: leere App startet im Simulator.

**I2 Daten**
- Room KMP, Entities/DAOs/Migrationen nach commonMain. DataStore KMP. Koin statt Hilt. Backup-Format (ZIP/JSON) bleibt identisch, damit Android-Sicherung auf iOS importierbar ist.

**I3 UI-Portierung**
- Screens nach commonMain verschieben, Theme, Navigation, eigene Canvas-Diagramme und Body-Map (laufen unverändert). Android-spezifisches hinter expect/actual.

**I4 Plattformfunktionen**
- Timer mit lokalen Benachrichtigungen, Medien (AVPlayer), Picker/Share, Haptik, optional HealthKit und iCloud (nur mit Dev-Konto).

**I5 Verteilung**
- CI erzeugt unsignierte IPA als Release-Asset neben der APK. Anleitung für AltStore/SideStore (7-Tage-Limit, Refresh, max. 3 Apps bei freier Apple-ID). Datenschutz/README ergänzen, iOS-Screenshots.

**I6 Gerätetest und Härtung**
- Erster Test auf echtem iPhone (Simulator ersetzt das nicht), Performance, Darstellung, Datenmigration Android zu iOS per Backup.

**I7 Optional: App Store / TestFlight**
- Dev-Konto (99 USD/Jahr), Signierung per Fastlane Match oder CI-Secrets, Review-Richtlinien, Datenschutzangaben. Entscheidung später.

## Laufender Betrieb
- Änderungen immer in commonMain; nur echte Plattformunterschiede in androidMain/iosMain.
- CI-Matrix: Android-Tests + iOS-Simulator-Tests pro PR. Beide Builds müssen grün sein.
- Beta-Release veröffentlicht APK und IPA gemeinsam mit derselben Versionsnummer.

## Risiken
- Compose Multiplatform iOS ist stabil, aber einzelne Libs (Media, Picker) brauchen expect/actual.
- Free-Apple-ID-Limits (7 Tage, kein HealthKit/iCloud).
- Nichts davon läuft ohne iPhone-Test sicher; Simulator-Tests sind kein Gerätetest.
- macOS-Runner kosten bei privatem Repo 10x Minuten. Das Repo ist derzeit öffentlich, also kostenlos.
