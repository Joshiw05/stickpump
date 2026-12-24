# Stickpump iOS: Phasenplan

## Stand 2026-12-22
| Phase | Stand |
|---|---|
| I0 Vorbereitung | fertig |
| I1 KMP-Gerüst | fertig |
| I2 Daten | fertig, eigene Klasse `AppGraph` statt Koin, `NSUserDefaults` statt DataStore |
| I3 UI-Portierung | fertig, alle Bildschirme liegen in `:shared` |
| I4 Plattformfunktionen | fertig, siehe Vergleich unten |
| I5 Verteilung | über AltStore: Der Release-Workflow hängt die IPA an und schreibt die Quelle `altstore.json`. Lief noch nie. Offen: iOS-Screenshots |
| I6 Gerätetest | offen, braucht ein iPhone |
| I7 App Store | offen, braucht ein Entwicklerkonto |

> **24.12.2026:** Statt App Store und IPA kommt Stickpump ab 5.0 als Web-App aufs iPhone (Entscheidung Joshua), siehe [PWA.md](PWA.md). IPA-Bau und AltStore-Quelle sind entfernt. `iosApp/` und dieser Plan bleiben als Dokumentation, der Simulator-Test läuft nur noch von Hand.

## Funktionsvergleich
Regel: Jede Funktion gibt es auf beiden Plattformen. Bildschirme und Logik liegen in `:shared`, nur der Zugriff aufs System unterscheidet sich.

| Funktion | Android | iOS |
|---|---|---|
| Training, Pläne, Auswertung, Ernährung, Einrichtung | gemeinsamer Code | gemeinsamer Code |
| Gewicht und Körperfett lesen, Trainings schreiben | Health Connect | Apple Health |
| Körperzusammensetzung lesen (Magermasse, Knochenmasse, Körperwasser, Grundumsatz) | Health Connect, alle vier | Apple Health liefert nur die Magermasse. Knochenmasse, Körperwasser und Grundumsatz gibt es dort nicht als Messwert, die Karte zeigt dann nur, was da ist. |
| Schritte im Dashboard lesen | Health Connect (Karte "Schritte") | HealthKit: `HKStatisticsCollectionQuery` mit `HKQuantityTypeIdentifierStepCount` im `AppleHealthGateway`. Nicht kompiliert und nie auf einem iPhone gelaufen. Ob Apple Health per Sideloadly/AltStore läuft, klärt der iOS-Thread |
| Sicherung von Hand, Wiederherstellen, CSV, JSON | ja | ja, gleiches Dateiformat |
| Automatische Sicherung in einen Ordner | WorkManager, auch bei geschlossener App | beim Öffnen der App, wenn fällig, und nach jedem Training |
| Direkt mit Google Drive verbinden | ja | **fehlt**, braucht eine iOS-Client-ID von Google. Ersatz: Google Drive über die Ordnerauswahl |
| Pausen-Timer | laufende Mitteilung mit Countdown | Mitteilung zum Pausenende. **Ohne** laufenden Countdown, das bräuchte eine Live Activity (Swift-Erweiterung) |
| Tipp auf die Mitteilung öffnet das Training | ja | ja |
| Eigene Videos vom Gerät | Verweis auf die Datei | Kopie in der App, nicht Teil der Sicherung |
| Barcode-Scan | ja | ja |
| Warnung vor Ablauf der Signierung | unnötig, Android-Signaturen laufen nicht ab | Mitteilung einen Tag vorher, Karte im Dashboard ab zwei Tagen vorher, Datum unter "Version und Patchnotes" |
| Update | lädt und installiert die APK | öffnet die Quelle in AltStore |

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
| Health Connect | HealthKit (expect/actual). HealthKit braucht ein Entitlement. Die IPA enthält es, mit Sideloadly und kostenloser Apple-ID fehlt es auf dem iPhone (22.12.2026). Laut Berichten schalten Sideloading-Tools HealthKit bei der App-ID nicht frei, das gilt wohl auch für AltStore. Offen: Installation mit Xcode oder bezahltes Entwicklerkonto. |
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
- Free-Apple-ID-Limits (7 Tage, kein eigener iCloud-Container, HealthKit ungeklärt).
- Nichts davon läuft ohne iPhone-Test sicher; Simulator-Tests sind kein Gerätetest.
- macOS-Runner kosten bei privatem Repo 10x Minuten. Das Repo ist derzeit öffentlich, also kostenlos.
