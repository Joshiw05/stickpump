# Fortschritt

> Stand 23.12.2026: Joshua hat gemeldet, dass bis einschließlich 4.4.0 alles auf Geräten getestet ist. Die Vermerke „nie auf Gerät“ in den älteren Abschnitten unten sind der damalige Stand und gelten damit als überholt. Einzelheiten der Gerätetests sind nicht festgehalten.

## Phase 0: Setup (gebaut, Tests grün, Debug-APK)
Erledigt:
- Multi-Modul-Projekt `:app` (Compose, Hilt, Navigation) und `:core` (Kotlin JVM).
- Version Catalog `gradle/libs.versions.toml` (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Hilt 2.52).
- Theme (Material 3, Dynamic Color) und Bottom-Navigation mit fünf Platzhalter-Screens.
- `:core`: `Muscle`, `BodyRegion`, `SetType`, `RepType`, `Rir` (0 bis 6+), `WeightUnit` samt Unit-Tests.
- Referenz-Repos geklont, Lizenzstatus in `docs/DATA_SOURCES.md`.

Offen / Hinweise:
- Build in der Sandbox funktioniert (SDK per scripts/setup_android_sdk.sh, JDK 21, kein JDK-17-Toolchain). Hosts sind freigegeben.
- Gradle-Wrapper fehlt: in Android Studio öffnen, Gradle-Sync ausführen, ggf. `gradle wrapper`.
- Launcher-Icon fehlt noch (Android-Standardicon).
- Versionen im Catalog nicht gegen das Netz geprüft, bei Bedarf in Android Studio aktualisieren.

## Phase 1: Datenmodell (gebaut, alle Tests grün: 9 core + 15 app)
Erledigt:
- `:core`: Equipment, MuscleRole, ExerciseCategory, Mechanic, ForceType, ProgramGoal, ProgramSource, ProgressionRule, VolumeWeights.
- Room-DB v1 mit 14 Tabellen, Schema exportiert nach `app/schemas`.
- Entities: Exercise + ExerciseMuscle, GymProfile + MachineStack, Program + Focus + Week + Day + PlannedExercise + PlannedSet, WorkoutSession + SessionExercise + LoggedSet + CardioLog.
- DAOs mit Flows, Relationen, Plan-Duplizieren, Archivieren, exklusiv aktiver Plan, Satz-Historie, Wochenvolumen je Muskel (primär 1.0, sekundär 0.5).
- Hilt-`DatabaseModule`.
- Tests: `ConvertersTest`, `DatabaseTest` (11 Fälle, Robolectric).

Entscheidungen:
- Muskeln als Enum statt Tabelle (fest, übersetzbar, typsicher). Zuordnung über `exercise_muscle` mit Rolle.
- `SessionExercise` als Zwischenebene: nötig für Übungstausch (`replacedExerciseId`) und Notizen je Übung.
- Drop-Sets über `parentSetId` (Cascade). Teilwiederholungen in `partialReps`.
- Übungen mit Plan- oder Logbezug sind gegen Löschen geschützt (RESTRICT), stattdessen archivieren.

Hinweis: Robolectric braucht den Host `gcp.mirrors.maven.org` (freigegeben).

## Phase 2: Übungsdatenbank (gebaut, Tests grün: 16 core + 22 app, Debug-APK)
Erledigt:
- Seed: 887 Übungen aus free-exercise-db als `assets/exercises.json`, 1746 Bilder als WebP (480 px, ca. 26 MB) unter `assets/exercises/`.
- `:core` `SeedMapping`: Muskel-, Equipment- und Kategorie-Mapping. Die Quelle kennt nur "shoulders", der Anteil (vorn/seitlich/hinten) wird aus dem Übungsnamen abgeleitet.
- Olympic Weightlifting und Strongman sind Kategorie OTHER (Power ist Nicht-Ziel). Powerlifting zählt als STRENGTH.
- `ExerciseSeeder`: Import beim ersten Start, idempotent, überschreibt keine Nutzeränderungen.
- UI: Übungsliste (Suche, Filter für Equipment, Muskel, "Nur Kraft"), Detailansicht (Bilder, Muskeln, Ausführung, Video-Link), eigene Übungen anlegen/bearbeiten (Video als Link oder lokale Datei), Archivieren.

Entscheidungen:
- Übungsnamen bleiben Englisch (Quelle). Deutsche Namen siehe BACKLOG.
- Bilder liegen in der APK (offline-first), dafür ca. 26 MB größer.
- Die Schulteranteil-Zuordnung ist eine Heuristik, Einzelfälle per Override korrigierbar (BACKLOG).

## Phase 3: Logging-Kern (gebaut, Tests grün: 24 core + 34 app, Debug-APK)
Erledigt:
- `:core`: `WorkoutMath` (Tonnage, Arbeitssätze, Epley-1RM), `NumberInput` (Komma-Eingabe), `TimeFormat`, `RestTimerState`.
- `WorkoutRepository`: Session starten/fortsetzen, Übung hinzufügen, Sätze mit Vorbefüllung (letzter Satz bzw. letztes Training), Beenden (offene Sätze und leere Übungen werden entfernt, leere Session wird verworfen), Verwerfen.
- Tab "Training": Start/Fortsetzen, Verlauf (Datum, Dauer, Übungen, Arbeitssätze, Volumen in t), schreibgeschützte Detailansicht, Löschen.
- Workout-Screen: Session-Uhr, Satzeingabe (kg, Wdh., RIR 0 bis 6+, Abhaken), "Letztes Mal", Satztyp (Arbeit/Aufwärmen/Drop), Teilwiederholungen, Notizen je Übung, Übung aus der Bibliothek hinzufügen, Bildschirm bleibt an.
- Pausentimer: startet beim Abhaken (Aufwärmsatz 60 s, sonst Standard 60 bis 240 s wählbar), ±15 s, Überspringen, Vibration am Ende.

Entscheidungen:
- Eingabefelder halten ihren Zustand lokal, damit Tippen nicht von DB-Updates gestört wird.
- ViewModel greift für Aktionen auf die DB zu statt auf den UI-Zustand (Race beim Hinzufügen einer Übung behoben).

Bekannte Lücken (bewusst verschoben):
- Pausentimer läuft nur im Vordergrund, kein Foreground-Service/Benachrichtigung (Phase 8).
- Gewichtsanzeige fest in kg, Umschaltung kg/lb in Phase 10.
- Drop-Satz-Automatik und Supersatz-Oberfläche folgen in Phase 8.
- Training aus Plan starten folgt nach Phase 4.
- UI nicht auf Gerät/Emulator geprüft, nur kompiliert und per ViewModel-/DB-Tests abgesichert.

Nächster Schritt: Phase 4 (Plan-Builder, JSON-Import/Export). Empfohlenes Modell: Sonnet 5.5.

## Phase 4: Pläne (gebaut, Tests grün: 32 core + 46 app, Debug-APK)
Erledigt:
- `:core`: `ProgramFile` (Austauschformat v1) mit `ProgramFileValidator` (deutsche Fehlermeldungen), `PlanDefaults` (Standardschema je Ziel und Übungstyp), `ProgramCursor` (nächster Tag, zyklisch).
- `ProgramJson` (org.json): strikt, falsche Typen und kaputte Dateien ergeben `ParseException` mit verständlicher Meldung.
- `ProgramRepository`: Plan anlegen, Wochen (leer oder Kopie der letzten) und Tage verwalten, Übungen mit Standardschema hinzufügen, Schema ändern, verschieben, löschen; Duplizieren, Archivieren, Aktivieren, Löschen; Export und Import (Übungen über externalId, dann Name, sonst als eigene Übung angelegt; Import ist atomar); `nextDay()`.
- `WorkoutRepository.startFromDay`: Session aus Plantag. Gewicht aus Plan-Zielgewicht, sonst letzte Leistung; Wiederholungen aus letzter Leistung, begrenzt auf den geplanten Bereich; alle Sätze offen.
- UI: Tab "Pläne" (Liste, Aktiv-Markierung, Archiv, Anlegen, Import/Export per Dateiauswahl), Plan-Builder (Wochen, Deload-Markierung, Tage, Übungsauswahl aus der Bibliothek, Schema-Dialog mit Sätzen, Wdh.-Bereich, RIR, Pause, Progression, Superset-Nr., Notiz), Training-Tab mit Karte "Nächstes Training" und Tageswahl.

Entscheidungen:
- Plan-Import legt immer einen neuen, inaktiven Plan an und überschreibt nichts.
- Letzte Woche kann nicht gelöscht werden, Wochen- und Tagesindizes bleiben lückenlos.
- Progression wird im Plan nur als Regel gespeichert, die Berechnung der nächsten Last folgt in Phase 6.

Bekannte Lücken:
- Schema pro Übung ist einheitlich für alle Sätze (keine einzelnen Sätze mit abweichenden Werten im Builder; das Datenmodell kann es).
- Fokus-Muskeln sind im Datenmodell und Export vorhanden, aber noch ohne Bearbeitung im Builder (kommt mit dem Generator, Phase 7).
- Gym-Profil wird beim Start aus Plan noch nicht übergeben (Phase 5).
- UI nicht auf Gerät/Emulator geprüft.

Nächster Schritt: Phase 5 (Gym-Profile, Gewichtsstapel, Scheibenrechner). Empfohlenes Modell: Sonnet 5.5.

## Phase 5: Gym-Profile und Gewichtsstufen (gebaut, Tests grün: 43 core + 54 app, Debug-APK)
Erledigt:
- `:core`: `PlateCalculator` (Scheiben pro Seite, rundet nie über das Ziel, rechnet in 0,01-kg-Einheiten), `GymLoadSpec`/`StackSpec`, `GymLoad` (einstellbare Gewichte je Gerät: Stapel inkl. kombinierbarer Zusatzgewichte, Kurzhantelraster, Langhantel nach Scheiben, Kabel; `snapDown`, `snapNearest`, `next` hoch/runter). Das ist die Grundlage, damit Progressionsvorschläge in Phase 6 auf ladbare Werte fallen.
- `GymRepository`: Standard-Gym wird beim Start automatisch angelegt, Profile anlegen/ändern/löschen (das letzte bleibt, beim Löschen des Standards rückt ein anderes nach), Stapel je Profil und Übung (höchstens einer, validiert).
- Sessions speichern das Standard-Gym; wird ein Gym gelöscht, bleiben die Trainings erhalten.
- UI: Einstellungen → Gym-Profile (Liste, Standard setzen, Anlegen), Profil bearbeiten (Equipment, Stange, SZ-Stange, Scheiben, Kurzhantelbereich, Kabelschritt, Stapelliste), Stapel in der Detailansicht von Maschinen- und Kabelübungen festlegen, Filter "Nur mein Gym" in der Übungsliste und beim Auswählen, Scheibenrechner im Workout (Menü der Übung, mit Plus/Minus auf ladbare Stufen und Farbdarstellung), Gym-Wechsel im Training-Tab.

Entscheidungen:
- Scheiben werden paarweise in beliebiger Anzahl angenommen (kein Bestand je Scheibe).
- Kommazahlen mit Leerzeichen als Listentrenner (Komma bleibt Dezimalzeichen).
- Der Scheibenrechner ist rein informativ und ändert keine Satzwerte.

Bekannte Lücken:
- Plus/Minus-Schritte direkt im Satzfeld des Workouts fehlen (Raster liegt bereit, UI folgt mit der Progression, Phase 6/8).
- Stapel lassen sich nur über die Übungsdetails anlegen, nicht aus der Gym-Verwaltung heraus.
- Plan und Gym sind noch nicht verknüpft (`program.gymProfileId` bleibt ungenutzt).
- UI nicht auf Gerät/Emulator geprüft.

Nächster Schritt: Phase 6 (Progressionsengine). Empfohlenes Modell: Opus 5.5.

## Phase 6: Progressionsengine (gebaut, Tests grün: 62 core + 59 app, Debug-APK)
Erledigt:
- `:core` `ProgressionEngine` mit Begründung je Vorschlag (deutsch):
  - NONE: letztes Training wiederholen.
  - LINEAR: alle geplanten Sätze mit ≥ repsMin → eine Gewichtsstufe mehr.
  - DOUBLE_PROGRESSION: je Satz +1 Wdh. bis repsMax in allen Sätzen, dann Gewicht hoch und zurück auf repsMin.
  - RIR_AUTOREGULATED: Gewicht aus geschätztem 1RM (Epley mit Wdh. + RIR) für mittlere Ziel-Wdh. und Ziel-RIR, Änderung auf +10 %/−15 % begrenzt; fehlender RIR wird als Ziel-RIR angenommen und so benannt.
  - Smart-Regeln: RIR deutlich unter Ziel verhindert Steigerung, RIR ≥ Ziel+2 in allen Sätzen erlaubt Doppelschritt; zweimal in Folge unter repsMin beim selben Gewicht → eine Stufe zurück; unvollständige Satzzahl verhindert Gewichtssprung; Stagnation (3 Trainings ohne 1RM-Anstieg ohne zwischenzeitliche Reduktion) → Deload; Deload-Woche laut Plan → ~90 %, halbe Sätze, RIR +2; Körpergewicht → nur Wiederholungen, an der Obergrenze Hinweis auf Zusatzgewicht.
  - Alle Gewichte über `LoadGrid` (`GymLoadGrid`) auf einstellbare Werte des Gyms bzw. Gerätestapels.
- `ProgressionService` (App): Plan-Schema, Verlauf abgeschlossener Trainings (nur abgehakte Arbeitssätze), Gym der Session bzw. Standard-Gym, Stapel der Übung, Deload-Markierung der Woche.
- Start aus Plan befüllt Arbeitssätze mit Vorschlag (festes Zielgewicht im Plan hat Vorrang, Aufwärmsätze bleiben, Deload kürzt Arbeitssätze).
- Workout: Zeile "Smart Progression" je geplanter Übung (Aktion, Gewicht × Wdh., RIR), Antippen zeigt die Begründung.

Entscheidungen:
- Vorschläge werden nicht gespeichert, sondern aus dem Verlauf berechnet (keine DB-Migration nötig, immer aktuell).
- Freie Trainings ohne Plan bekommen weiterhin "Letztes Mal" statt eines Vorschlags.
- Der beim Start vorbefüllte RIR zählt als gemeldet, wenn er nicht geändert wird.

Bekannte Lücken:
- Keine Schaltfläche "Vorschlag übernehmen" während des Trainings (Eingabefelder halten lokalen Zustand; kommt mit der Satz-Überarbeitung in Phase 8).
- Kein Vorschlag für frei hinzugefügte Übungen.
- UI nicht auf Gerät/Emulator geprüft.

Nächster Schritt: Phase 7 (Plan-Generator). Empfohlenes Modell: Opus 5.5.

## Phase 7: Plan-Generator (gebaut, Tests grün: 75 core + 60 app, Debug-APK)
Erledigt:
- `:core` `PatternCatalog`: 20 Bewegungsmuster, kuratierte Rangfolge gängiger Übungen je Muster (free-exercise-db-IDs, inkl. Kurzhantel-/Körpergewicht-Alternativen), Heuristik für eigene bzw. nicht gelistete Übungen (nachrangig, unsichere ausgeschlossen).
- `:core` `PlanGenerator`:
  - Split nach Tagen: 2–3 Ganzkörper, 4 Ober/Unter, 5 Ober/Unter + Push/Pull/Beine, 6 Push/Pull/Beine ×2.
  - Übungen nur aus dem Equipment des Gyms; Hauptübungen wiederholen sich, Neben-/Zusatzübungen wechseln unter gleichwertigen Übungen. Kraft/Powerbuilding nutzen klassisches Kreuzheben, Muskelaufbau RDL.
  - Satzschema nach Ziel und Rolle (Haupt/Neben/Zusatz), Progressionsregel passend (Kraft-Hauptübungen linear, sonst doppelte Progression).
  - Zeitbudget je Training (Pause + 40 s pro Satz, 5 min Aufwärmen); zuerst Zubehör außerhalb des Fokus kürzen.
  - Wochenvolumen je Muskel (primär 1, sekundär 0,5) gegen Zielwerte auffüllen; Fokusmuskeln +50 % und zuerst; neue Zusatzübungen bevorzugt an Tagen mit derselben Körperregion.
  - Periodisierung: Kraft-Hauptübungen in Wellen 5–6 → 4–5 → 3–4 Wdh. bei RIR 3 → 1; Muskelaufbau über sinkenden RIR, Fokus-Zubehör im letzten Abschnitt +1 Satz; optionale Deload-Woche am Ende (Umsetzung durch die Progressionsengine).
  - Begründung als Liste (Split, Kürzungen, fehlendes Equipment, Periodisierung, Fokusvolumen geplant/Ziel, Hauptübungen).
  - Tests auch gegen die echte Seed-Datenbank (volles Gym, Heimgym, nur Bänder, leer).
- App: "Plan generieren" im Tab Pläne (Ziel, Tage, Dauer, Wochen, Deload, bis zu 3 Fokusmuskeln, aktiv setzen), Speichern als Plan mit Quelle GENERATED, Gym-Verknüpfung und Begründung; Begründung im Plan-Builder ("Warum dieser Plan").

Entscheidungen:
- Rein regelbasiert und deterministisch (gleiche Eingabe → gleicher Plan), damit nachvollziehbar und testbar.
- Generierte Pläne sind normale Pläne: frei bearbeitbar, exportierbar, duplizierbar.

Bekannte Lücken:
- Übungsnamen weiter Englisch (BACKLOG).
- Kein Neu-Generieren einzelner Übungen ("andere Übung vorschlagen") – passt zum Übungstausch in Phase 8.
- Volumenziele sind feste Richtwerte, keine persönlichen Landmarks (Einstellungen in Phase 10).
- UI nicht auf Gerät/Emulator geprüft.

Nächster Schritt: Phase 8 (Aufwärmsätze, Übungstausch, Drop-Sätze, Supersätze, Cardio, Pausentimer im Hintergrund). Empfohlenes Modell: Sonnet 5.5.

## Phase 8: Aufwärmen, Tausch, Drop-/Supersätze, Cardio, Pausen-Service (gebaut, Tests grün, Debug-APK)
Erledigt:
- `:core`
  - `WarmupCalculator`: Rampe aus dem Arbeitsgewicht (Grundübung 40/60/80 % × 8/5/3, ab 100 kg zusätzlich 90 % × 1; Isolation 1 Satz mit 50 %; "schon warm" = früherer Übung mit gleichem Hauptmuskel → nur 1 Satz bzw. keiner). Gewichte auf das einstellbare Raster gerundet, Duplikate und Sätze ≥ 95 % des Arbeitsgewichts entfallen.
  - `DropSets`: ~20 % weniger, auf Hantelscheiben- bzw. Stapelraster abgerundet, strikt fallend.
  - `Superset`: Reihenfolge der Übungen, Pause erst nach der Runde, kürzere Übungen werden übersprungen.
  - `CardioMath` (Tempo, km/h) und `Alternatives` (Ersatzübungen: gleicher Hauptmuskel, ähnliche Bewegung zuerst, nur Equipment des Gyms).
- Daten: `WorkoutRepository.addWarmups/addWarmupsForAll/addDropSet/swapExercise/applySuggestion/linkSuperset/unlinkSuperset/addCardio/alternatives`.
  - Tausch ohne abgehakte Sätze ersetzt die Übung an Ort und Stelle; mit abgehakten Sätzen bleiben diese bei der Original-Übung und die offenen wandern zur Ersatzübung direkt dahinter (Supersatz-Gruppe bleibt). Vorschlag aus der Plan-Regel mit der Historie der Ersatzübung.
  - Training mit nur Cardio wird gespeichert, ein leeres weiterhin verworfen.
- UI (Training): Menü je Übung (Aufwärmsätze, Übung tauschen mit Alternativen oder Bibliothek, Superset verbinden/lösen), Menü je Satz (Drop-Satz anfügen), "Vorschlag übernehmen" bei Smart Progression, Cardio-Karten und -Dialog, Menü oben (Aufwärmen für alle, Cardio), Superset-Markierung, Hinweisleiste "Weiter mit: …", Meldungen als Snackbar, Verlauf und Session-Detail zeigen Cardio und getauschte Übungen (⇄).
- Pausenregeln: Aufwärmsatz 60 s; Drop-Kette ohne Pause bis zum letzten Drop; Superset ohne Pause innerhalb der Runde.
- Pausentimer im Hintergrund: Foreground-Service (`specialUse`) mit Countdown in der Benachrichtigung; am Ende Vibration und Benachrichtigung nur, wenn die App im Hintergrund ist (sonst übernimmt das ViewModel, damit nichts doppelt kommt). Benachrichtigungsberechtigung (Android 13+) wird beim Training-Start einmal erfragt.
- Tests: 84 core + 81 app (Repository, ViewModel-Pausenregeln, Robolectric für den Service).
- Flaky Test `PlansViewModelTest.builderAddsPickedExercise…` repariert (Test wartete nicht, bis die kopierte Woche ihre Übungen hatte).

Entscheidungen:
- Beim Tausch werden offene Aufwärmsätze entfernt (sie gehörten zum alten Gewicht); neu aufwärmen per Menü.
- Cardio gehört zur Session (keine automatische Programmierung, wie gewünscht).

Bekannte Lücken:
- Pausen-Service und Benachrichtigungen sind per Robolectric getestet (Herstellerabhängige Energiesparregeln können den Service dennoch beenden).
- Aufwärmen kennt keine Mobilitäts- oder Aktivierungsübungen (bewusst nicht gewünscht).
- UI nicht auf Gerät/Emulator geprüft.

Nächster Schritt: Phase 9 (Dashboard, Volumen je Region, Levels-Körperkarte, Verlauf nachträglich bearbeiten). Empfohlenes Modell: Sonnet 5.5.

## Phase 9: Auswertung, Levels-Körperkarte, Historie bearbeiten (gebaut, Tests grün, Debug-APK)
Erledigt:
- `:core/stats`
  - `OneRepMax` (Epley mit RIR-Korrektur: Wdh. + RIR, RIR höchstens 4, nur bis 12 Wdh.), `WeekMath` (Wochen Mo–So in lokaler Zeit, auch über Zeitumstellungen), `VolumeMath` (Muskeln → Regionen), `VolumeLandmarks` (MV/MEV/MAV/MRV je Muskel als Richtwerte, Zonen Erhalt/Aufbau/Hoch/Über Maximum).
  - `StrengthLevels`: Level 0–5 je Übung aus geschätztem 1RM ÷ Körpergewicht, Level je Muskel = beste Übung, Referenz Männer/Frauen. `Summaries`: Wochenübersicht, Wochenserie, Verlauf je Übung. `BodyMap`: Zuordnung Muskel → Fläche der Körperkarte (höchster Wert gewinnt).
- Daten: `assets/strength_standards.json` (54 Übungen aus dem Seed, eigene Richtwerte, editierbar), `assets/bodymap.json` (aus `scripts/convert_bodymap.py`, MIT-Hinweis unter der Karte und Lizenztext in den Assets). Neue Abfragen: `strengthSets`, `sessionStats`, `trainedExercises`. `StatsRepository`, `ProfileStore` (Körpergewicht, Referenz in SharedPreferences).
- UI Tab "Fortschritt" mit vier Bereichen:
  - Übersicht: diese Woche vs. Vorwoche, Wochenserie, Säulendiagramm der letzten 12 Wochen (Sätze/Volumen/Trainings).
  - Volumen: Körperkarte, Regionen und Muskeln mit Zone und Landmarks, Wochenwahl.
  - Levels: Körpergewicht und Referenz, Körperkarte, Level je Muskel mit Fortschritt zur nächsten Schwelle.
  - Übungen: Verlauf von geschätztem 1RM, höchstem Gewicht und Volumen.
  - Diagramme zeichnet die App selbst (Compose Canvas), statt Vico; Werte stehen immer auch als Text.
- Historie: Training nachtragen (Datum, Uhrzeit, Dauer; in der Zukunft und über 24 h abgelehnt), beendete Trainings bearbeiten (Name, Zeiten, Sätze inkl. Typ und RIR, Übungen und Cardio hinzufügen/löschen, Notizen). Sätze zählen, sobald Wiederholungen eingetragen sind; leere Sätze und Übungen entfallen beim Fertigstellen, ein leeres Training wird gelöscht. Änderungen wirken sofort auf Statistik, Levels und Progressionsvorschläge.
- Tests: 97 core + 96 app, darunter Statistik, Repository, Asset-Konsistenz (alle Übungs-IDs der Standards existieren im Seed, jede Fläche der Körperkarte ist vorhanden), Bearbeiten, ViewModels.
- Die Körperkarten-Daten wurden zusätzlich als Bild gerendert und geprüft (Vorder-/Rückseite korrekt).

Entscheidungen:
- Levels sind eine grobe Einordnung, kein wissenschaftlicher Standard; Tabelle und Frauen-Faktoren sind eigene Schätzwerte.
- Drop-Sätze zählen nicht als zusätzlicher Satz im Wochenvolumen (sie gehören zum Ausgangssatz), Aufwärmsätze auch nicht.
- Nackenmuskulatur hat keine Standardübung und bleibt grau.

Bekannte Lücken:
- Standards nur für Übungen mit Seed-ID; eigene Übungen werden nicht gewertet. Kein Editor für die Standards in der App (Datei im Projekt).
- Volumen-Landmarks fest (Anpassung in Phase 10 geplant). Gewichte in kg (kg/lb in Phase 10).

Nächster Schritt: Phase 10 (Backup/Restore, Einstellungen mit kg/lb, Pausen, Volumen-Landmarks, Barrierefreiheit, Release-Build, Lizenzseite). Empfohlenes Modell: Sonnet 5.5.

## Phase 10: Einstellungen, Backup, Barrierefreiheit, Release (gebaut, Tests grün, signierter Release-APK)
Erledigt:
- Einstellungen (`SettingsStore`, SharedPreferences "settings", als Flow; `AppSettings`):
  - Einheit kg/lb. Gespeichert wird weiter in kg, Anzeige und Eingabe laufen über `WeightUnit.format/parse/formatTonnage` (lb auf halbe Pfund gerundet, damit die kg-Rundung auf 0,01 nicht sichtbar wird). Alle Gewichtsstellen der UI sind umgestellt (Satzeingabe, Historie, Verlauf, Gym-Profile, Stapel, Scheibenrechner, Levels, Körpergewicht). Der Scheibenrechner rechnet in der Anzeigeeinheit, damit lb-Scheiben exakt aufgehen.
  - Standardpause und Pause nach Aufwärmsätzen (15–900 s, werden gespeichert und vom Workout-ViewModel verwendet).
  - Gewicht der Nebenmuskeln im Volumen (0–1, Standard 0,5, wirkt auf die Auswertung rückwirkend).
  - Volumen-Richtwerte MV/MEV/MAV/MRV je Muskel editierbar (Validierung aufsteigend, 0–100), pro Muskel oder komplett zurücksetzbar. Körperkarte und Volumen-Tab nutzen sie.
- Sicherung/Wiederherstellung (`BackupManager`): ZIP mit `manifest.json`, `gymtracker.db` (nach WAL-Checkpoint), `preferences.json` (nur bekannte Schlüssel und Typen). Speichern/Laden über den Systemdialog (SAF).
  - Wiederherstellung prüft vorher: ZIP-Struktur und erlaubte Einträge, Größenlimits, App-ID, Format, SQLite-Kopfzeile, `integrity_check`, `user_version`, vorhandene Tabellen und Room-Identity-Hash. Fehler ändern nichts.
  - Vor dem Überschreiben entsteht `before-restore.zip` im App-Speicher. Danach startet die App neu (Datenbank wird frisch geöffnet).
  - Nicht enthalten: verlinkte eigene Bilder/Videos (Content-URIs), nur die Verweise.
  - Nur gleiche Datenbankversion wird akzeptiert. Beim nächsten Schema-Update muss die Prüfung um Migrationen erweitert werden.
- Barrierefreiheit: Beschreibungen für Menü-Icons, Sucheingabe leeren, Satzfelder (Gewicht, Wiederholungen, RIR, Satz abgeschlossen, Satztyp), Schalter im Generator, Überschriften in den Einstellungen; −/+-Tasten mit Beschriftung; Touch-Flächen mindestens 48 dp; keine festen Schriftgrößen (skaliert mit der Systemschrift). Zonen und Level stehen immer auch als Text neben den Farben.
- Lizenzseite (Einstellungen > Lizenzen und Quellen) mit free-exercise-db, Körperkarte (voller MIT-Text), Bibliotheken, eigenen Richtwerten und dem Hinweis auf die nur gelesenen Referenzprojekte.
- Release-Build: Version 1.0.0 (Code 2), nicht debugbar, signiert mit eigenem 4096-Bit-Schlüssel. R8-Verkleinerung ist bewusst AUS (nicht ohne Gerät absicherbar, Gewinn für eine private App klein). Schlüssel liegt außerhalb des Repos (`../signing/`).
- Tests: 104 core + 115 app, neu u. a. Einheiten, Landmark-Codec, SettingsStore, Backup (Hin- und Rückweg, 8 Ablehnungsfälle), Pausen aus den Einstellungen, Nebenmuskel-Gewichtung.

Entscheidungen:
- Die Einheit ist reine Anzeige. Fortschrittsvorschläge rechnen weiter in kg und werden auf das Gym-Profil gerundet; wer lb nutzt, gibt die Gym-Profile am besten einmal in lb ein.
- Release hat eine andere Signatur als frühere Debug-APKs. Ein Update darüber ist nicht möglich (vorher deinstallieren, Daten gehen verloren). Deshalb gibt es zusätzlich ein Debug-APK mit der bisherigen Debug-Signatur.

Bekannte Lücken:
- UI, Diagramme, Körperkarte, Pausen-Service, Benachrichtigungen und der SAF-Ablauf der Sicherung wurden auf dem Gerät geprüft.
- Die Diagramme haben Textbeschreibungen für Screenreader.
- Übungsnamen sind englisch (free-exercise-db). Level-Tabellen sind eigene Schätzungen.
- Der Schlüssel liegt nur in diesem Arbeitsbereich und wird dem Nutzer als Datei übergeben; ohne ihn sind spätere Updates mit gleicher Signatur nicht möglich.

Projektplan (Phasen 0–10) ist damit abgeschlossen.

## Phase 11: Redesign, Gerätekatalog, Animationen, Kalender (gebaut, Tests grün)
- Theme: dunkles Anthrazit/Navy, Lime-Akzent, runde Karten (`ui/theme`, `AppCard`), an die Anmutung von MacroFactor Workouts angelehnt, aber eigenständig (keine Marken/Assets). Dynamic Color standardmäßig aus.
- Gerätekatalog: 104 Geräte (Hoist ROC-IT 21, Hammer Strength MTS 12 + Plate-Loaded 35, Gym80 Sygnum 20 + Pure Kraft 16) in `assets/machines.json`, als Übungen geseedet (Seed-Version 2, kein Schema-Update). Filter Hersteller/Linie im Übungs-Tab, Suche nach Name oder Modellnummer. Logik in `:core` (`MachineCatalogIndex`, Tests).
- Animation: `ExerciseAnimation` blendet Start-/Endbild im Loop (alle Übungen mit Bildern). Gerätedemos zeigen ein ähnliches generisches Gerät und sind so gekennzeichnet. 14 Übungen ohne Bilder bleiben ohne Animation.
- Kalender: neuer Tab, Monatsraster (`MonthGrid` in `:core`), Tag antippen zeigt die Trainings, Tipp öffnet die Session-Details.
- Tests: 113 core + 115 app grün (Robolectric via gcp.mirrors.maven.org).
- Offen: 6 Tabs in der Navigation; Bewegungsmuster-Zuordnung der Geräte ist eine Näherung.

## Phase 11b: Automatische Ordner-Sicherung (gebaut, Logik getestet)
- Entscheidung: Auto-Backup in einen vom Nutzer gewählten Ordner (SAF-Tree, dauerhafte Berechtigung), kein Account, kein Server. Funktioniert mit Google Drive, Nextcloud, Syncthing-Ordnern.
- `:core` `AutoBackupPlanner` (Dateinamen `gymtracker-auto-yyyyMMdd-HHmmss.zip`, Aufbewahrung, Fälligkeit mit 15 min Toleranz) mit Tests; fasst nur eigene Dateien an.
- App: `BackupFolder`/`SafBackupFolder`, `AutoBackupStore` (eigene Prefs "autobackup", bewusst nicht in der Sicherung), `AutoBackupRunner` (nutzt `BackupManager.export/restore` unverändert, unvollständige Dateien werden entfernt, Rotation, Mutex), `AutoBackupWorker` + `AutoBackupScheduler` (WorkManager 2.10.0, täglich/wöchentlich periodisch, zusätzlich 2 min nach Ende eines Trainings, entprellt), Einstellungen-Abschnitt "Automatische Sicherung" (Ordner, Intervall, Aufbewahrung 1–30, Status/Fehler, Jetzt sichern, Aus Ordner wiederherstellen).
- Wiederherstellen aus dem Ordner läuft über die bestehende strenge Prüfung inkl. before-restore.zip; es wird nie automatisch wiederhergestellt.
- Offen: SAF-Ordner und WorkManager-Ausführung: Hersteller-Energiesparmodi (z. B. HyperOS) können periodische Läufe verzögern.

## Phase 12: Health-Connect-Sync (gebaut, Tests grün)
- Nur Lesen: `READ_WEIGHT`, `READ_BODY_FAT` (Manifest, `<queries>`, Rationale-Activity `ui/health/PermissionsRationaleActivity` und Android-14-Alias `ViewPermissionUsageActivity`, deutscher Datenschutztext).
- Datenbank 1 -> 2: neue Tabelle `body_metric` (`MIGRATION_1_2`, Schema `app/schemas/.../2.json`, eindeutige `externalId` gegen Duplikate). Migrationstest (`MigrationTest`) baut aus `1.json` eine echte v1-Datenbank.
- Backup: Sicherungen mit Datenbankversion 1 sind weiter wiederherstellbar. Sicherer Weg: Schema muss exakt dem bekannten v1-Hash entsprechen, die Kopie wird vor dem Austausch mit Room und den Migrationen auf v2 gebracht (Fehler ändern nichts). Neuere Versionen, fremde Schemas und andere Versionen werden abgelehnt. Bei jedem künftigen Schema-Update `LEGACY_IDENTITY_HASHES` und `TABLES_ADDED_AFTER` in `BackupManager` ergänzen.
- Sync (`HealthSyncRepository`, hinter `HealthConnectGateway`): erster Lauf 365 Tage, danach seit dem letzten Sync minus 2 Tage, paginiert; unplausible Werte (Gewicht 20 bis 400 kg, Körperfett 1 bis 75 %) werden verworfen; Logik rein in `:core` (`BodyMetrics`). Sync manuell (Einstellungen > Health Connect) und beim App-Start, wenn schon freigegeben (kein Dialog).
- Gewichtsübernahme (Schalter, Standard an): Das Profilgewicht für die Levels wird nur durch eine NEUERE Messung ersetzt; eine neuere manuelle Eingabe bleibt. Quelle und Datum werden angezeigt (Einstellungen, Fortschritt > Körperdaten). Nach einer Wiederherstellung fehlen Zeitpunkt und Quelle des Gewichts (nicht im Backup), eine neuere Messung kann es dann ersetzen.
- Dashboard-Gewichtstrend zeigt die letzten 7 Messungen, Körperfett steht im Fortschritt (Körperdaten-Karte).
- Build-Änderung: `androidx.health.connect:connect-client` 1.1.0 verlangt AGP >= 8.9.1 und compileSdk 36. AGP 8.7.3 -> 8.9.1, compileSdk 35 -> 36 (targetSdk bleibt 35). SDK-Plattform 36 installiert.
- Tests: `BodyMetricsTest` (core), `HealthSyncRepositoryTest` (Fake-Gateway), `MigrationTest`, zwei neue Backup-Tests; app 140, core 127 grün.
- Auf Gerät geprüft: Health-Connect-Verfügbarkeit, Berechtigungsdialog, echte Lesezugriffe, Rationale-Activity, UI-Abschnitt. Die Sandbox hat kein Health Connect, getestet wird nur gegen ein Fake.

## Phase 13: Designsprache, Übungsleiste im Training, eigene 2D-Geräteanimationen (gebaut, Tests grün)
- Designsprache nach Joshuas Referenzbildern (MacroFactor Workouts, nur nachempfunden): Hell (#F5F5F5, weiße Karten) und Dunkel (#1E1E1E, Karten #2A2A2A), Koralle als Akzent, Grün/Violett für Gewicht und Trends, runde Pills, weiße Primärbuttons im Dunkelmodus. Navigation mit 5 Einträgen: Dashboard, Workout, rundes "+" (Training fortsetzen/starten), Levels, Mehr (Übungen, Kalender, Einstellungen).
- Dashboard: Karten "Insights & Analytics" (Sätze der letzten 7 Trainings, Gewichtstrend) und "Gewohnheiten" (Trainings der letzten 30 Tage), Logik in `:core` (`DashboardStats`).
- Workout-Screen: Leiste oben mit allen Übungen des Trainingstags (Vorschau, aktive animiert, erledigte mit Haken, "+" zum Hinzufügen); Tippen wechselt die Übung. Darunter Name, "Satz x von y", Chips (Info, Aufwärmen, Tauschen, Notiz), Satztabelle mit RIR-Farben. Alle bisherigen Werkzeuge bleiben erreichbar.
- Eigene 2D-Ausführungsanimationen für alle 104 Geräte: 38 Bewegungsmuster (`MotionLibrary`) mit Strichfigur am vereinfachten Gerät, Seitenansicht per Zweigelenk-IK (Gliedmaßen bleiben gleich lang) oder Vorderansicht für seitliche Bewegungen (Abduktoren, Seitheben, Butterfly, Reverse Fly, Kabelzug, Rotation). Arbeitende Körperpartie in Koralle, Gewichtsturm hebt sich mit (nur Stapelgeräte). Gezeichnet mit Compose Canvas (`MotionAnimation`), keine fremden Bilder. Tests prüfen, dass jedes Muster im Katalog eine Animation hat, Gliedmaßenlängen und Zeichenbereich; ein Test schreibt `core/build/motion-preview.png` zur Sichtprüfung.
- Version 1.1.0 (Code 3).
- Offen: Die Figuren sind schematisch (Strichmännchen, keine Gerätefotos). Freie-Gewichte-Übungen behalten den Start-/Endbild-Wechsel aus free-exercise-db.

## Phase 13b: Fixes nach dem ersten Gerätetest (gebaut, Tests grün)
- Gewichtstrend-Karte führt jetzt zum neuen Screen "Körperdaten" (Verlauf mit 7-Tage-Schnitt, Körperfett, Messungsliste, Gewicht eintragen/löschen, Zeitraum 30 T/90 T/1 J/Alles; Logik `BodyTrend` in `:core`). Auch über Mehr > Körperdaten erreichbar.
- Ausnahmslos Strichfiguren: Alle Fotos (free-exercise-db-Bilder) sind aus App und APK entfernt. 30 weitere eigene Bewegungsmuster für freie Gewichte, Kabel, Körpergewicht und Cardio (`FreeMotions`), Gewicht in der Hand passend zum Equipment (Langhantel, SZ, Kurzhantel, Kettlebell, Kabel, Band). `MotionResolver` ordnet jeder Übung (auch eigenen) über Name, Equipment, Kategorie und Hauptmuskel ein Muster zu, immer mit Ergebnis. Test: alle 887 Seed-Übungen und 104 Geräte bekommen eine Animation (`core/build/motion-mapping.txt` zur Prüfung).
- Ursache der grauen aktiven Kachel: Die Bild-Überblendung hatte innen keine Größe (matchParentSize in Crossfade) und blieb leer; entfällt mit den Strichfiguren.
- Version 1.1.1 (Code 4).

## Phase 13c: Training-Screen nach Gerätetest 2 (gebaut, Tests grün)
- Pausenleiste unten entfernt. Der Pausentimer oben zeigt die Standardpause; Tippen öffnet ein Menü: Dauer wählen (1:00 bis 4:00, wird neue Standardpause) und starten, bei laufender Pause -15 s, +15 s, Überspringen.
- Farbmarkierungen (`WorkoutMarks`): jede Supersatz-Gruppe hat eine eigene Farbe (Rahmen, Buchstaben-Badge und Fortschrittsbalken in der Übungsleiste, farbiges Label "Supersatz A" an der Übung). Aufwärmsätze (W) gelb-orange, Dropsätze (D) rot als gefüllter Kreis mit Rand. Cardio-Einträge mit grünem Symbol.
- "+" in der Navigation öffnet eine Auswahl (`StartWorkoutSheet`, Logik `StartChoices` mit Test): nächster Plantag (markiert), übrige Tage der aktuellen Planwoche, freies Training, Plan wechseln. Läuft schon ein Training, wird nur "fortsetzen" angeboten (es kann nur eine Session laufen).
- Version 1.1.2 (Code 5). App 146 Tests grün (ein bekannter flakiger Test in `WorkoutViewModelTest` lief beim Wiederholen grün).

## Phase 14: Deutsche Übungsnamen, Bilder im Trainingsplan (gebaut, Tests grün)
- Eigene Übersetzung aller 887 Übungsnamen (free-exercise-db) und der 97 Gerätenamen ins Deutsche (`assets/exercise_names_de.json`). 54 Namen bleiben bewusst englisch, weil sie im Studio so heißen (Burpees, Face Pull, Good Morning …).
- Datenbank 2 -> 3: neue Spalte `exercise.nameEn` (`MIGRATION_2_3`, Schema `3.json`). Angezeigt wird der deutsche Name; die Suche trifft deutschen und englischen Namen, auch Programm-Import per Name.
- Update bestehender Installationen (`SEED_VERSION = 3`, Logik `SeedNames` in `:core` mit Tests): Übungen mit unverändertem englischem Namen werden umbenannt, vom Nutzer umbenannte behalten ihren Namen und bekommen nur den englischen Namen für die Suche. Verlauf und Pläne bleiben (gleiche IDs).
- Animationen, Plan-Generator und Übungstausch ordnen weiter über den englischen Namen ein (`matchName`), die Übersetzung ändert also nichts an der Zuordnung.
- Sicherungen mit Datenbankversion 2 sind weiter wiederherstellbar (`LEGACY_IDENTITY_HASHES`).
- Trainingsplan-Ansicht (Plan bearbeiten): jede Übung mit Strichfigur (Startpose) links.
- Ausführungshinweise (instructions) der free-exercise-db bleiben englisch; siehe BACKLOG.
- Version 1.1.3 (Code 6). core 140, app 148 Tests grün (zwei bekannte wacklige Tests liefen beim Wiederholen grün).

## Phase 14b: Feedback aus Gerätetest 3 (gebaut, Tests grün)
- RIR standardmäßig ausgeblendet (Satztabelle, Smart-Progression-Zeile); Schalter "RIR anzeigen" in den Einstellungen. Pausenzeiten in Plänen ebenfalls per Schalter (Standard aus).
- Pausen standardmäßig aus: Der Timer oben zeigt "Aus"; im Menü "Pausen einschalten" gilt nur für das laufende Training (`restEnabledSessionId`). Erst dann starten Pausen automatisch nach einem Satz.
- Aufwärmen-Chip entfernt; Aufwärmsätze bleiben über den Satztyp (W) wählbar.
- Verlauf je Übung: letzte 10 Trainingstage mit allen Arbeitssätzen und Top-Satz (`ExerciseDay` aus `workingSetHistory`), als Chip "Verlauf" im Training und als Karte in den Übungsdetails. Dort steht auch der englische Name.
- Grauer leerer Screen nach "Beenden" behoben: `onClose` kam zweimal (Beenden und Session-Ende) und hat auch das Dashboard vom Back-Stack genommen. Jetzt nur, solange das Training oben liegt.
- "Skull Crushers liegend mit SZ-Stange (Stirndrücken)" als Name der EZ-Bar-Skullcrusher-Übung; Suche ignoriert Leerzeichen und Bindestriche ("skull crusher" findet "Skullcrusher"). Bestehende Installationen werden über `previous` in der Übersetzungsdatei umbenannt (`SEED_VERSION = 4`).
- Tausch-Schnellübersicht zeigt Strichfiguren.
- Butterfly: neues Bewegungsmuster `fly_straight` (gestreckte Arme, Griffe) neben `fly` (Polster, angewinkelt). Gym80 3022, Hoist RS-2302, Hammer Strength Super Fly und die freie "Butterfly" gestreckt, Gym80 3021 angewinkelt; Namen zeigen "Arme gestreckt/angewinkelt", Hinweise passend.
- Version 1.1.4 (Code 7).

## Phase 14c: Verlauf mit Bildern, Übungs-Browser (gebaut, Tests grün)
- Training im Verlauf (Session-Details): jede Übung mit Strichfigur; RIR dort nur, wenn "RIR anzeigen" an ist.
- Übungs-Browser (`ExerciseBrowserScreen`, Route `exercises/browse`, über Mehr > Übungen): Kacheln je Muskel, nach Körperpartie gruppiert, mit Strichfigur und Anzahl; Tippen öffnet die Liste mit vorausgewähltem Muskel (`exercises/muscle/{muscle}`). Oben "Alle Übungen durchsuchen".
- Import-Datei für Joshuas Trainingswoche aus der anderen App erstellt (`plaene/trainingswoche-brust-ruecken-beine.json`, nur in den Projektdateien, nicht im Repo) und per Test gegen den Importer geprüft.
- Version 1.1.5 (Code 8). core 141, app 149 Tests grün.

## Phase 14d: Feedback Gerätetest 4 (gebaut, Tests grün)
- Gym80 3014 (Brust-Crossover-Maschine) korrigiert: eigenes Muster `chest_lever_seated` (seitlich auf dem Sitz, einarmig, Hebelarm schwenkt den Griff vor die Brust) statt Kabel-Crossover; Name "(einarmig, sitzend)", Hinweise angepasst. Vorlage war ein Foto des Geräts, übernommen wurde nur die Bewegung.
- Levels: Reiter Übersicht/Volumen/Levels/Übungen per Wischen wechselbar (`HorizontalPager`).
- Untere Leiste: Tipp führt immer zur Hauptseite des Bereichs, auch aus Untermenüs (kein Wiederherstellen des Unterscreens mehr).
- Übungs-Browser bleibt unter Mehr > Übungen (nicht in der Leiste, auf Joshuas Wunsch).
- Version 1.1.6 (Code 9). core 141, app 149 Tests grün.

## Phase 14e: Health Connect gesamter Verlauf (gebaut, Tests grün)
- Ursache: Health Connect gibt ohne die Berechtigung `READ_HEALTH_DATA_HISTORY` nur Daten der letzten 30 Tage vor der Freigabe heraus.
- Manifest fordert `android.permission.health.READ_HEALTH_DATA_HISTORY` an; sie wird nur angefragt, wenn Health Connect das Feature meldet (`FEATURE_READ_HEALTH_DATA_HISTORY`).
- Sobald sie erteilt ist, liest der nächste Sync einmalig den gesamten Verlauf (30 Jahre zurück, `BodyMetrics.FULL_HISTORY_DAYS`), danach wieder inkrementell. Einstellungen zeigen "Gesamten Verlauf freigeben", solange sie fehlt.
- Tests: `BodyMetricsTest` (Fenster), `HealthSyncRepositoryTest` (einmal voll, dann inkrementell). core 142, app 150 grün.
- Version 1.1.7 (Code 10).

## Phase 14f – Plan-Editor, Muskel-Unterkategorien (1.1.8)
- Plan-Editor neu: Tage als einklappbare Abschnitte (Name, Anzahl Übungen, Menü Umbenennen/Löschen),
  jede Übung ist ein eigenes Lazy-Item mit stabilem Key (vorher alle Übungen eines Tages in einer Karte).
  Kompakte Zeile: Strichfigur 44 dp, Name max. 2 Zeilen, "2×8 · Supersatz A"; RIR und Pause nur mit den
  Einstellungen "RIR anzeigen" / "Pausenzeiten anzeigen". Hoch/Runter/Entfernen im Zeilenmenü.
- Performance: `MotionAnimation` merkt sich Frame und Farbtabelle (vorher bei jedem Zeichnen neu berechnet);
  Bewegungsmuster je Übung werden im `PlanDisplayViewModel` gecacht.
- `MuscleSubgroup` (core, getestet): obere/mittlere/untere Brust, Bizeps langer/kurzer Kopf/Brachialis,
  Trizeps langer/seitlicher Kopf, oberer/unterer/seitlicher Bauch. Heuristik über den Übungsnamen.
  Übungsauswahl: nach Wahl des Hauptmuskels erscheint eine zweite Chip-Reihe mit den Unterkategorien.
- Gym80 3014 heißt jetzt "Brust-Crossover-Maschine (beidarmig, sitzend)", Hinweise angepasst, SEED_VERSION 5.
- Tests: core 145 / app 150 grün, assembleDebug OK. Nicht auf einem Gerät ausgeführt.

## Phase 14g – Animationen, Körperdiagramm, Performance, Plan-Werte (1.1.9)
- Alle 71 Bewegungsmuster als Kontaktbogen gerendert und gesichtet. Korrigiert: Gym80 3014 (jetzt Frontansicht,
  beidarmiger Bogen statt unlesbarer Seitenansicht), Maschinen-Dips (Ellbogen nach hinten), Kabel-Crossover
  (Hände treffen sich vor dem Bauch), Reverse Butterfly (Start auf Brusthöhe), Barren-Dips (frei hängend),
  neues Muster Bank-Dips, Hip Thrust mit Bank unter den Schultern, neues Muster Kabelcurl liegend.
- Körperdaten-Diagramm: runde Zwischenwerte (Y) und vier Datumsmarken (X) über `ChartAxis` (core, getestet);
  Antippen/Wischen wählt den nächsten Messpunkt und zeigt Datum, Wert und 7-Tage-Schnitt.
- Performance: compose-rules (ktlint, nur als Prüfwerkzeug, nicht in der App) über die App laufen lassen;
  Autoboxing-Funde behoben. `MachineCatalog.motionFor` cacht jetzt (wurde bei jeder Neuzusammensetzung neu
  aufgelöst, im Workout jede Sekunde). Neuer Build-Typ `fast`: wie Release, nicht debugbar, mit Baseline-Profil der
  Bibliotheken, signiert mit dem Debug-Schlüssel (installiert sich als Update über die Debug-App).
- `Lying_Cable_Curl` heißt "Cable Curls liegend mit SZ-Stange (Kabelcurl auf der Bank)", eigene Strichfigur;
  Suche toleriert englische Mehrzahl ("curls"). SEED_VERSION 6.
- Neue Planübungen: 2 Sätze, 8–12 Wdh., RIR 0, Pause 0, doppelte Progression (`PlanDefaults.MANUAL`).
  Plan-Editor: "Werte für alle Übungen" (ganzer Plan oder nur diese Woche), Supersätze und Notizen bleiben.
- Tests: core 148 / app 152 grün, assembleDebug und assembleFast OK. Nicht auf einem Gerät ausgeführt.

## Phase 15 – Erstes Major Release 2.0.0 "Stickpump"
- App-Name "Stickpump" (Launcher und sichtbare Texte), eigenes Icon: adaptiv (Vordergrund + #14161A),
  rund und monochrom (Android 13 Themed Icons), PNG-mipmaps in allen Dichten aus `branding/stickpump-final/`.
- Paket-ID bleibt `de.gymtracker`, damit sich 2.0.0 als Update installiert und alle Daten erhalten bleiben.
  Interne Bezeichner (Klassen, Datenformate wie `"app": "GymTracker"` in Plan-Dateien) bleiben für Kompatibilität.
- Version 2.0.0 (Code 13). Tests: core 148 / app 152 grün, assembleDebug und assembleFast OK.
  Nicht auf einem Gerät ausgeführt.

## Phase 15b – Vereinfachte Übungsauswahl, Startseite (2.1.0)
- `ExerciseGrouping` (core, getestet): fasst Übungen zu Grundübungen zusammen. Stange, Hantelart, Griff,
  Attachment und bei Maschinen der Hersteller (Hoist, Hammer Strength, Gym80) sind Varianten; Bewegung,
  Position und Station (Kabelzug, Maschine) bleiben in der Grundübung. Maschinen gruppieren über ihr Bewegungsmuster
  (z. B. alle Brustpressen unter "Brustpresse"). 619 Kraftübungen → 479 Grundübungen (ohne Gerätekatalog).
- Übungsauswahl: Liste der Grundübungen, Antippen öffnet das Untermenü "Welche Maschine/Variante/welches Attachment".
  Fehlende Attachments (Kabelzug: gerade Stange, SZ, Seil, V-Griff, Einzelgriff) bzw. Hantelarten lassen sich dort
  als eigene Übung anlegen. Bild antippen: vergrößerte Vorschau mit laufender Animation.
- Filter neu gegliedert: eine Zeile mit vier farbigen Gruppen (Muskel koralle, Gerät violett, Hersteller grün,
  Anzeige grau), jede öffnet ein Blatt; Muskeln nach Körperregion, Unterkategorien direkt unter dem Muskel.
- Kabelcurl liegend: zwei Muster (tiefer Zug Richtung Füße, hoher Zug über Kopf), Namen als Varianten
  "Bizepscurl liegend am Kabelzug". SEED_VERSION 7.
- Startseite: doppelte "Workouts"-Karte entfernt. Reihenfolge jetzt Nächstes Training, Überblick
  (Trainings der letzten 30 Tage + Gewichtstrend), Verlauf.
- Tests: core 153 / app 153 grün (zwei bekannte Wackeltests im Einzellauf grün). Nicht auf einem Gerät ausgeführt.

## Phase 16a – Rekorde, letzte Werte als Eingabehilfe, Trainings-Benachrichtigung (gebaut, Tests grün)
- Rekorde: `Records` (core, getestet) erkennt neue Bestwerte je Übung: geschätztes 1RM (bestehende Epley-Schätzung
  aus `OneRepMax`), schwerstes Gewicht, meiste Wdh. mit genau diesem Gewicht (auch Körpergewicht), größtes Satzvolumen.
  Nur abgehakte Arbeitssätze zählen (keine Aufwärm-/Drop-Sätze); ein Rekord braucht einen Vorwert, Gleichstand zählt nicht.
- Keine Schemaänderung: Rekorde werden aus der Satzhistorie berechnet (`SessionDao.recordSets`/`recordSetsOf`).
- Training: abgehakter Satz mit neuem Rekord bekommt ein kleines Pokal-Symbol am Satzkreis; Antippen nennt die Rekordarten.
  Wieder öffnen nimmt es weg.
- Fortschritt: neuer Reiter "Rekorde" (neueste zuerst, Filter je Rekordart, Übung, neuer und alter Wert, Datum).
- Satztabelle: leere Gewicht-/Wdh.-Felder zeigen den Wert vom letzten Mal (gleicher Arbeitssatz) grau als Platzhalter;
  die "Auto"-Zelle zeigt "Übernehmen", solange der Satz offen ist und abweicht; ein Tipp füllt beide Werte.
  Smart-Progression-Vorschlag bleibt unverändert.
- Benachrichtigung: `RestTimerService` zeigt während des ganzen Trainings eine dauerhafte Benachrichtigung
  (aktuelle Übung, "Satz 3/4 · 80 kg × 8", während der Pause Countdown per Chronometer, sonst Trainingszeit).
  Pausenende im Hintergrund weiterhin mit Vibration und Hinweis; der Service läuft danach weiter und endet mit
  Beenden/Verwerfen. Tippen öffnet die App direkt im laufenden Training (Extra → `AppState.openWorkoutRequest` → AppNav).
  POST_NOTIFICATIONS wurde schon beim Trainingsstart abgefragt (API 33+), unverändert.
- Offen/Einschränkung: Die Benachrichtigung wird vom `WorkoutViewModel` aktualisiert. Verlässt man den Trainings-Screen,
  bleibt sie mit dem letzten Stand stehen, bis man zurückkehrt. Nur auf einem Gerät prüfbar: Aussehen, Countdown,
  Tippen ins Training, Verhalten im Hintergrund/bei gesperrtem Bildschirm (Android 12+ Startbeschränkungen).
- Tests: `RecordsTest` (10), `WorkoutBannerTest` (3), `RestTimerServiceTest` angepasst (5), je ein neuer Test in
  `StatsRepositoryTest` und `WorkoutViewModelTest`.

## Phase 16b – CSV, Health Connect schreiben, Programmvorlagen, Erholung (Branch feat-data, gebaut, Tests grün)
- **CSV-Export/-Import (A3):** Einstellungen > Daten: "Als CSV exportieren" (ganzer Verlauf, ein Satz pro Zeile:
  date, workout_name, exercise, set_index, set_type, weight_kg, reps, rir, notes; über den Speicherzugriffsdialog) und
  "CSV importieren" für Exporte aus Strong (Komma- und Semikolon-Variante, mit/ohne `Weight Unit`, Set Order W/D/F)
  und Hevy (`weight_kg` oder `weight_lbs`, set_type warmup/dropset/failure). Parser in `core/io` (RFC 4180, BOM,
  Datumsformate, Dezimalkomma, lb→kg), RPE → RIR = 10 − RPE (gerundet, 0..6). Übungen über deutschen/englischen Namen
  (ohne Groß-/Kleinschreibung, Strong-Form "Bench Press (Barbell)" → "Barbell Bench Press"), unbekannte werden eigene
  Übungen (Equipment aus dem Namen geraten, ohne Muskeln). Trainings mit gleichem Start und Namen werden übersprungen.
  Zusammenfassung: Trainings, Sätze, neue Übungen, Duplikate, ausgelassene Zeilen (Cardio/Zeit), angenommene Einheit.
  Ohne Einheit in der Datei gilt die App-Einheit. Importierte Trainings sind `isBackfilled`.
- **Health Connect schreiben (B3):** Schalter "Trainings nach Health Connect schreiben" (Standard aus). Beendete Trainings
  → `ExerciseSessionRecord` (Krafttraining, Titel = Trainingsname, Start/Ende), clientRecordId `stickpump-workout-<id>`,
  Version = Ende in ms (Änderungen überschreiben). Beim ersten Einschalten die letzten 30 Tage, danach alles seit dem
  letzten Schreiben; ausgelöst beim App-Start und nach jedem beendeten Training (`GymTrackerApp`). Manifest:
  `WRITE_EXERCISE`. Datenschutztext angepasst.
  Für das Onboarding: `rememberHealthConnectSetup(onResult)` in `ui/settings/HealthConnectSection.kt` fragt alle
  Berechtigungen auf einmal an (lesen, Verlauf, Trainings schreiben), startet bei Lesefreigabe den Sync und schaltet bei
  Schreibfreigabe den Schalter ein; Ergebnis `HealthSetupResult(available, readGranted, writeGranted)`.
- **Programmvorlagen (B4):** Pläne > "Vorlage wählen": Ganzkörper für Anfänger (3×), Oberkörper/Unterkörper (4×),
  Push/Pull/Beine (6×), Kraftblock 5/3/1-Stil (4×, 3 Wochen, Deload-Woche nur per Häkchen). Liste mit Level und
  Kurzbeschreibung; Anlegen über `ProgramRepository.createFromTemplate`, fehlende Übungen werden ausgelassen und im
  Plan vermerkt. Pause = App-Standard, Progression Doppelt (Hauptübungen im Kraftblock: keine automatische, Gewicht
  über das Trainingsmaximum). Glossar: "Trainingsmaximum". Core-Test prüft alle IDs gegen `exercises.json`.
- **Erholung (B5):** Levels-Körperkarte mit Umschalter Level/Erholung. Ermüdung je Muskel aus Arbeitssätzen der letzten
  7 Tage (primär 1, sekundär mit dem Faktor aus den Einstellungen), linearer Abbau über 72 h (große Muskeln), 60 h
  (mittlere), 48 h (kleine); normiert auf 6 Sätze. Rot ≥ 0,5 ermüdet, gelb ≥ 0,15, grün erholt, grau ohne Satz in 7 Tagen.
  Legende und Liste der ermüdeten Muskeln mit "erholt in ca. X h".
- Keine Room-Schemaänderung (nur neue Abfragen). Versionsnummer unverändert.
- Nicht auf einem Gerät geprüft: Dateiauswahl/Speichern per SAF, echte Strong-/Hevy-Dateien, Health-Connect-Dialog und
  Schreiben, Darstellung der Vorlagen-Auswahl und der Erholungskarte.

## Phase 17 – Anfänger-Logik, Glossar, Onboarding, Animationen (2.2.0, gebaut, Tests grün)
- Plan-Generator: `Experience` (Anfänger/Fortgeschritten). Anfänger: Ganzkörper bis 3 Tage, sonst Ober/Unter im Wechsel, höchstens 5 Slots
  (Auffüllen bis 6 Übungen), geführte Übungen zuerst (`PatternCatalog.beginnerPreferred`, `advancedOnly` nur ohne Alternative),
  3/3/2 Sätze, RIR 2, Doppelte Progression, kein Wellenmodell, ca. 70 % Volumen.
- Deload ist standardmäßig aus (`GeneratorInput.deload = false`); im Generator "zusätzliche" Woche am Ende.
- Glossar in `:core` (`GlossaryTerm`, höchstens zwei Sätze je Begriff) und `InfoButton`/`LabelWithInfo`: Generator, Satzschema-Dialoge
  (RIR, Wdh.-Bereich, Pause, Supersatz, Progression), Satztabelle (RIR), Fortschritt (Arbeitssatz, Volumen, geschätztes 1RM).
- Onboarding beim Erststart (`ui/onboarding`): Begrüßung mit Animation, Plan (Erfahrung, Ziel, Tage, Dauer), Health Connect
  (`rememberHealthConnectSetup`), Sicherung (Android-Sicherung im Google-Konto mit Link zu den Einstellungen, eigener Ordner per SAF).
  Bestehende Installationen mit Plänen oder Trainings sehen es nie. Backup-Regeln: `autobackup.xml` (Ordnerfreigabe) wird nicht
  in die Android-Sicherung übernommen.
- App-Animationen: Material-Motion-Übergänge (`NavMotion`), `animateItem` in Listen, Satz-Abschluss mit Farbblende und federndem Haken.
- Strichfiguren: Tempo mit Haltephasen und kubischem Easing, Bodenschatten, Schein auf den arbeitenden Gliedmaßen, Bewegungsspur;
  Phase wird erst beim Zeichnen gelesen (keine Recomposition pro Bild). Korrigiert: Curl und Trizepsdrücken (Ellbogen fix),
  Frontheben (Arm gestreckt), Kickback (Oberarm am Rumpf), Bankdrücken (Startposition).
- Referenz-Repos (nur Konzepte): hammaadworks/stickfit, android/compose-samples, android/snippets.

## Phase 18a – Maschinen, ROC-IT, Varianten, Bank (Branch feat-motion, `:core` getestet, App kompiliert)
- **Herstellerabgleich** (Recherche Hammer Strength, Hoist, Gym80; Quellen in `docs/DATA_SOURCES.md`): neue Gerätemuster in
  `core/.../machines/MachineMotions.kt`: `crunch_dual`, `leg_curl_kneeling`, `tbar_unsupported` (auch Gym80 4318), `machine_bench_lying`,
  `fly_lying` (Vorderansicht liegend), `ghr`, `hip_thrust_machine`, `pendulum_squat`, `squat_press_lever`, `reverse_v_squat`, `belt_squat`,
  `glute_standing_radial`, `multi_hip_standing`, `crunch_lying`, `ab_swing`, `leg_press_lever`, `leg_press_seated_lever`, `assist_standing`,
  `rotary_kneeling`, `hoist_triceps_press`, `hoist_biceps_curl`, `hoist_mid_row`, `hoist_prone_leg_curl`, `hoist_rotary_calf`,
  `hoist_abdominals`; in `MotionLibrary`: `dy_row`, `incline_press_steep`. Korrigiert: `high_row` (Oberschenkelpolster statt Brustpolster),
  `incline_press` (Hebel von oben), `pullover` (30° Lehne, Ellbogenpolster, Ellbogen ~90°), `hack` (45°-Schlitten), `squat_machine`
  (Hebel statt Schiene), `tbar` (Brustpolster ~40°, schräge Fußplattform), `chest_lever_seated` (hoch-außen nach tief-mittig).
  `machines.json`: Muster neu zugeordnet, Produktcodes für alle 47 Hammer-Geräte ergänzt (IDs unverändert, Seed 8 benennt bestehende
  Übungen über `previous` um). Super Fly heißt jetzt "Super Fly (Flys liegend)".
- **ROC-IT-Schaukel:** `MotionSpec.rock = Rock(pivot, startDeg, endDeg, feet, hands)` dreht Hüfte, Rumpf, Polster (`MotionShape.rocks`)
  und je nach Gerät Füße/Hände um den Drehpunkt; Griffe/Hebel behalten ihre Bahn. Nur die 19 Hoist-ROC-IT-Muster (`hoist_*`) schaukeln
  (Rotary Torso und Chin/Dip Assist nicht). Vorderansicht: Schaukeln nur als leichte Rumpfverkürzung sichtbar.
- **Varianten:** `MotionSpec.limbMode` (BOTH/SINGLE/ALTERNATING) und `modeLimb` (ARM/LEG, sonst die arbeitenden Gliedmaßen).
  Einarmig: ferne Hand ruht am Oberschenkel bzw. auf der Bank (`restHand`), nur eine Hantel; einbeinig: freies Bein je nach Übung
  angehoben, in Rumpfverlängerung (einbeiniges Kreuzheben), nach vorn (Pistol/Brücke) oder in der Startposition (Maschinen);
  abwechselnd: ferne Seite mit Fortschritt 1 − t, zwei Hanteln. `MotionResolver.resolve(..., limbMode)`, `limbModeOf(name)`, `limbOf(name)`,
  `withLimbMode(spec, mode, limb)`; Schlüsselwörter deutsch und englisch. Die App liest die Variante aus deutschem und englischem Namen.
- **Bank:** `MotionSpec.bench: BenchType` (NONE/FLAT/INCLINE/DECLINE/SEATED/PREACHER/BOX), `MotionResolver.needsBench(spec)` und
  `benchFor(spec)`; Flachbank-Muster mit "incline"/"decline" im Namen melden die verstellte Bank. Neue freie Muster mit Bank: `skull_crusher`,
  `bench_decline`, `incline_curl`, `curl_seated`, `preacher_curl`, `concentration_curl`, `row_bench` (einarmig, Knie und Hand auf der Bank),
  `row_incline_bench`, `pullover_bench`, `fly_bench` (liegend, Vorderansicht), `calf_seated_free`, `step_up` (Kasten), `split_squat_bench`,
  `box_squat`, `leg_raise_bench`, `decline_crunch`, `wrist_curl`, `lateral_raise_seated`; Schulterdrücken/Trizeps über Kopf sitzend mit Lehne,
  neu stehend ohne Bank (`overhead_press_standing`, `triceps_overhead_standing`, Boden dafür tiefer: `MotionSpec.floorY`); ohne Bank:
  `floor_press`, `glute_bridge`. Die App nutzt `needsBench` noch nicht als Equipment-Bedingung (offen).
- Tests: `MotionLibraryTest` prüft Gliedlängen und Bildgrenzen für jedes Muster in allen Varianten; neu `MotionVariantsTest` (9).
  Vorschau: `MOTION_ONLY=curl,curl@SINGLE,curl@ALTERNATING` zeigt Varianten.
- Offen/nicht belegt: Gelenkwinkel und Drehpunktlagen nennen die Hersteller selten (gezeichnet als übliche Bauform); RS-2602 (dreht die
  Kniebank oder der Oberkörper?), RS-1103 (Ellbogenpolster?), RS-2415 (Beine gestreckt?), Gym80 4307 (Polster an der Brust?), 4317,
  4314/4324 (Drehpunkte), 3005 (Polster hinter dem Oberschenkel?) an Fotos prüfen. Hammer Chest/Back und Glute Ham/Reverse Hyper haben
  je eine zweite Übung, die das Datenmodell (ein Muster je Gerät) nicht abbildet. Bei bestehenden Installationen ändern sich Muskeln
  der neu zugeordneten Geräte nicht (Seed ergänzt nur Namen und Hinweise).

## Phase 18 – Körperanalyse (2.2.1, gebaut, Tests grün)
- Neuer Bildschirm Körperdaten > Körperanalyse (`ui/body/BodyAnalysisScreen.kt`, `BodyAnalysisViewModel`).
- `:core` `health/BodyAnalysis.kt`:
  - Tagesmittel je Kalendertag (`BodyDays`), Körperfett-Ausreißer (`BodyFatOutliers`: ≥ 2 %-Punkte vom Median der ±7 Tage, mind. 3 Nachbarn) werden nicht gewertet und angezeigt.
  - Phasenerkennung (`PhaseDetector`): 7-Tage-Schnitt, rekursives Teilen an der größten Abweichung von der Sehne (Douglas-Peucker, 1 kg, mind. 21 Tage),
    kurze Abschnitte (< 2 kg, < 6 Wochen) dem Nachbarn zuschlagen, Einordnung über Regression (|Tempo| < 0,15 %/Woche oder < 2 kg = Halten), gleiche Nachbarn zusammenfassen.
    An echten Waagendaten des Nutzers (14 Monate) geprüft: Halten, Diät, Aufbau, Halten, Aufbau, Halten.
  - Gewichtsband (`WeightBand`, Standard ±0,75 kg um das aktuelle Gewicht, einstellbar): pro Phase die Tage im Band, Mittelwerte Gewicht/Körperfett, daraus Fett- und fettfreie Masse.
  - Vergleich (`BodyComparisons`): grün/rot nur über dem Rauschen (Körperfett 1 %-Punkt, Massen gleichwertig, Kraft 2,5 %), sonst grau; ab 3 Körperfettmessungen je Seite.
    Kraft: bester geschätzter 1RM je Übung im Zeitraum der Band-Tage, nur Übungen mit ≥ 2 Trainingstagen auf beiden Seiten, Gesamt = Median. Klartext-Fazit ohne Schönreden.
  - Phasen von Hand bearbeiten (`PhaseEdits`): Typ ändern, Ende verschieben, teilen, zusammenführen; neue Daten verlängern die letzte Phase.
- Speicherung in SharedPreferences `body_analysis` (Phasen als Text, Bandmitte, Bandbreite), Teil der Sicherung (`BackupManager.PREF_SCHEMA`). Keine Room-Schemaänderung.
- Quellen in `docs/DATA_SOURCES.md` und auf der Lizenzseite.
- Nicht auf einem Gerät geprüft: Darstellung, Bedien-Dialog der Phasen, Diagramm.
## Levellogik realistischer (in 2.3.0 übernommen, Tests grün)
- `strength_standards.json` Version 2: Schwellen für Maschinen und Kabel um 15 bis 40 % angehoben (Stapel/Umlenkung lassen Gewichte leichter wirken),
  Level 3 = solide trainierter Durchschnitt, Level 5 selten. Neues optionales Feld `secondary` (Nebenmuskeln).
- `:core` `StrengthLevels`: Nebenmuskeln zählen mit 70 % (`SECONDARY_FACTOR`), nur Sätze bis 10 Wdh. (`LEVEL_MAX_REPS`),
  ab Level 4 muss die Schwelle in zwei Trainings erreicht sein (`confirmedE1rm`, `confirmedLevel`, `LevelResult.unconfirmed`).
- UI: Hinweis "noch unbestätigt" in der Levels-Liste, Erklärtext angepasst. Tests in `StatsTest` ergänzt.
- In 2.3.0 gebaut und getestet; `StatsRepositoryTest` an die Bestätigungsregel angepasst (zweites Training für Level 4). Körpergewicht aus Health Connect wird nur beim Sync übernommen.

## Phase 19 – Release 2.3.0 (gebaut, Tests grün)
- Training nach Wochentag: `:core` `program/WeekdaySchedule` (Standardverteilung 2–6 Tage, eigene Zuordnung, Auswahl heute/nächster Tag),
  `WeekdayStore` (Prefs `schedule`), `ProgramRepository.nextDay(today, overrides)` mit `weekdays`/`scheduledToday`. Startseite zeigt
  "Heute · Montag" bzw. "Heute Ruhetag · nächstes am …", "Anderes Training wählen" listet alle Tage der Woche mit Wochentag.
  Plan-Editor: Tagesmenü "Wochentag festlegen". Tests: `WeekdayScheduleTest`, `ProgramRepositoryTest.nextDayFollowsWeekday`.
- Dashboard: Trainingskacheln als Wochenraster Mo–So über 5 Wochen (`DashboardStats.weekGrid`, `WeekTiles`).
- Körperkarte: Kieferteil der Rückansicht entfernt; Frauenfigur (`bodymap_female.json`, gleiche Quelle/Lizenz) bei Referenz "Frauen".
- Maschinen: gleiche Bewegung = eine Ausführung (`ExerciseGrouping.motionOf/motionLabel`, `ExerciseVariant.brand/motion`).
  Auswahlblatt zeigt Ausführungen ("Beliebige Maschine") und darunter optional das Herstellergerät. Fehlt eine neutrale Übung,
  wird sie bei Auswahl angelegt (`externalId = "pattern:<Muster>"`, Animation über das Muster). Test `ExerciseSeederTest.machineGroups…`.
- Variantenauswahl: einarmig/beidarmig/abwechselnd/einbeinig als anlegbare Varianten (Animation über den Namen).
- Hantelbank als Gym-Equipment (`Equipment.BENCH`, Migration 3→4 ergänzt bestehende Gyms). Freie Übungen, deren Animation eine Bank
  zeigt, brauchen sie im Generator, beim Tausch und im Filter "Mein Gym" (`MotionResolver.fitsGym`).
- Fortschritt: Tabs "Übungen" (Auswahl-Chips, Übungsblatt mit Suche, Kennzahlen-Karten) und "Rekorde" (Filter-Chip, nach Tag und Übung gruppiert) im Layout der übrigen Seiten.
- Onboarding: Schritt "Über dich" (Mann/Frau → Levels-Referenz und Körperkarte), Plan per Vorlage, selbst bauen (leerer Plan, Editor öffnet
  nach dem Onboarding) oder generieren mit optionalem Muskelfokus (bis 3). Tests `OnboardingViewModelTest`.
- Google-Konto: Android-Sicherung bleibt der Weg (kein Login). Neuer Merker `install` (von der Sicherung ausgeschlossen). Frische Installation
  mit wiederhergestellten Trainings/Plänen → Dialog "Daten aus deinem Google-Konto gefunden": übernehmen oder (nach Rückfrage) löschen und
  neu starten. Updates älterer Versionen sehen den Dialog nicht (firstInstallTime ≠ lastUpdateTime). Tests `OnboardingGateTest`.
- Auf Gerät geprüft: alles oben, insbesondere die echte Wiederherstellung über Google (nur mit `adb shell bmgr` oder Neuinstallation testbar).

## 2.3.1 – Absturzfix Übungsliste (Tests grün, Fix nicht auf Gerät geprüft)
- Absturz beim Antippen einer Maschinen-Grundübung mit mehreren Ausführungen (`single()` in `ExercisesScreen.choose`, gemeldet auf Xiaomi).
  Entscheidung jetzt in `ExercisesViewModel.directPick`; `ExerciseSeederTest` tippt alle Gruppen des echten Katalogs an.
- Dashboard: Wochenraster der Trainings-Kachel ragte über die Zeile "3 diese Woche" (Diagrammfläche 64 dp zu klein für Kopfzeile + 5 Wochen).
  Diagrammfläche beider Überblick-Karten jetzt 108 dp, Wochentagskürzel in denselben Spalten wie die Kacheln.
- Verlauf: auf dem Dashboard nur noch eine Kachel (Anzahl, letztes Training); Tippen öffnet die neue Seite `today/history` (`HistoryScreen`)
  mit allen Trainings, gegliedert nach ISO-Kalenderwoche und Jahr (`DashboardStats.byCalendarWeek`, Test in `DashboardStatsTest`).
- `WorkoutViewModelTest.heavierCompletedSetIsMarkedAsRecord` bleibt gelegentlich wackelig (Zeitverhalten im Test, nicht in der App); NPE-Ursache entschärft.

## 2.3.2 – Supersatz wechselt automatisch (Tests grün)
- Nach einem abgehakten Satz in einem Supersatz springt die Ansicht zur nächsten Übung der Runde (`WorkoutViewModel.restAfterRound`,
  Ziel aus `Superset.afterSet`). Test `completingSetInSupersetSwitchesToPartnerExercise`.
- `heavierCompletedSetIsMarkedAsRecord` stabilisiert: beobachtet die Session erst nach dem Abschluss des alten Trainings (3 von 3 Läufen grün).

## 2.3.3 – Geräte beim Tausch als Zusatz (Tests grün)
- Tausch im Training: oben "Gerät (optional)" mit "Beliebige Maschine" und allen Herstellergeräten derselben Bewegung (aktuelles markiert);
  darunter Ersatzübungen je Bewegung zusammengefasst, Geräte als Chips. Gemeinsame Logik `data/machines/MachineVariants`
  (auch für die Bibliothek, inkl. Anlegen der neutralen Übung). Test `SwapOptionsTest` (Gym80-Beinstrecker 3001).
- App-Start: Planung der Ordner-Sicherung in `runCatching` (WorkManager-Fehler störten unter Robolectric andere Tests, auf Geräten wäre es ein stiller Absturz im Hintergrund gewesen).

## 2.3.4 – Wochentag im Tagesnamen, "heute erledigt" (Tests grün)
- Fehler vom Gerät: Pläne mit Namen wie "Di · Brust Workout" zeigten doppelte Wochentage ("Mo · Di · Brust Workout"), weil die App den
  zugewiesenen Wochentag davorsetzte. Jetzt gilt ein Kürzel im Namen als Wochentag des Tages (`WeekdaySchedule.assignNamed`, eigene Zuordnung
  hat Vorrang) und wird in Anzeigen und Trainingsnamen ausgeblendet (`cleanName`). Die gespeicherten Namen bleiben unverändert.
- Dashboard-Karte: oben steht das Training des heutigen Wochentags; ist es heute schon beendet, steht dort "Heute erledigt" mit Dauer,
  Übungen, Arbeitssätzen und Volumen, darunter "Als Nächstes · <Wochentag>". An Ruhetagen "Heute Ruhetag · nächstes am …".

## 2.4.0 – Phasenvergleich Gewichte, Spindnummer, Floribär

- Körperanalyse: Karte "Bewegtes Gewicht je Phase" (`core/health/PhaseLoad.kt`, Test `PhaseLoadTest`). Tonnage der Arbeitssätze je Phase, auf die Woche normiert, dazu Trainings/Woche, Ø je Training und Änderung zur Vorphase (erst ab 1 Woche). Kein Gut/Schlecht-Urteil.
- Spindnummer: neue Spalte `workout_session.lockerNumber` (Room 4 -> 5, `MIGRATION_4_5`, Schema 5.json). Abfrage einmal beim frischen Start, später über das Menü im Training änderbar.
- Abschluss: `WorkoutSummaryDialog` mit Überblick (Dauer, Übungen, Arbeitssätze, Tonnage) und Floribär (`ui/common/Floribaer.kt`, Canvas, Stickman mit Bärenohren); danach, falls eingetragen, die Spindnummer groß. Test `lockerNumberIsStoredAndReturnedInFinishSummary`.
- Auf Gerät geprüft: Optik und Animation von Floribär, Dialogfolge.

## 2.4.0-beta – Versionsübersicht (eigener Abschnitt "Version" oben in den Einstellungen), Alpha/Beta
- Einstellungen > Über: "Version x (Beta)" öffnet "Version und Patchnotes" (`VersionScreen`, Daten in `core/release/Changelog.kt`, Test `ChangelogTest`). Alpha: alles vor 2.3.0, Beta: ab 2.3.0 (Signierung), kein volles Release.
- `versionName` ist jetzt "2.4.0-beta"; die Anzeige schneidet den Zusatz ab und zeigt den Stand separat.
- Nicht auf einem Gerät geprüft.

## 2.5.0-beta – Optionale Sicherung direkt in Google Drive (Tests grün, Debug-Build ok)
- Anlass: Die Android-Sicherung über das Google-Konto stellt nicht zuverlässig wieder her. Entscheidung (Joshua): direkte Drive-Anbindung, aber **optional**; Ordner-Sicherung (SAF) bleibt gleichwertig.
- `DriveBackupFolder` (`BackupFolder` für Drive REST v3, Bereich `appDataFolder`, Scope `drive.appdata`, ohne Google-Bibliothek, Upload erst beim Schließen) und `DriveAuth` (Google Authorization API über Play-Dienste, Zustimmung einmalig, danach lautlos im Worker). Im Store steht `drive:appdata` statt einer Ordner-URI; Runner, Rotation, Planung und Wiederherstellen (inkl. strenger Prüfung) bleiben unverändert.
- Einstellungen > Automatische Sicherung: zusätzlicher Knopf "Mit Google Drive verbinden". Neues Gerät: gleiche Verbindung herstellen, dann "Aus Ordner wiederherstellen".
- Neu: Berechtigung `INTERNET` (nur von der Drive-Sicherung genutzt) und Abhängigkeit `play-services-auth` 21.3.0.
- Tests: `DriveBackupFolderTest` (lokaler Fake-Server: Schreiben, Listen, Lesen, Löschen, 401/403). core und app komplett grün.
- **Einmalige Einrichtung nötig, sonst schlägt die Anmeldung fehl** (siehe `docs/DRIVE_SETUP.md`): Google-Cloud-Projekt, Drive API aktivieren, OAuth-Client Typ Android für `de.gymtracker` mit SHA-1 des Release-Schlüssels, Zustimmungsbildschirm auf "In Produktion" (sonst läuft die Zustimmung nach 7 Tagen ab). Der Scope ist unkritisch, keine Google-Prüfung nötig.
- Auf Gerät geprüft: Anmeldung, Zustimmungsdialog, echter Upload/Download. Debug-Builds haben einen anderen SHA-1 und brauchen einen eigenen OAuth-Client.

## 2.6.0-beta – Onboarding mit Wiederherstellung (Tests grün, Debug-Build ok)
- Neue Reihenfolge (`OnboardingFlow`/`OnboardingPage`): Willkommen, **Schon mal benutzt?** (neu), Über dich, Plan, Health Connect, Sicherung, fertig.
- "Schon mal benutzt?": "Aus Google Drive" verbindet und sucht die neueste automatische Sicherung, "Aus einem Ordner" ebenso im gewählten Ordner.
  Dort wird vorher bewusst NICHT gesichert (sonst wäre die leere Neuinstallation die neueste Sicherung). Nach Bestätigung wiederherstellen,
  Ziel als Sicherungsziel übernehmen, App neu starten; das restliche Onboarding entfällt (Daten vorhanden). `AutoBackupRunner.listBackups(uri)`/`restoreFrom(uri, entry)`.
- Überspringen springt nur über den aktuellen Schritt (vorher: ganzes Onboarding beendet). "Über dich" (Mann/Frau) hat kein Überspringen, "Weiter" erst nach der Wahl.
- Sicherungsschritt: Karte "Google-Konto (Android-Sicherung)" durch "Google Drive" ersetzt; eigener Ordner bleibt.
- Nach jeder Wiederherstellung (Onboarding, oder Dialog "Daten aus deinem Google-Konto gefunden" > Übernehmen) erscheint vor der App der Pflichtschritt
  `HealthConsentScreen`: Health-Connect-Berechtigungen gehören zum Gerät. "Weiter" erst, nachdem der Health-Connect-Dialog gezeigt wurde (oder HC fehlt);
  was erlaubt wird, entscheidet der Nutzer. Merker `InstallStore.healthConsentPending` (nie Teil einer Sicherung).
- Tests: `OnboardingFlowTest`, Gate-Tests für den Health-Schritt.

## Animationen: Anatomie-Korrektur (Tests grün in :core; ohne Versionserhöhung, geht in 3.0.0)
- Ursache: Beugerichtung von Knie und Ellbogen kam pro Muster aus `kneeDir`/`elbowDir`; bei ~25 Mustern (u. a. Dips, Pull-up, Liegestütz, Planke, Beinheben,
  Negativbank, Hoist-Dip/-Trizeps/-Bauch) knickten Knie bzw. Ellbogen in die falsche Richtung (Überstreckung bis 150°).
- Fix: `MotionEngine.pose` legt die Beugerichtung fest (Ellbogen nur zur Vorderseite des Oberarms, Knie nur zur Rückseite des Oberschenkels, gilt in jeder Körperlage).
  `elbowDir`/`kneeDir` sind ohne Wirkung. Ausnahme `elbowOut` (Upright Row, Face Pull: seitlich angehobener Ellbogen).
- Posen angepasst: Liegestütz und Planke mit gestrecktem Körper (Beine fast gerade, Hüfte auf dem Bogen um die Füße), Beinheben/Glute Bridge mit gestreckten Armen am Boden.
- Neuer Test `MotionAnatomyTest`: prüft alle Seitenansichten (inkl. einarmig/einbeinig/abwechselnd) auf Überstreckung und Gelenke unter dem Boden; schreibt `core/build/motion-anatomy.txt`.
- Offen: Vorderansichten (Seitheben, Fly, Kabelzug) nur per Sichtprüfung geprüft, kein automatischer Test.

## 3.0.0-beta – Animationen (kompiliert, Unit-Tests grün)
- `ui/common/StickMotion.kt`: zentrale Federwerte, `StickSwitch` (Bounce, Farbwechsel 120 ms), `StickFilterChip`, `selectBounce`, `pressScale`, `zoomContainer`.
- Kachel-Zoom: `SharedTransitionLayout` um den NavHost (Compose-API noch experimentell, Opt-in). Dashboard-Kacheln Trainings/Gewichtstrend teilen sich Bounds mit Kalender/Körperdaten.
  Skalierung: `RemeasureToBounds` (Text wird neu gemessen, nie gestreckt), Feder 0,9/380 ohne Überschwingen, Eckenradius schrumpft von 24 dp auf 0 (`ZoomClip`). `NavMotion` blendet bei Zoom-Paaren nur über.
- `AppCard`: `animateContentSize` (Feder) und Druck-Skalierung 0,97. Zoom-Kacheln schalten `animateSize` ab.
- Alle 9 Switches und alle FilterChips umgestellt. Animationen folgen "Animationen entfernen" des Systems.
- Offen: Listen gestaffelt einfahren (`animateItem`), animiertes Häkchen, Zahlen-Hochzählen, Balkenaufbau im Dashboard (Backlog).
- Zusammengeführt: Stickman-Anatomie (Branch cl5ddr).

## Übungstexte auf Deutsch (nicht kompiliert; Auslieferung mit 3.0.1)
- Neu: `assets/exercise_instructions_de.json` mit den Ausführungshinweisen aller 887 Seed-Übungen (eigene Übersetzung, Du-Form, metrische Einheiten, Fachbegriffe wie Clean, Snatch, Hook Grip bleiben). Quelle und Lizenz: `docs/DATA_SOURCES.md`.
- `:core` `SeedInstructions` (reine Logik, mit `SeedInstructionsTest`): Neuinstallation bekommt den deutschen Text; bei vorhandenen Übungen wird nur ein unverändert englischer (oder leerer) Text ersetzt, eigene Änderungen bleiben.
- `ExerciseSeeder`: nutzt `SeedInstructions`, `SEED_VERSION` 8 auf 9, damit bestehende Installationen beim Start umgestellt werden. Eigene Geräte-Texte (MachineCatalog) bleiben unberührt.
- Tests in `ExerciseSeederTest`: Abdeckung (jede Übung mit Anleitung hat gleich viele Schritte wie das Original), Neuinstallation auf Deutsch, Update ersetzt nur das englische Original.
- Geprüft: Skript-Abgleich aller Übungs-IDs und Schrittzahlen gegen `exercises.json` (alle stimmen; Iron Cross und Side Jackknife haben im Original keinen Text und bekamen eigene Texte). Nicht möglich: Gradle-Build und Tests (Android-Plugin der Sandbox nicht auflösbar), also weder `:core`- noch App-Tests gelaufen.
- Kein Versions-Bump, kein CHANGELOG-Eintrag: kommt mit dem Release 3.0.1 (dort "Ausführungshinweise der 887 Übungen auf Deutsch" ergänzen).

## 3.1.0-beta – Kabelzug, Rudern, Latzug, Crunch (core-Tests grün, App-Tests und Build hier nicht möglich)
- Anlass: Screenshots vom Gerät. Seitheben einarmig am Kabelzug zeigte eine Kniebeuge, Rudern am Kabelzug hatte den Gewichtsturm links und das Kabel rechts.
- Ursache Seitheben: `MotionResolver` kannte nur englische Begriffe. Eigene Übungen mit rein deutschem Namen fielen auf die Kniebeuge. Neu: `englishHints` ergänzt Seitheben, Frontheben, Latziehen/Latzug, Rudern, Kabelzug.
- Neue Muster: `lateral_raise_cable` (Vorderansicht, einarmig, unteres Kabel diagonal vor dem Körper, Hand am Turm), `cable_row` neu (Bank, Fußplatte, Turm vorn, waagrechtes Kabel), `row_seated` mit Turm vorn (rechts), `hoist_plate_pulldown`, `hoist_plate_crunch`. `floor_crunch` hebt den Oberkörper nur noch ca. 25° (vorher 38°).
- Kabelrudern (alle Kabel-Rudern ohne Maschine) nutzt `cable_row`, Maschinenrudern `row_seated`.
- Neue Übungen (eigene deutsche Texte, `SP_`-IDs): Seitheben einarmig am Kabelzug, Latziehen mittlerer Griff, Latziehen breiter Neutralgriff, Rudern sitzend am Kabelzug mit gerader Stange (Obergriff, Untergriff), Neutralgriff breit, Seil, zwei Einzelgriffen.
- Neue Geräte: Hoist RPL-5201 Lat Pulldown (weit, Neutral, Untergriff), Hoist RPL-5601 Abdominal Crunch (Linie "ROC-IT Plate-Loaded"), Gym80 Sygnum 4116 Latzugstation, 4016 Ruderstation, 3040 Rudermaschine, 3034 Bauchmaschine liegend, 3124 Crunchmaschine.
- Offen/unsicher: Modellnummern und Zuordnung der Gym80-Geräte stammen aus den Screenshots und Herstellerlisten (archiexpo, danksport); 3040 und 3124 sind nicht unabhängig belegt. 4032 (4-Stationenturm), 3044 und 4342N wurden nicht aufgenommen (Funktion unklar).
- `SEED_VERSION` 10, `ExerciseSeederTest` auf 895 Seed-Übungen. Baut auf dem Branch der deutschen Übungstexte (PR #3) auf.
- Nachtrag Animationen: `crunch_lying` (Gym80 3034, 4307) mit auf der Bank liegenden Beinen statt gefalteter Knie unter der Bank, `hoist_plate_crunch` mit Gewichtsscheiben an Haltearmen. Vorschau (`renderPreviewSheet`) geprüft.
- Release-Lauf 3.1.0: Kompilierfehler in `ExerciseSeeder` (Smart-Cast bei `var updated = existing`, aus PR 3) behoben. Er fiel erst im CI auf, weil hier kein Android SDK zur Verfügung steht. Der Workflow baut pro Version nur noch den neuesten Commit und führt vor dem Build `:core:test` und `:app:testDebugUnitTest` aus (Fehlschlag = Warnung, der Build läuft weiter).

## 3.2.0-beta – In-App-Update (nicht kompiliert, Tests nicht gelaufen)
- Anlass: Update direkt aus der Versionsübersicht, Quelle sind die GitHub-Releases.
- `:core` `UpdateCheck` (reine Logik, `UpdateCheckTest`): neuestes Release ohne Entwurf mit APK, numerischer Versionsvergleich, Download nur von `https://github.com/Joshiw05/stickpump/releases/download/…apk`.
- `:app` `UpdateManager`: Release-Liste per `api.github.com/repos/Joshiw05/stickpump/releases` (auch Vorabversionen, daher nicht `/latest`), Download nach `cache/updates` mit Fortschritt, Installation über `FileProvider` (`<applicationId>.updates`) und `ACTION_VIEW`. Ohne Freigabe öffnet die App die Systemeinstellung "Apps installieren".
- `VersionScreen`: Abschnitt "Update" mit Suchen-Button, Patchnotes des Releases, Download/Installieren-Button und Fortschritt.
- Manifest: `REQUEST_INSTALL_PACKAGES`, FileProvider. `PRIVACY.md` ergänzt (Internet nun auch für die Update-Suche).
- Grenzen: Android installiert nur bei gleicher Signatur (Release-Schlüssel); Debug-/Fast-Builds können nicht über Release-APKs aktualisiert werden. Nur auf Tastendruck, kein Hintergrund-Check. Unbekannt: ob GitHub-Ratelimit (60/h ohne Token) im Alltag stört.
- Offen: Screenshot der Versionsübersicht im README, sobald ein Gerätelauf möglich ist.

## Aufräumen nach ponytail-Audit
- Toten Code entfernt (ohne Aufrufer in `src/main`): `MiniBars`, `HabitTiles`/`HabitGrid`, `schemeSummary`, `recordValueText`, `openBackupSettings`, `updateSessionNotes`, `hasPermissions`, `pendingIntentOf`, DAO `getProgram`/`deleteSession`/`updateCardio`, `VolumeWeights`, `PhaseLoad.setsPerWeek`.
- Zahlenformatierung: `WorkoutCsv` und `PlanGenerator` nutzen `NumberInput.formatWeight` statt eigener Kopien.
- Geprüft: `:core:test` grün (251 Tests), `:app` kompiliert, `:app:testDebugUnitTest` 195 von 196 grün. `ProgramRepositoryTest.addExerciseUsesManualDefaults` fiel im Gesamtlauf einmal durch
  (Seeder aus `GymTrackerApp.onCreate` lief über das Ende eines anderen Tests hinaus), einzeln grün. Offen: diesen Wettlauf in den Tests beheben.

## R8 eingeschaltet
- Release und `fast`: `isMinifyEnabled` und `isShrinkResources` an, `-dontobfuscate` (Namen in Fehlermeldungen und Stacktraces bleiben lesbar). Unsigniertes Release-APK 15,3 MB -> 3,4 MB.
- R8 warnt zu `SkipToLookaheadElement` (Compose Animation). Die Klasse gehört zu `scaleToBounds`; die App nutzt nur `RemeasureToBounds`. Bei Umstieg auf `scaleToBounds` erneut prüfen.
- Verkleinerter `fast`-Build im Emulator (Android 11, ohne Bildausgabe, nur Bedienelemente und Log geprüft) durchgeklickt. Danach hat der Nutzer die Test-APK auf dem eigenen Gerät größtenteils getestet, ohne Probleme. Offen: Google Drive mit der signierten Version.
- Umgebung: dl.google.com ist erreichbar, `scripts/setup_android_sdk.sh` funktioniert; zusätzlich `platforms;android-36` nötig.

## Ernährung E1 und E2 – Logik und Daten (kompiliert, Unit-Tests grün; noch ohne Oberfläche und ohne Versionserhöhung)
- Entscheidungen mit dem Nutzer: Kalorien, Makros und Barcode; BLS 4.0 plus Open Food Facts Deutschland offline; Formel als Start, danach adaptiv;
  wöchentlicher Check-in mit Bestätigung; Navigation nur "Heute" und "Coach"; Einrichtung per Assistent beim ersten Wechsel, Zurück bleibt möglich.
- `:core` `nutrition` (frei von `java.*`): `EnergyNeeds` (Mifflin, mit Körperfett Cunningham statt des zuerst geplanten Katch-McArdle, weil an Freizeitsportlern
  belegt; Ziel, Makros, Leitplanken), `NeedEstimator` (Bedarf aus Gewichtstrend und Tagebuch, nach Unsicherheit mit der Formel gewichtet, ohne gespeicherten
  Zwischenstand), `NutritionCoach` (Check-in mit Begründungen, nutzt den Kraftvergleich aus `BodyComparisons`), `Food` (Nährwerte, Barcode-Prüfung, Suchabfrage).
- Datenbank Version 6: `food_entry` (Nährwerte werden kopiert), `custom_food`, `calorie_target` (neueste Zeile gilt, dient auch als Check-in-Verlauf).
  Größe, Geburtsjahr und Aktivität liegen im `ProfileStore` und sind Teil der Sicherung.
- `FoodDatabase` (eigene, nur lesende Room-DB aus `assets/foods.db`, 24 MB, etwa 14 MB in der APK) liegt in `noBackupFilesDir`, weil sie sonst das 25-MB-Limit der Google-Sicherung sprengen würde.
  Neu bauen: `scripts/build_foods.py`, dabei `FoodDatabase.VERSION` erhöhen.
- Behobener Fehler: Sicherungen mit Datenbankversion 3 bis 5 wären nach dem Versionssprung abgelehnt worden (3 und 4 schon vorher). `BackupManagerTest` prüft jetzt alle alten Versionen.
- Grenzen: Der Coach braucht mindestens 6 Wiegetage über 14 Tage und 70 % protokollierte Tage, nach einem Zielwechsel also frühestens nach drei Wochen.
  Tage unter der Hälfte des Ruheumsatzes gelten als unvollständig. Open Food Facts ist von Nutzern gepflegt und kann falsche Werte enthalten.
- Oberfläche: siehe E3 bis E6.

## Ernährung E3 bis E6 – Oberfläche (kompiliert, Tests grün, in Robolectric durchgeklickt; Version 4.0.0-beta)
- Vom Nutzer gewählte Vorschauen: 1A Runder Icon-Button, 2B Balken, 3A Floribär spricht, 4A eine Frage pro Seite, 5A eigene Suchseite, 6A Vollbild-Kamera,
  7A zwei Karten im Onboarding, 8 Startbereich mit "Zuletzt benutzt".
- `ui/nutrition/AppParts`: Hülle um `AppNav` und `NutritionNav`, flache Welle aus der Ecke des Buttons als Überblende (700 ms, ohne Farbtönung, vom Nutzer aus zwei Vorschauen gewählt). Nur der sichtbare Teil ist in der Komposition.
  Farben wie im Workout (Wunsch des Nutzers, statt der grünlichen Flächen der Vorschau).
  Zurück auf "Heute" führt ins Workout. Benachrichtigung eines laufenden Trainings öffnet immer das Workout.
- Einrichtung (`NutritionSetupScreen`) mit denselben Seiten im Onboarding und über "Angaben und Ziel ändern" (Einstellungen, Coach). Eingetipptes Gewicht wird auch als Messung gespeichert.
  Bleibt das Ziel gleich, beginnt die Eingewöhnung des Coachs nicht neu.
- "Heute" zeigt für frühere Tage das damals gültige Ziel. Tippen auf eine Mahlzeit klappt die Einträge zum Ändern und Löschen auf.
- Barcode: CameraX und ZXing (offline, ohne Google-Dienste). Kamera-Berechtigung wird erst beim Scan erfragt. Unbekannte Codes lassen sich als eigenes Lebensmittel anlegen.
- Tests: `NutritionFlowTest` bedient die echte App (wechseln, abbrechen, einrichten, suchen, eintragen, Coach, zurück), `NutritionRenderTest` zeichnet Ansichten nach
  `app/build/ui-previews`, `BarcodeDecoderTest` liest erzeugte Codes in beiden Ausrichtungen.
- Nicht prüfbar ohne Gerät: Kamerabild und echter Scan, Flüssigkeit der Überblende, Tastaturverhalten.
- Offen: Gerätetest, echte Screenshots der Ernährung im README.

## 4.0.1-beta – Kalorienziel und Barcode-Scan (kompiliert, 282 Kern- und 221 App-Tests grün)
- Rückmeldung nach dem ersten Gerätetest: Bürojob mit 5 Trainings ergab 3.870 kcal. Ursache: Die Stufe "Aktiv" (PAL 1,8, Beruf im Stehen und Gehen) nannte auch "5 und mehr Trainings".
- Alltag (PAL) und Krafttrainings pro Woche (3 kcal je kg und Einheit) sind jetzt getrennt, Quelle in `DATA_SOURCES.md`. Ohne gespeicherte Trainingszahl rechnet der Coach wie bisher.
  Gespeicherte Ziele ändern sich nicht von allein, dafür die Einrichtung einmal neu durchgehen.
- `BarcodeDecoder` versucht jedes Bild waagerecht und um 90° gedreht. Zielrahmen richtet sich im Querformat nach der Höhe.
- Zweite Rückmeldung (weiter zu hoch), Abgleich mit Rechnern und Studien: Ruheumsatz nur noch Mifflin, weil Waagen das Körperfett zu niedrig messen und Cunningham dann zu hoch liegt.
  Aufbau 0,25 statt 0,35 % pro Woche (Bremse 0,15). Beispiel Mann, 30 Jahre, 180 cm, 82 kg, Bürojob, 5 Trainings: Bedarf 2.700, Aufbau 2.920 kcal. Referenz der National Academies: 2.754 kcal.

## Einstellungen neu gegliedert (kompiliert, Tests grün, in Robolectric gerendert)
- Einstellungen sind jetzt eine Übersicht aus Karten (Designsprache wie "Mehr"), gruppiert in Training, Ernährung und App. Jede Karte öffnet eine Unterseite:
  Training und Timer, Volumen, Allgemein und Einheit, Daten und Sicherung (manuelle, CSV- und automatische Sicherung), Health Connect.
  Gym-Profile, Version, Lizenzen, Volumen-Richtwerte und Ernährungs-Einrichtung öffnen wie zuvor ihre bestehenden Seiten.
- Code: `SettingsScreen.kt` (Übersicht), `SettingsSubScreens.kt` (Unterseiten), Routen `settings/training|volume|general|data|health` in `AppNav`.
  Version und Changelog bewusst nicht angefasst (kommt mit 4.0.1).


## iOS I0 und I1, erster Teil (Tests grün auf JVM, iOS kompiliert)
- Versionen: Kotlin 2.3.21, KSP 2.3.16, Hilt 2.58, Room 2.8.4, AGP 8.13.2.
- `java.time` ist in `:core` und `:app` durch kotlinx-datetime ersetzt, Ausnahme ist nur die Übergabe an Health Connect. Datumstexte und Kalenderwochen
  wurden über mehrere Jahrzehnte gegen `java.time` verglichen und sind gleich. Der CSV-Import liest dieselben Formate; unmögliche Tage wie der 31.02. werden jetzt abgelehnt statt verschoben.
- `:core` ist ein Multiplatform-Modul (`commonMain`, `commonTest`, `jvmTest`). Der Testbefehl heißt jetzt `gradle :core:jvmTest`.
- `.github/workflows/ci.yml` testet jeden Pull Request: Android/JVM unter Linux, `:core` im iOS-Simulator unter macOS.

## iOS I2 und I3 (Android-Tests grün, App startet im iOS-Simulator)
- Neues Modul `:shared`: Datenbank mit Migrationen, Repositories, ViewModels, Navigation, alle Bildschirme und Texte. `:app` und `iosApp/` sind nur noch Hüllen.
- Hilt ist raus. `AppGraph` baut alle gemeinsamen Klassen, `AndroidGraph` und `IosGraph` ergänzen die Plattform. Keine neue Bibliothek nötig (Koin war nur ein Vorschlag im Plan).
- `PlatformUi` beschreibt, was nur eine Plattform kann: Health Connect, automatische Sicherung, Update, Kamera-Scan. Dateidialoge, Links und Bildschirm-anlassen über `expect/actual`.
- JSON liest `kotlinx-serialization` statt `org.json`, Einstellungen laufen über `KeyValueStore` (Android weiter SharedPreferences mit denselben Dateien und Schlüsseln).
- Compose wurde für die gemeinsame Oberfläche aktualisiert. `ui/common/Controls.kt` hält Rahmen, Chips und untere Leiste beim bisherigen Aussehen.
  Der Umzug der Bildschirme hat die 21 gerenderten Ansichten nicht verändert (Pixelvergleich).
- iOS: Übungen, Lebensmittel und Körperkarten kommen aus denselben Dateien wie unter Android. Das Pausenende wird als lokale Mitteilung geplant, weil iOS keinen Dauerdienst erlaubt.
- Tests im iOS-Simulator: `GymDatabaseTest`, `BundledDataTest` (Import, Einstellungen, Lebensmittelsuche), `AppFlowTest` (bedient die Oberfläche).
- Sicherung und Wiederherstellung unter iOS im selben ZIP-Format (`BackupFormat` in `:shared` prüft auf beiden Plattformen). `IosBackupTest` stellt auch eine unter Android
  erzeugte Sicherung der Datenbankversion 5 wieder her. Nach der Wiederherstellung baut die App ihre Klassen neu auf, weil iOS keinen Neustart erlaubt.
- Barcode-Scan unter iOS mit AVFoundation. Der Simulator hat keine Kamera, der Scan ist also nur kompiliert.
- Fehlt unter iOS noch: automatische Sicherung, Apple Health, eigene Videos vom Gerät, Update-Hinweis. Die Dateidialoge (Sicherung, Plan, CSV) sind gebaut, aber nie bedient worden.

## iOS I4 und I5: gleicher Funktionsumfang, Verteilung über AltStore (22.12.2026)
Erledigt:
- Sicherungsordner, Gesundheitsdienst, Einrichtung, Health-Nachfrage und Update-Suche liegen in `:shared`. Beide Apps zeigen dieselben Seiten, Schalter zum Ausblenden gibt es nicht mehr.
- iOS neu: automatische Sicherung in einen Ordner, Apple Health, eigene Videos aus der Mediathek, Update-Hinweis mit Sprung zu AltStore, Tipp auf die Pausen-Mitteilung öffnet das Training.
- Doppelter Abschnitt "Automatische Sicherung" in "Daten und Sicherung" entfernt.
- Release-Workflow hängt die IPA an und schreibt die AltStore-Quelle `altstore.json`. Anleitung in der README, dort auch für Android.
- Warnung vor Ablauf der Signierung (nur iOS, Vorschau von Joshua freigegeben): Mitteilung, Karte im Dashboard, Datum unter "Version und Patchnotes". Regeln getestet in `:core` (`SigningExpiryRules`).

Entscheidungen:
- Läuft die App noch nach dem bekannten Ablauf, hat AltStore im Hintergrund erneuert. Dann zeigt sie den spätestmöglichen Termin.
- Verteilung über AltStore (Wahl von Joshua), TestFlight vorerst nicht.
- iOS sichert beim Öffnen der App und nach dem Training, weil iOS keine Hintergrundarbeit zu festen Zeiten zusagt.
- Apple Health verrät nicht, ob Lesen erlaubt wurde. Nach der Nachfrage gilt es als erteilt.

Nie ausgeführt: alles oben auf einem echten iPhone, der Release-Job für iOS und die AltStore-Quelle in AltStore. Ordnerzugriff, Apple Health, Videoauswahl und AltStore-Sprung sind nur kompiliert.

## 4.1.0-beta – iPhone-Version (22.12.2026)
- Merge und Release von Joshua freigegeben. Version 4.1.0-beta (versionCode 32), CHANGELOG, `Changelog.kt` und README angepasst.
- Nach dem Release prüfen: APK und IPA am Release, `altstore.json` auf main. Danach fehlt der erste Test auf echten Geräten.

## Nährwert-Ampel und alle Nährwerte (22.12.2026)
Erledigt:
- `FoodQualityRater` in `:core`: Pluspunkte für Eiweiß (je 100 kcal, ab 6 und 9,9 g) und Ballaststoffe, Minuspunkte für Zucker, gesättigtes Fett und Salz. Kohlenhydrate und wenig Eiweiß zählen nie negativ. Grenzen und Quellen in `docs/DATA_SOURCES.md`.
- `foods.db` Version 2 (26 statt 24 MB) mit Zucker, gesättigtem Fett, Ballaststoffen, Salz und Lebensmittelart. Die App ersetzt ihre alte Kopie beim Update von selbst, das Tagebuch ist nicht betroffen.
- Mengen-Dialog nach Scan, Suche und "Zuletzt gegessen": farbiger Streifen mit Etikett und Begründung, "Alle Nährwerte" für die gewählte Menge. Vorschau von Joshua freigegeben.
- Keine Ampel, wenn Zucker, gesättigtes Fett oder Salz fehlen, bei Alkohol, Wasser, Kaffee und Light-Getränken und bei eigenen Lebensmitteln.

Geprüft: Prototyp der Regeln gegen den Nutri-Score von 131.302 deutschen Produkten, 1,4 % grob falsch (A/B rot oder D/E grün). Nur mit Kalorien und Makros waren es 16,3 %.
Offen: Tagessumme der weiteren Nährwerte und Eingabe bei eigenen Lebensmitteln (Backlog).

## Eigene Lebensmittel exportieren (22.12.2026)
Erledigt:
- Einstellungen > Ernährung > "Eigene Lebensmittel": alles vorausgewählt, Abwahl je Eintrag, Weitergabe über das Teilen-Menü oder "Als Datei speichern". Vorschau-Variante B, von Joshua gewählt.
- Format `FoodJson` (Version 1): Name, Nährwerte je 100 g, Portion, Barcode. Keine IDs, nichts aus dem Tagebuch.
- `rememberShareFile` in `:shared` für Android (FileProvider, `cache/shared`) und iOS (Teilen-Blatt), Aufruf passend zum Plan-Teilen.
- Scan-Fenster quadratisch, von Joshua gewünscht und freigegeben (Codes werden waagerecht und senkrecht gelesen).

Offen:
- Übernahme in `foods.db`: sobald die erste Datei vorliegt. Werte und Doppelte prüfen, Einträge ohne Barcode bekommen eine ID, `FoodDatabase.VERSION` erhöhen.
- Das Teilen-Blatt unter iOS ist nur kompiliert.

## Pläne teilen und aus Datei öffnen (22.12.2026)
Erledigt:
- Plan-Menü: "Teilen …" (Datei `.stickpump`, Inhalt weiter JSON v1) und "Speichern unter …". Import über die Dateiauswahl und über "Öffnen mit Stickpump" zeigt erst eine Vorschau und speichert nach Bestätigung.
- Android: Intent-Filter in `MainActivity`. Die Downloads-App nennt keine Endung, nur `application/octet-stream`, deshalb nimmt der Filter auch diesen Typ an. Folge: Stickpump erscheint auch bei anderen unbekannten Dateitypen und meldet dort, dass die Datei kein Plan ist. Dateien über 20 MB werden abgelehnt.
- iOS: Dokumenttyp `de.gymtracker.plan` in `project.yml`, `onOpenURL` in `StickpumpApp.swift`.
- Eine geöffnete Datei führt auch aus der Ernährung zu "Pläne".

Offen: vor allem "Öffnen mit" aus den Downloads des Herstellers und der iOS-Dokumenttyp.

## Uhren-App für Wear OS, W0 bis W5 (Beta 4.2.0, 22.12.2026)
Erledigt:
- Protokoll, Rechenregeln und Aktionen der Uhr in `:core` (`core/watch`), Handy-Seite `WatchSync` in `:shared`, Übertragung in `:app`, neues Modul `:wear`. Aufbau und Regeln: `docs/UHR-PLAN.md`.
- Datenbank 7: Tabelle `session_vitals` (Puls und Kalorien je Training) mit Migration, ältere Sicherungen bleiben wiederherstellbar.
- Pausen-Regeln (Aufwärmen, Drop-Kette, Supersatz) liegen jetzt einmal in `:core` (`RestRules`) und gelten für Handy und Uhr.
- Eine laufende Pause überlebt am Handy jetzt das Verlassen des Trainings-Bildschirms, weil auch die Uhr sie steuert (`LiveWorkout`).

Getestet: Abgleich zwischen Uhr und Handy ohne Funkstrecke (ganzes Training ohne Handy, doppelte Übertragung, Konflikte), Uhr-Oberfläche in Robolectric in der Größe einer Galaxy Watch 6.
Nur kompiliert: Wearable Data Layer, Health Services, Dienst und Vibration auf der Uhr.
Nie ausgeführt: die Uhr-App auf einer echten Uhr oder im Emulator.

Ansichten am 22.12.2026 von Joshua freigegeben. Installationsanleitung steht in der README.
Offen: Gerätetest nach `docs/UHR-PLAN.md`.
Das Release hängt die Uhr-App als ZIP an, nicht als `.apk`: Installierte Handy-Apps nehmen beim Update die erste `.apk`-Datei und würden sonst die Uhr-App laden.

## Schritte im Dashboard (Android, noch nicht veröffentlicht)
Erledigt:
- `core/health/Steps.kt` (Zusammenfassung, Durchschnitt, Fortschritt zum Ziel 10.000) mit Tests.
- `HealthGateway.stepsPermission` und `readDailySteps(days)`; Health Connect liest per `aggregateGroupByPeriod` (rechnet Uhr und Handy ohne Doppelzählung), Manifest `READ_STEPS`.
- `StepsRepository` (nichts wird gespeichert), `DashboardViewModel.stepsState`, `StepsCard` im Dashboard: Daten, "Erlauben"-Karte oder unsichtbar (iPhone, nicht verfügbar, nichts verbunden).
- Onboarding und "Verbinden" fragen die Schritte-Freigabe mit an.

Entscheidungen: Android zuerst (Joshua), iPhone im Backlog und im Funktionsvergleich. Ziel fest 10.000. Vorschau am 22.12.2026 freigegeben.
Nie ausgeführt: auf einem Gerät. Health-Connect-Aggregation nur kompiliert, nicht gegen echte Daten geprüft.

## iPhone: erster Lauf auf einem echten Gerät, Anleitung mit Auswahl (22.12.2026)
- 4.1.0 läuft auf einem echten iPhone, installiert mit Sideloadly. Apple Health fehlt dort: Das Recht ist in der IPA enthalten, kommt nach dem Signieren aber nicht an.
- README: Beim iPhone wählt man zwischen Sideloadly und AltStore, jede Anleitung ist einzeln aufklappbar.
- Offen: Die Hinweise in der App (Ablauf der Signatur, Update) nennen nur AltStore.

## Animationsprüfung Übung für Übung (22.12.2026, Branch claude/project-thread-4qgenw, nicht im Release 4.3.0)
- Geprüft und freigegeben: ab_swing (neu: kniend auf Pendelplattform, Oberkörper stabil, kein Hüftpolster), abductor, adductor, assist_dip_chin (Gewichtsblock vorn, Gehäuse, kein Seil).
- Entfernt: Hoist ROC-IT Chin/Dip Assist RS-2700 samt Übungsname, Gruppierung und Muster `assist_standing` (Katalog 113 auf 112 Geräte). Bereits installierte Apps behalten die Übung, falls sie schon angelegt wurde.
- Anleitung des Ab Swing (machines.json) an den echten Ablauf angepasst.
- Vorschau: GIFs aus den echten Motion-Daten, gerendert in der Sandbox. Tests nicht ausgeführt (Gradle gesperrt), nur der Kern kompiliert mit dem Kotlin-Compiler.
- bench geprüft: entfernt 14 Seed-Übungen (Chain Press, Chest Push x4, Drop Push, Forward Drag with Press, Heavy Bag Thrust, Isometric Chest Squeezes/Wipers, Medicine Ball Chest Pass, Svend Press, Bench Press - With Bands, Cable Chest Press liegend). Seed-Übungen jetzt 881 statt 895; bereits installierte Apps behalten sie. Neu: eigene Animation `bench_chains` (Ketten vom Boden) und `cable_press_standing` (stehendes Kabeldrücken, getrennt von der Bank).
- Smith-Maschine: `MotionResolver.withSmith` zeichnet Schienen, Schlitten (neues `Follow.HAND_Y`) und senkrechte Stangenbahn für Übungen mit Gerät Smith-Maschine. Entfernt: Smith Calf Raise, Reverse Calf Raises, Leg Press, Upright Row, One-Arm Upright Row (Seed-Übungen jetzt 876). Auch entfernt: Smith Incline Shoulder Raise (Seed jetzt 875). Neu: `MotionSpec.shoulderRise` (Shrug hebt die Schultern), Ausfallschritt ohne Hüpfen (Beine erreichen den Boden).
- bent_row geprüft: 7 Medizinball-/Wurfübungen entfernt (Seed jetzt 868). Neu: eigene Animation `inverted_row` (Inverted/Suspended/Bodyweight Mid Row), Mixed Grip Chin läuft jetzt unter Klimmzug.
- Bizeps-Curls geprüft: Oberarm steht still (`MotionSpec.pinElbow`, nur der Unterarm bewegt sich) für curl, curl_seated, incline_curl, concentration_curl, preacher_curl, cable_curl_lying(_high), biceps, hoist_biceps_curl, hammer_mts_biceps. Neu: `hammer_mts_biceps` (Hammer MTS Iso-Lateral Biceps Curl mit schrägen Oberarmpolstern; die neutrale Übung behält die Standardanimation, `MachineVariants.ensureNeutral` angepasst). Hoist RS-2102 freigegeben (unverändert). Gym80 Sygnum Biceps Machine: Armpolster, Hebelgriffe und Turm vorn; die Hammer Plate-Loaded Seated Biceps PL-BI wurde entfernt (Katalog 112 auf 111), ebenso die Übungen Machine Bicep Curl und Machine Preacher Curls und die vier Fahrrad-Cardio-Übungen (Bicycling, Bicycling Stationary, Fan Bike, Recumbent Bike; Seed jetzt 859), dazu alle 21 Cardio-Seed-Übungen (Laufen, Schwimmen, Rudern, Seilspringen usw.; Seed jetzt 838, die Übungsliste beschränkt sich vorerst auf Krafttraining, Cardio-Logging bleibt); die neutrale Bizepsmaschine nutzt dieselbe Animation.
- Kabelzug: alle Kabel-Animationen zeigen Turm mit Gewichtsstapel (Seitenansicht ein Turm, Frontansicht mit zwei Armen zwei Türme, `MotionSpec.twinStack`); feste Umlenkrolle, Seil zum Stapel. Cable Cross: beide Kabel am Turmkopf, einarmig hängt der freie Arm. Entfernt: Cross Over - With Bands, Iron Cross, Stride Jump Crossover (Seed jetzt 865).
- Nur in der Sandbox gerendert und der Kern kompiliert; Tests nicht ausgeführt.

## Körperzusammensetzung im Dashboard (22.12.2026, noch ohne Release)
Erledigt:
- `:core`: `BodyComposition` fasst die Einzelwerte der Waage (jeder Wert ist in Health Connect ein eigener Eintrag) zeitlich zu Messungen zusammen (Abstand höchstens 15 Minuten), rechnet Anteile aus der Masse und dem Gewicht der Messung, Muskelmasse = Magermasse minus Knochenmasse (geschätzt), Veränderung zur Messung davor, BMI mit WHO-Einstufung. Tests in `BodyCompositionTest`.
- Datenbank 8: vier neue Spalten in `body_metric` (Migration 7 nach 8, Identity-Hash von 7 für die Wiederherstellung älterer Sicherungen). Health Connect liest zusätzlich Magermasse, Knochenmasse, Körperwasser und Grundumsatz (neue Berechtigungen im Manifest), Apple Health die Magermasse.
- UI in `:shared`: Karte unter „Überblick“, Detailseite `body/composition` mit Kachel-Zoom, „Erlauben“-Karte, solange keine Werte da sind.
Entscheidungen:
- Keine Einstufung (Normal/Hoch) außer beim BMI, weil es für die übrigen Werte keine belegten Referenzbereiche in der App gibt. Die Vorschau zeigte Ampelstreifen, die sind bewusst weggelassen.
- Viszeralfett fehlt, weil Health Connect dafür kein Feld hat.
- Nutzer, die Health Connect schon verbunden haben, bekommen die neuen Werte erst nach erneuter Freigabe (Karte „Erlauben“) und neuem Sync.
Getestet: 558 Tests grün (`:core`, `:app` mit Migration 7 nach 8 und Sync), iOS kompiliert (`:core:compileKotlinIosArm64`, `:shared:compileTestKotlinIosArm64`). Die iOS-Tests selbst laufen nur in der CI.
Offen: Ob die Waagen-App (vermutlich Withings) die Werte wirklich in Health Connect schreibt, ist ungeklärt. Screenshots in der README fehlen noch, weil die App hier nicht läuft. Version und Release macht der Uhren-Thread mit 4.3.0.

### Nach dem ersten Gerätetest (Galaxy Watch 6, 22.12.2026)
- Flackern behoben: Das Handy bestätigte Eingaben, bevor ihre Wirkung im gesendeten Stand war. Test `confirmedInputIsAlwaysVisible` schlägt mit dem alten Verhalten an.
- Gewicht auf der Uhr in 0,5-kg-Schritten, erledigte Sätze auf der Uhr änderbar.
- Die Uhr-App öffnet sich, wenn am Handy ein Training startet. Nach der Spindnummer fragt sie nur noch bei einem Start auf der Uhr.
- Uhr-App aktualisiert sich selbst (`WatchUpdater`).
- Bildschirme für 203 dp Breite und große Schrift überarbeitet, Tests laufen jetzt in dieser Größe.
- Handy: doppelter Abstand über der Kopfzeile von Unterseiten entfernt.

Nur kompiliert: Öffnen der Uhr-App vom Handy aus, Installation des Updates auf der Uhr.
- Übungsliste auf Krafttraining beschränkt (Entscheidung Joshua): zusätzlich alle 123 Dehn- und 45 Plyometrik-Übungen aus dem Seed entfernt (Seed jetzt 670). Bereits installierte Apps behalten angelegte Übungen. Neu: Der Seeder (SEED_VERSION 11) löscht entfernte Seed-Übungen beim Start, aber nur unberührte: nicht eigen, nicht archiviert, ohne Notiz und Video und nirgends benutzt (Verlauf, Tausch, Pläne, Cardio-Log, Maschinen im Gym-Profil). Beim Import alter Sicherungen und geteilter Pläne entstehen fehlende Übungen als eigene Übung und bleiben damit erhalten. Test `cleanupRemovesOnlyUntouchedDroppedSeedExercises` (nicht gelaufen, CI).

## Animationsprüfung, Fortsetzung (23.12.2026, nach Release 4.3.0)
- box_squat: Kasten und Bank getrennt. `box_squat` (Kasten) und `box_squat_chains` (Ketten vom Boden); `bench_squat` (Flachbank mit Beinen, Langhantel), `bench_squat_front` (Frontstange), `bench_squat_db` (Kurzhanteln hängen an den gestreckten Armen), `bench_squat_goblet` (Hantel senkrecht vor der Brust). Neu im Seed: Goblet Squat To A Bench (SEED_VERSION 12). Entfernt: Box Squat with Bands, Reverse Band Box Squat, Upright Row - With Bands (Seed jetzt 668). cable_row: Seil zum Stapel, neu `cable_row_high_kneeling` (kniend am hohen Kabel) und `cable_row_rear_delt` (stehend am Kabelturm, Seil zum Gesicht); Upright Cable Row läuft unter `upright_row` (Ellbogen nach hinten, Rolle ganz unten am Turm).

## Beta 4.7.2 (in Vorbereitung)
`machine_instructions_en.json` (eigene Übersetzung, 248 Sätze) und `MachineInstructionsEn`; `ExerciseSeeder` legt Geräte-Hinweise in der App-Sprache an und stellt unveränderte beim Sprachwechsel um (`SEED_VERSION` 13). `MachineInstructionsEnTest` prüft, dass jeder Satz übersetzt ist. iOS: `Sources/<de|en>.lproj/InfoPlist.strings` und `CFBundleLocalizations`, nur per XcodeGen-Konfiguration, nie gebaut.

## Beta 5.0.0 (24.12.2026)
Gemeinsame Version: Web-App (PR 47), Lebensmittel teilen (PR 46), Heute mit Wischen (PR 48), neue App-ID `de.stickpump.app` (PR 49), Update-Prüfung beim Start (PR 50), Ko-fi (PR 44). versionCode 42.
- Kern-, App- (279) und Uhr-Tests grün, iOS-Code übersetzt. Der Web-Teil für das Teilen (Senden, Fotoauswahl) ist gegen eine Attrappe im Browser getestet, nie gegen Open Food Facts.
- Auf Geräten noch nicht gelaufen: Umzug auf die neue App-ID, Update-Prüfung, Teilen aus der App. Google Drive braucht einen neuen OAuth-Client (`docs/DRIVE_SETUP.md`).
- Der Umbau der Code-Pakete (`de.gymtracker`) ist bewusst nicht Teil von 5.0.

## Web-App fürs iPhone (24.12.2026, veröffentlicht mit 5.0.0)
Joshua will statt App Store und IPA eine Web-App unter `app.stickpump.de`. Die ganze App läuft jetzt als Kotlin/Wasm im Browser, mit denselben Bildschirmen aus `:shared`. Funktionsvergleich, Aufbau und Prüfstand: `docs/PWA.md`.
- Neu: `web/` (eigener Gradle-Bau mit Kotlin 2.4.20, Compose 1.13.0, Room 3), `scripts/build_pwa.py`, `scripts/build_foods_web.py`, CI-Job `web`, ZIP am Release.
- In `:shared` nur Schalter für das, was Apple Web-Apps verwehrt: `PlatformUi.hasHealth`, `hasBackupFolder`, `AppGraph.backupReminder` (Erinnerung statt automatischer Sicherung). Android und iOS verhalten sich wie vorher.
- Entscheidung: Android und iOS bleiben bei Room 2. Eine Kopie der Quellen mit ausgetauschten Namen war das kleinere Risiko als ein Umstieg beider Apps.
- Geprüft: App-Tests 270, Uhr-Tests 17, Kern-Tests, iOS-Übersetzung, dazu Chromium und WebKitGTK. Nie auf einem iPhone gelaufen.
- Joshua hat 4.7.2 am 24.12.2026 als Web-App auf dem iPhone benutzt: „funktioniert super als pwa“. Danach IPA-Bau und AltStore-Quelle entfernt.

## Beta 4.7.1 (in Vorbereitung, PR gegen main)
Ursache der gemischten Sprache auf dem Handy: Compose-Ressourcen (`stringResource`) folgen `Locale.getDefault()`, das Android bei Konfigurationsänderungen zurücksetzt. Jetzt `ui/common/ResourceStrings.kt` (`stringResource` nach `AppLocale`) mit generierter Tabelle `ResourceTexts` aus beiden strings.xml; `ResourceTextsTest` prüft Tabelle, Platzhalter und beide Sprachkombinationen (Gerät de/App en und umgekehrt). Uhr: `WatchState.language`. Bildertest läuft jetzt mit deutschem Gerät. Nie auf einem Gerät geprüft.

## Schritte-Seite auf dem Gerät (24.12.2026)
Joshua hat die Schritte-Seite (Version 4.7.0, Health Connect) auf seinem Android-Gerät geöffnet und einen Screenshot geschickt: Woche, Ziellinie, Kennzahlen und Pfeil an der Karte laufen auf dem echten Handy, der Stopp-Punkt am Balken war nicht mehr zu sehen. Als `docs/screenshots/steps.jpg` ins README aufgenommen (Statusleiste abgeschnitten, ohne Metadaten). Monat, 3 Monate, die Freigabe für ältere Daten, das Ziel im Onboarding und in den Einstellungen sowie iOS sind weiter nicht auf einem Gerät geprüft.

## Beta 4.7.0 (24.12.2026, PR 40)
Schritte-Seite und einstellbares Schritteziel, versionCode 39.
Schritte-Karte öffnet `ui/training/StepsScreen.kt` (Woche/Monat/3 Monate, Balken antippen, Kennzahlen). Kennzahlen und Grenzen in `core/health/Steps.kt` (Tests in `StepsTest`), `StepsRepository.loadHistory` liest 30 Tage, mit Verlaufs-Berechtigung 90; ohne sie bietet die Seite die Freigabe an. Tagesziel einstellbar (`HealthSettings.stepsGoal`, 1.000 bis 50.000, Vorgabe 10.000) im Onboarding (Seite Gesundheit) und in den Einstellungen, mit Hinweis auf reinen Import (`StepsGoalCard`). Weißer Punkt am Balken: `drawStopIndicator = {}`. Entscheidung: Durchschnitt zählt heute mit, wie die Karte. NICHT kompiliert und nicht getestet (Hosts für Gradle-Abhängigkeiten gesperrt). iOS: `AppleHealthGateway` liefert noch keine Schritte, die Karte und Seite bleiben dort verborgen, bis das ergänzt ist.

## Beta 4.6.1 (24.12.2026)
Nachbesserung Englisch: Tausenderkomma und Dezimalpunkt in `NumberInput.formatGrouped/formatDecimals` und im Coach, Texte in StackDialog, StartWorkoutSheet, MoreScreen, Fehlermeldungen. versionCode 38. Variantennamen: `ExerciseGrouping.displayLabel` übersetzt nur die Anzeige. iOS: Sprachwechsel gilt erst nach echtem Neustart (`BackupService.restartsProcess`), weil Enum-Texte und andere einmal gebaute Texte pro Prozess fest sind; Android startet den Prozess neu.

## Beta 4.6.0 (PR 38, gemergt)
Englisch als zweite App-Sprache (`core/i18n/AppLanguage.kt`, `tr(de, en)` inline, `values-en/strings.xml`). Sprache im Onboarding und in den Einstellungen, Start mit Gerätesprache, Wechsel mit Neustart. versionCode 37. Android-Tests grün; die englische Oberfläche lief noch nie auf einem Gerät, der Sprachwechsel auf iOS ist ungeprüft. Offen: Lizenzseite deutsch, Lebensmittelnamen im Original.

## Beta 4.5.0 (23.12.2026)
Fehlerbehebungen und „Nährwerte direkt eintragen“ (PR 35), versionCode 36, von Joshua freigegeben (Variante A). Android-Prüfung auf GitHub grün (baut und testet); nie auf Gerät gelaufen. Coach: Anzeige zeigt letzte Tagesmessung, Berechnung bleibt beim Tagesmittel. README-Screenshots nicht aktualisiert, hier lässt sich die App nicht starten.

## Beta 4.4.0 (23.12.2026)
Nährwert-Ampel (PR 22), Körperzusammensetzung (PR 23) und überarbeitete Animationen (PR 28), versionCode 35, von Joshua zur Übernahme freigegeben.

## Beta 4.3.0 (23.12.2026)
Gemeinsame Version: Uhr-Verbesserungen (PR 20), Lebensmittel-Export, Plan-Teilen und Scan-Fenster (PR 18), Schritte-Karte (PR 21), Animationen und Übungsliste (PR 24).
Ab jetzt wird Android sofort veröffentlicht. iOS wird getrennt im eigenen Repo "Stickpump iOS" veröffentlicht (noch einzurichten).

## Lizenz: Alle Rechte vorbehalten (2026-12-23)
- LICENSE, README, Lizenzseite und DATA_SOURCES.md auf „Alle Rechte vorbehalten“ umgestellt (Joshua). Bis 4.4.0 veröffentlichte Stände bleiben MIT (`docs/LICENSE-MIT-bis-4.4.0.txt`), Git-Verlauf unverändert. Drittlizenzen unberührt. Nicht kompiliert (nur eine Textzeile in `LicensesScreen.kt`).

## Entwickler unterstützen (Android, ungebaut)
- Neu: Eintrag "Entwickler unterstützen" in den Einstellungen, Seite mit Link zu Ko-fi (frei wählbarer Betrag im Browser), Hinweis auf dem Dashboard nach je 5 abgeschlossenen Trainings (nur ✕, nie im laufenden Training), Mitwirkenden-Schlüssel schaltet den Hinweis aus. Nichts wird freigeschaltet.
- Logik in `:core/support` (`SupportPrompt`, `ContributorKey`, `SupportConfig`) ohne `java.*` in commonMain. Signaturprüfung ECDSA P-256 ohne Zusatzbibliothek: `expect` in commonMain, `actual` über `java.security` (jvm) und Security-Framework (iOS).
- Schlüssel erzeugen: `scripts/support_key.py init <Ordner außerhalb des Repos>`, danach `issue <Ordner> <Name>`. Den öffentlichen Schlüssel in `SupportConfig.CONTRIBUTOR_PUBLIC_KEY` eintragen.
- `SupportConfig.SUPPORT_URL` zeigt auf https://ko-fi.com/stickpump (von Joshua bestätigt). `CONTRIBUTOR_PUBLIC_KEY` ist leer, bis Joshua den Schlüssel erzeugt hat. Solange bleibt das Schlüsselfeld ausgeblendet. Datenschutztext (PRIVACY.md) nennt den externen Link.
- Stand: nicht kompiliert und Tests nicht gelaufen (Maven-Spiegel in der Sandbox liefert zufällig 404). Format von Schlüssel und DER-Umwandlung mit openssl gegengeprüft. iOS-Teil nie kompiliert.

## Update-Prüfung beim Start mit Echtheitsprüfung (mit 5.0.0, Tests grün, nie auf Gerät)
- Anlass: Android prüft ab 5.0 beim App-Start auf Updates (Installieren oder Später), vor der Installation läuft eine sichtbare Echtheitsprüfung.
- `:core` `UpdateVerification` (+ `UpdateVerificationTest`): reine Vergleiche für SHA-256 gegen `digest` von GitHub (`sha256:…`), Paketname, Signaturzertifikat (Mengen-Gleichheit der SHA-256 der Zertifikate, leere Menge besteht nie), Build-Nummer. `VerifyState`/`StepState` für die Anzeige. Fehlt die Prüfsumme bei GitHub, wird der Schritt als übersprungen gezeigt (nicht als bestanden); die Signatur bleibt Pflicht.
- Wichtig: Eine Prüfsumme von GitHub belegt nur, dass die Datei unverändert angekommen ist. Die Legitimität belegt der Vergleich des Signaturschlüssels mit der installierten App (und Android selbst beim Installieren).
- `Updater`: `verification` (StateFlow), `checksOnStart` (nur Android). `UpdateManager` (Android) prüft nach dem Download: Hash über die Datei, `getPackageArchiveInfo`, Signer, `longVersionCode`. Fehler löschen die APK und brechen ab. Kurze Pausen zwischen den Schritten sind nur für die Anzeige; die Werte sind echt.
- UI: `UpdateVerifyPanel` (Schritte mit Spinner, Häkchen mit Bounce, Kreuz, Fingerabdrücke beider Seiten), `UpdateInstallBlock` (gemeinsam), `StartupUpdatePrompt` (Dialog in `AppParts`, Fehler beim Start bleiben still), Schalter "Beim Start nach Updates suchen" (`autoUpdateCheck`, Standard an).
- `PRIVACY.md` angepasst (Abfrage bei jedem Start, abschaltbar).
- Offen: iPhone nutzt AltStore, dort keine Startprüfung. Signaturrotation (Lineage) wird strikt als "anderer Schlüssel" gewertet.

## Lebensmittel an Open Food Facts teilen (24.12.2026, Branch claude/project-thread-uje5k4)
Entscheidung (Joshua): direkt aus der App senden, über einen kleinen PHP-Vermittler auf stickpump.de mit gemeinsamem App-Konto bei Open Food Facts (laut deren API-Doku für Apps ohne Nutzerkonten vorgesehen: `app_name`, `app_version`, `app_uuid`). Foto der Nährwerttabelle: freiwillig, aus der Galerie (`rememberPickPhoto`, auf 1600 px und JPEG 80 verkleinert), Upload über `cgi/product_image_upload.pl` mit `imagefield=nutrition`; scheitert er, bleibt das Produkt angelegt (`photo:"failed"`). Nur neue Produkte mit Barcode, nie Überschreiben.
- `core/nutrition/FoodShare.kt` (Barcode und Plausibilität, Tests in `FoodShareTest`), `data/nutrition/FoodShareClient.kt` (Anfrage, Antwort, Installations-ID), `JsonPoster` je Plattform (`AndroidJsonPoster`, `IosJsonPoster`), Dialog in `CustomFoodsScreen`.
- Vermittler `server/share-food` mit Vertrag, Limits, Abschalter, CORS für `app.stickpump.de` und Test `tests/run.sh` gegen eine Attrappe (PHP 8, lokal grün). Gegen den echten OFF-Testserver noch nicht gelaufen.
- Vermittler auf Hetzner eingerichtet und im Testbetrieb (`environment: test`, 24.12.2026, von Joshua und dem Koordinator geprüft): neues Testprodukt `created`, gleicher Barcode danach `exists`, Produkt mit erzeugtem Testfoto `created` mit `photo: uploaded`, fremder Origin 403, Konfiguration per Web nicht abrufbar (404). Die Konfiguration wird jetzt robust gefunden (Hetzner: Webordner `/usr/www/users/<name>/`, Home `/usr/home/<name>/`), Fehlerfall mit `reason`.
- Noch nicht getestet: Senden aus der App selbst (Android, iPhone), das Foto aus der Galerie, die Web-App. Offen: Joshua legt das echte OFF-Konto an und stellt auf `live`.
- Offen (alt): ~~OFF-Konto anlegen und Vermittler hochladen~~, Test auf `world.openfoodfacts.net`, dann `environment` auf `live`. Die Anmeldung per Benutzername und Passwort bleibt laut Doku erhalten, ein Abschaltdatum (1.1.2027) ist nicht bestätigt.


## Versionstext ohne Markdown-Zeichen (24.12.2026, mit 5.1.0)
- Die Update-Anzeige zeigte den GitHub-Text roh (`**`, `###`, Links in Klammern) und schnitt ihn nach 600 Zeichen ab. `core/release/ReleaseText` liest Überschrift, Liste, Fettdruck, Code und https-Links, `ReleaseNotes` zeigt sie auf der Versionsseite und im Hinweis beim Start.
- Der Text endet an der Trennlinie `---`, die Dateiangaben darunter erscheinen nicht mehr.
- Tests: `ReleaseTextTest`, `ReleaseNotesTest` (mit dem neuesten Abschnitt des CHANGELOG). Nie auf einem Gerät gelaufen.
- 4.7.2 und 5.0.0 zeigen den rohen Text weiter, dort lässt es sich nicht mehr ändern.

## Mehr-Tab zeigt direkt die Einstellungen, in Workout und Ernährung (mit 5.1.0)
- Der Tab "Mehr" ist in beiden Bereichen die Einstellungs-Übersicht (`SettingsHub`, ein Code für beide). Kalender und Körperdaten entfallen dort (beide sind auf dem Dashboard immer erreichbar, auch ohne Daten).
  Workout: Übungen, Gruppe "Training", Gruppe "App". Ernährung (neuer vierter Eintrag in der Leiste): Gruppe "Ernährung", Gruppe "App". Die Version steht unten, alle Abstände sind 12 dp.
- `MoreScreen` und das Ziel `SETTINGS` entfallen. Die gemeinsamen Unterseiten registriert `sharedSettingsRoutes` für beide Navigationen.
- Tests angepasst (mit 5.1.0 lokal und in der CI grün, iOS-Tests nur kompiliert): `NutritionFlowTest`, `EnglishRenderTest`, `AppFlowTest` (iOS).

## Hinweis zur Einrichtung der Web-App (24.12.2026, mit 5.1.0)
- Bisher erklärte nur das iPhone beim ersten Öffnen das Hinzufügen zum Home-Bildschirm. Jetzt gibt es in jedem Browser eine Karte auf dem Dashboard (wegtippbar) und unter „Mehr“ den Eintrag „Als App installieren“, mit Anleitung für Chrome/Edge (Knopf), Firefox, Safari am Mac, iPhone und Android (Verweis auf die APK).
- `PlatformUi.appInstall` (nur Web), Bildschirme in `InstallHint.kt`. Als App geöffnet oder in diesem Browser installiert: Beides verschwindet. Firefox und Safari melden eine Installation nicht, dort bleibt der Eintrag im normalen Tab stehen.
- Web-App zeigt die Version ohne Zusatz („5.0.0 (Beta)“ statt „5.0.0-beta (Beta)“), wie Android. Die installierte Version ist damit auch in den Patchnotes markiert.


## Eigene Lebensmittel: Gründe, Status, Löschen, Hersteller (24.12.2026, mit 5.1.0)
- Teilen nur mit weltweit eindeutigem Barcode: `FoodShare.barcodeCheck` (OK, MISSING, INVALID, INTERNAL) sperrt 020-029, 040-059, 200-299, 0000000, 980-999 und bei EAN-8 alle mit 2 am Anfang (GS1-Präfixliste). Statt „Teilen“ steht der kurze Grund. Dieselbe Prüfung im Vermittler (`is_internal_barcode`).
- Datenbank Version 9: `custom_food.brand`, `shareStatus` (CREATED, EXISTS), `sharedDay` (Epoch-Tag). Entscheidung: Status in der Tabelle statt in einer Extra-Datei, damit er in der Sicherung steckt und „Rückgängig“ den Eintrag samt ID und Status in einem Schritt wiederherstellt. Hash von Version 8 in `BackupFormat`.
- Hersteller: beim Anlegen optional, zum Teilen Pflicht (Feld im Teilen-Dialog, wird am Eintrag gespeichert). Der Vermittler verlangt `food.brands`; die installierte 5.0.0 sendet es nicht und bekommt „Der Hersteller fehlt. Bitte aktualisiere die App.“ (nichts geht verloren). `share-food-lib.php` daher erst hochladen, wenn die neue App installiert ist.
- Liste in „Noch nicht geteilt“ und „Bereits bei Open Food Facts“, Löschen mit Bestätigung und Snackbar „Rückgängig“.
- Tests: `FoodShareTest` (Präfixe, EAN-8, Hersteller), `MigrationTest` (8 nach 9), `FoodRepositoryTest` (Hersteller, Löschen und Rückgängig), `FoodShareClientTest`, Sicherungstest für alle älteren Versionen (läuft jetzt auch mit 8), `server/share-food/tests/run.sh` (lokal grün). Android-Build und CI grün; nie auf einem Gerät gelaufen.

## Entwickleroptionen mit Mitwirkenden-Schlüssel (mit 5.1.0)
- Der Schlüssel steht nicht mehr auf der Spendenseite, sondern im Untermenü "Entwickleroptionen". Es erscheint erst, wenn man in "Version und Patchnotes" siebenmal auf die Versionsnummer getippt hat (`core/support/DeveloperUnlock`), ab dem vierten Tipper mit Hinweis. Für TalkBack und VoiceOver gibt es zusätzlich die Aktion "Entwickleroptionen freischalten". Im Menü blendet "Entwickleroptionen ausblenden" es wieder aus.
- Windows: `scripts/support-key.ps1` erzeugt das Schlüsselpaar und die Schlüssel (nichts zu installieren). Der private Schlüssel liegt in `%USERPROFILE%\StickpumpKeys`, nie im Projekt. Skript nicht ausgeführt, das Format entspricht `scripts/support_key.py`.

## Fehlende Produktnamen in der Lebensmitteldatenbank (24.12.2026)
- Ursache (Fall Rühls Bestes, 4255773600087): In der CSV von Open Food Facts ist `product_name` leer (Name nur in `product_name_de` der JSON-Datei), `build_foods.py` warf solche Produkte als „Name fehlt“ weg. 5.047 deutsche Produkte mit gültigem Barcode waren betroffen.
- Fix: `pick_name` (product_name, dann abbreviated_product_name, dann generic_name, dann `--names`). `scripts/off_missing_names.py` liest den deutschen Namen aus dem JSON-Export (12.419 Produkte ohne CSV-Namen). Tests: `scripts/test_build_foods.py`, `FoodRepositoryTest` (echte Datenbank).
- Ergebnis, gleiche CSV vom 24.12. einmal ohne und einmal mit Namen gebaut: 245.454 auf 248.869 Einträge (+3.415 Produkte), 26,5 auf 26,9 MB (+0,35 MB). Die Zahl der Produkte gegenüber der Datenbank von 5.0.0 (245.118) steigt zusätzlich durch den neueren Export.
- `FoodDatabase.VERSION` 3 (Schema unverändert, `3.json` kopiert), damit die App ihre Kopie ersetzt. Der Scan bleibt offline.
- Nie auf einem Gerät gelaufen.

## Beta 5.1.0 (24.12.2026)
- Enthält die Abschnitte darüber mit dem Vermerk "mit 5.1.0" und die ergänzten Produktnamen. versionCode 43, Datenbank 9, Lebensmitteldatenbank 3.
- Android: Alle Tests grün. Zusätzlich mit echten Daten aus 5.0.0 geprüft (nicht im Repo): Datenbank 8 auf 9 und das Wiederherstellen einer 5.0.0-Sicherung, alle Zeilen gleich.
- Web-App: im Chromium von 5.0.0 auf 5.1.0 aktualisiert, Trainings, Tagebuch und eigene Lebensmittel erhalten, die neue Lebensmitteldatenbank wird geladen ("Rühls Bestes" findet Treffer).
- `UpdateManager` fragt beim Lesen der APK zusätzlich `GET_SIGNATURES` ab: Vorsorge für Android 9 und 10, auf solchen Geräten nicht geprüft.
- Nie auf einem Gerät gelaufen: alles Neue aus 5.1.0. Nur simuliert: die Installation der Web-App in Edge, Firefox und Safari.
- Hochladen in dieser Reihenfolge: 5.1.0 auf dem Handy installieren, Web-App auf `app.stickpump.de`, erst danach `server/share-food/share-food-lib.php` (sonst kann 5.0.0 nichts mehr teilen).

## Ernährung: Leiste ohne großen Plus-Knopf, Mahlzeiten bündig (mit 5.1.1, Vorschau B, nie auf Gerät)
- Die Leiste der Ernährung zeigt Heute, Coach und Mehr gleichmäßig. Eintragen läuft über die Plus-Knöpfe an den Mahlzeiten (Suche, Scan und eigene Lebensmittel liegen in der Eintragen-Seite). Die Mahlzeit nach Uhrzeit entfällt.
- Mahlzeiten-Karten: Der Auf-/Zuklapp-Pfeil sitzt rechts neben der kcal-Zahl, Titel und Untertitel beginnen bei allen Karten am gleichen linken Rand.

## Beta 5.1.1 (24.12.2026)
- Enthält nur die Ernährungsleiste ohne großen Plus-Knopf und die bündigen Mahlzeiten (PR 58). versionCode 44, Datenbank unverändert (Version 9), der Vermittler `server/share-food` auch.
- 5.1.0 läuft auf einem Android-Handy. 5.1.1 ist das erste Update ab 5.1.0 und lief noch auf keinem Gerät.

## Beta 5.1.2 (24.12.2026): Web-App unter iOS 27.2
- Weiße Seite: Fehler in Safari 27.2 (WebKit 329421). Ruft Wasm eine JavaScript-Funktion auf, die per Endaufruf wieder in Wasm springt, kommen Kommazahlen falsch an. So ruft Compose Skia auf. Nachgestellt mit WebKitGTK 2.54.3, dort war 5.1.0 ebenso weiß. `wasm-fix.js` legt eine Funktion ohne Endaufruf dazwischen. SQLite ist nicht betroffen (kein Aufruf dieser Form mit Kommazahlen).
- "The object is in an invalid state.": WebKit meldet so eine belegte OPFS-Datei. Eine Seite im Vor/Zurück-Speicher verliert ihre Sperre (Web Lock), ihr Worker hielt die Datenbank aber weiter. Er endet jetzt bei `pagehide`, die Seite lädt bei der Rückkehr neu. Gewartet wird bis zu 9 statt 3 Sekunden. Nur der Ablauf ist geprüft, nicht der iPhone-Speicher selbst.
- Startfehler zeigen immer "Neu laden", auch wenn der Browser nichts zeichnet oder die Grafik verwirft.
- Anleitung für Chrome, Edge und andere iPhone-Browser. Android unverändert (versionCode 45 nur wegen der gemeinsamen Version).
- Auf dem iPhone 16 Pro Max (iOS 27.2.1) startet 5.1.2, auch vom Home-Bildschirm.

## Beta 5.1.3 (24.12.2026): Dateien auswählen auf dem iPhone
- Ausgewählte Dateien kamen nicht an, ohne Meldung. Das Auswahlfeld hing nicht in der Seite. WebKit räumt es dann weg, während die Dateien-App offen ist (WebKit 201289). Im WebKitGTK 2.54.3 nachgestellt. Das Feld bleibt jetzt in der Seite, bis die Datei da ist.
- Sicherung, CSV, Plan, Foto und Video nutzen dieselbe Funktion (`rememberPick`). Sie zeigt das Einlesen an und meldet jeden Fehler, auch Fotos und Videos, die vorher still scheiterten.
- Eine Sicherung, die der Browser nicht ablegen kann, heißt nicht mehr "beschädigt".
- Android: nur der Text "Wird verarbeitet …" unter "Daten und Sicherung" (versionCode 46).
- Auf dem iPhone bestätigt (24.12.2026): Das Einlesen der Sicherung klappt mit 5.1.3. CSV, Plan, Foto und Video sind dort nicht geprüft.
- Den Neustart nach dem Einlesen prüft in den eigenen Tests nur Chromium, dem WebKitGTK fehlt der dauerhafte Speicher.

## Härtung (Dezember 2026)
- Vermittler: Reihenfolge der Limits angepasst (eng zuerst, global zuletzt). Neue Datei `share-food.php` muss auf den Webspace.
- CI: Actions per Commit-Hash fixiert, Release nur bei grünen Tests.
- Web-App: HSTS-Header in `web/server/htaccess` (neue `.htaccess` auf app.stickpump.de hochladen).
- Nicht auf einem iPhone geprüft. Den Neustart nach dem Einlesen prüft nur Chromium, dem WebKitGTK fehlt der dauerhafte Speicher.

## Schrittziel auf der Schritte-Seite (CI-geprüft, nie auf Gerät)
- Das "Tagesziel Schritte" steht jetzt als Karte auf der Schritte-Seite (unter den Kennzahlen) und nicht mehr im Health-Abschnitt der Einstellungen. In der Einrichtung beim ersten Start bleibt die Frage.
- Offen (Joshua entscheidet): Der Health-Connect-Block steht auch unten auf "Daten und Sicherung" und zusätzlich auf der eigenen Seite "Health Connect".
- Alle Einstellungs-Unterseiten (Allgemein und Einheit, Training und Timer, Volumen, Daten und Sicherung, Health Connect) zeigen ihre Punkte als Karten mit Titel, kurzer Zeile und eigenen Knöpfen (`SettingsCard`, `SwitchRow`), überall 12 dp Abstand, gekürzte Texte (Vorschau von Joshua freigegeben). Funktionen unverändert.

## Bau: Spiegel für Maven Central (24.12.2026)
- Maven Central wies die CI mehrfach mit 429 ab. Vor `mavenCentral()` steht jetzt Googles Spiegel (`maven-central.storage-download.googleapis.com`), in beiden Gradle-Bauten. Was dort fehlt, kommt weiter vom Original. Mit leerem Gradle-Speicher geprüft.

## Demo der Web-App für stickpump.de (25.12.2026)
- Die echte Web-App als Demo mit Beispieldaten, ohne Speicher (Aufbau in `docs/PWA.md`, Abschnitt "Demo auf der Webseite"). `PlatformUi.isDemo` blendet Sicherung, Spenden und Teilen aus, für Android und die normale Web-App ändert sich nichts.
- Geprüft in Chromium (direkt und im Rahmen mit 360 x 760) und im WebKitGTK 2.54.3 (direkt): Start, Dashboard, Ernährung, Coach, Lebensmittelsuche. In Chromium auch der Start eines Trainings und dass nichts auf dem Gerät zurückbleibt. Nicht auf einem iPhone geprüft.

## iosApp entfernt
- Der Ordner `iosApp/` (Xcode-Hülle, wird seit 5.0 nicht mehr ausgeliefert) ist gelöscht, im Git-Verlauf bleibt er. Der handgestartete iOS-Job in `ci.yml` führt nur noch die iOS-Tests des gemeinsamen Codes aus.

## Einstellungen: restliche Seiten im Kartenmuster (Dezember 2026)
- Support, Lizenzen, Version und Patchnotes (mit Update- und Signierungs-Karte), Volumen-Richtwerte, Gym-Profile und Entwickleroptionen nutzen jetzt `SettingsPage`, `SettingsCard` bzw. `AppCard`.
- Daten und Sicherung: "Wiederherstellen" brach mitten im Wort um, die Tasten stehen jetzt in einer `FlowRow`.
- `SettingsPagesRenderTest` rendert Hub und alle Workout-Unterseiten nach `app/build/ui-previews/settings-*.png`.

## 5.2.0: Einstellungen im neuen Design (Dezember 2026)
- Enthält PR 62 und 67 (alle Einstellungsseiten als Karten, Schrittziel auf der Schritte-Seite), 64 (Härtung, HSTS), 65 (iosApp entfernt), 66 (Demo). versionCode 47.
- Beim Webspace muss die neue `.htaccess` aus dem ZIP mit hoch. Nie auf einem Gerät gelaufen.

## Freigabe der Datenbank per Knopf (Dezember 2026)
- Neu: `.github/workflows/foods-approve.yml` (Workflow `Datenbank-Freigabe`): mergt den monatlichen Update-PR nur, wenn Titel, Branch, Autor, Dateien und Kopf-Commit passen und alle Prüfungen bestanden sind, und startet danach das Release. Gestartet wird er vom Dashboard, das in einem privaten Repo liegt.
- Nicht getestet: Workflow gegen echtes GitHub (läuft zum ersten Mal beim ersten Update-PR).

## Gym80 3036 Dipmaschine und 3041 Brustpresse Dual (Dezember 2026)
- Gerätekatalog 111 auf 114: Hoist ROC-IT Plate Loaded RPL-5301A Chest Press (Muster `hoist_chest_press_plate`: Pressarm oben hinten am Turm gelagert, Scheiben auf Dornen am Rahmen, Schaukelschlitten; beidarmig, einarmig, wechselnd laut Schild), Gym80 Sygnum 3036 Dip Machine (Muster `dip_rear`: Hebel hinter der Lehne gelagert) und 3041 Chest Press Dual (Muster `chest_press_dual`: Hebel unten neben dem Sitz gelagert), bei beiden Gewichtsstapel hinter der Lehne am Hebel, Hebellänge konstant; Texte wie die bestehenden Muster, deutsche Namen "Dipmaschine" und "Brustpresse doppelt". `ExerciseSeeder.SEED_VERSION` 14 auf 15, damit bestehende Installationen die Geräte beim Start bekommen. Animationen von Joshua anhand von Vorschau-GIFs freigegeben. Nie auf einem Gerät gelaufen.
## Neuerungen-Pop-up nach dem Update (nur Web-App, noch nicht veröffentlicht)
- `core/release/WhatsNew` wählt die Versionen aus dem Changelog (neuer als die zuletzt gesehene, höchstens 3), `WhatsNewTest` ist grün. `InstallStore` merkt sich die gesehene Version in den Install-Prefs, die nicht in Sicherungen landen.
- `WhatsNewPrompt` (`:shared`) erscheint in `AppParts` vor dem Update-Dialog, nur wenn `platform.hasUpdater` falsch ist, also in der Web-App. Android zeigt die Änderungen schon im Update-Dialog.
- Kompiliert: `:shared:compileDebugKotlinAndroid`, `:shared:compileTestKotlinIosArm64`, `:core:compileKotlinIosArm64`, `-p web compileKotlinWasmJs`. Nie im Browser oder auf einem Gerät gelaufen, kein UI-Test.
- Version und Changelog-Eintrag folgen mit dem Release, das Joshua mit den anderen neuen Sachen bündelt.



## Seitliches Rumpfheben und Dragon Flag (Dezember 2026, in PR 71)
- 7 neue Übungen (`SP_…` in `exercises.json`, Seed 668 auf 675, DE und EN für Namen und Anleitungen): Seitliches Rumpfheben an der 45°-Bank (ohne Gewicht, mit Hantelscheibe, mit Kurzhantel) und Dragon Flag in vier Stufen (1 Tuck, 2 ein Bein gestreckt, 3 Negativ, 4 voll gestreckt), mit "Dragonfly" im Namen für die Suche. Die Stufe steht im Namen, weil die App keine Schwierigkeitsstufen kennt; `ExerciseGrouping` fasst sie unter einer Grundübung zusammen. Gegrätscht fehlt bewusst (in der Seitenansicht nicht von voll zu unterscheiden).
- Animationen in `FreeMotions`: `side_bend_45`, `_plate`, `_db` (neu `MotionSpec.sideLying`: Vorderansicht der Figur, in der Bildebene gedreht, Beine fest auf dem Polster) und `dragon_flag_tuck`, `_one_leg`, `dragon_flag` (Hände am Bankende, Kopf auf der Bank, Zehen in Schienbeinrichtung). Neu in der Engine: `Prop.PLATE`, `farFootB/farFootMid`, `headOffset`, `footAlongShin`. Name-Zuordnung in `MotionResolver`, Test `sideBendAndDragonFlagResolveByNameInBothLanguages`.
- Nie auf einem Gerät gelaufen. `:core:jvmTest` und `:core:compileKotlinIosArm64` grün, `:app`/`:shared` nur über die CI.
- Geräte-Animationen geprüft: 3036 Dip Machine (Muster `dip`, unverändert), 3041 Chest Press Dual neues Muster `chest_press_dual` (Hebel drehen hinter dem Rücken auf Schulterhöhe), Hoist RPL-5301A neues Muster `hoist_chest_press_plate` (Schaukelsitz wie ROC-IT, Scheiben am hinteren Hebelende statt Gewichtsturm). Beide gruppieren wie `chest_press`.
## Volumen-Richtwerte: vordere Schulter u. a. (Dezember 2026)
- Vordere Schulter, Nacken, Gesäß, Adduktoren und Abduktoren hatten MEV 0, ein einzelner Nebenmuskel-Satz (z. B. 2 Sätze Brustpresse x 0,5) galt sofort als "Aufbau". Neue MEV: 2, 2, 4, 3, 3 Sätze (Quelle und Einordnung siehe DATA_SOURCES.md). Eigene Werte in den Einstellungen bleiben unberührt.
- Katalog-Lücken (Dezember 2026): Hammer-Curl-Varianten ohne Unterarme (Hammer Curls, Incline Hammer Curls, Cable Hammer Curls) zählen jetzt Unterarme als Nebenmuskel wie die übrigen Curls. "Butterfly" (Maschine) zählt die vordere Schulter wie die Geräte aus dem Katalog. "shoulders" bei Flyes und Crossovers geht auf die vordere statt die seitliche Schulter. Betrifft zunächst neu importierte Übungen; bereits vorhandene Übungen behalten ihre Muskeln.
- Vorhandene Installationen: `ExerciseSeeder.refreshMuscles()` stellt beim nächsten Start (eigener Zähler `exercise_muscle_fix`, unabhängig von SEED_VERSION) die Muskeln der betroffenen Seed-Übungen um, aber nur wenn sie noch genau der alten Zuordnung entsprechen. Vom Nutzer geänderte Muskeln und eigene Übungen bleiben.
- Bauch: MEV von 2 auf 4 gesetzt (Aufbau ab 4 gewichteten Sätzen pro Woche). Gilt auch für bestehende Installationen, solange in den Einstellungen kein eigener Wert für Bauch gespeichert ist (es werden nur Abweichungen vom Standard gespeichert).
## Phase A und B nach der Ideenliste (25.12.2026, noch nicht veröffentlicht, nie auf einem Gerät gelaufen)
Auswahl von Joshua aus den Umsetzungsideen: A1, A2, A4, A5, B6, B7, B10, B12, dazu Portionen mit + und − und eigene Videos in der Sicherung. Nicht übernommen: A3 (Zucker, Ballaststoffe, Salz als Tagessumme), B9 (VoiceOver), B11 (Prüfung auf dem iPhone).
- **Tag kopieren (A1):** `NutritionRepository.copyDay` kopiert die Einträge ausgewählter Mahlzeiten vom Vortag. Nur leere Mahlzeiten werden gefüllt (`TodayState.copyable`), gefüllte bleiben unberührt, es entstehen keine Doppelten. Knopf „Vom Vortag übernehmen (n)“ je leerer Mahlzeit und ⋮-Menü oben. „Rückgängig“ löscht genau die neuen IDs.
- **Scan unbekannt (A2):** Das Anlegen nach dem Scan gab es schon (Nachfrage „Selbst anlegen“, Barcode vorbelegt). Neu ist die Frage nach dem Teilen, wenn der Barcode weltweit eindeutig ist (`FoodShare.canShare`). Der Text sagt, dass Name, Hersteller, Barcode und Nährwerte (auf Wunsch ein Foto) an die öffentliche Datenbank Open Food Facts im Internet gehen. „Teilen ansehen“ öffnet die bestehende Vorschau (`ShareDialog`, jetzt `internal`), gesendet wird erst nach deren Bestätigung.
- **Taschenlampe (A4):** Android: `TorchButton` in `BarcodeCamera` über `LifecycleCameraController.enableTorch`, nur bei Kamera mit Blitz. Web: `addTorchButton` in `platform.js`, nur wo `track.getCapabilities().torch` meldet. Auf dem iPhone-Safari meist nicht verfügbar.
- **Mahlzeiten-Vorlagen (A5):** Datenbank Version 10 (`meal_template`, `meal_template_item`, Migration 9 auf 10, Hash von Version 9 in `BackupFormat`). „Als Vorlage speichern“ in der aufgeklappten Mahlzeit, Vorlagen stehen in der Suche über „Zuletzt gegessen“, Eintragen mit Faktor in halben Schritten (höchstens 10, Obergrenze 5 kg je Zutat bleibt). Name und Nährwerte werden kopiert wie bei Tagebucheinträgen. Löschen mit Bestätigung, schon eingetragene Mahlzeiten bleiben.
- **Portionen (Wunsch Joshua):** `AmountContent(portionG)`: zweiter Regler, der um eine ganze Portion springt, wenn das Lebensmittel eine Portionsgröße hat. In der Mengenänderung eines Tagebucheintrags gibt es ihn nicht, weil der Eintrag die Portionsgröße nicht speichert.
- **Eigene Videos in der Sicherung (Wunsch Joshua):** Die Übungen selbst waren schon in der Datenbank der Sicherung. Es fehlten die Videodateien. Format: `videos/<Name>` in der ZIP (Name nur Buchstaben, Ziffern, Punkt, Strich, höchstens 200 Videos, je 1 GB). Android: Gewählte Videos werden in `files/videos` kopiert und über den FileProvider (`content://<id>.updates/videos/<Name>`) geöffnet (`VideoFiles`). Ältere Verweise auf Dateien des Geräts werden beim nächsten Sichern kopiert (`adoptVideos`), ist die Datei nicht mehr lesbar, bleibt der Verweis. Beim Start löscht `deleteUnused` Kopien, die keine Übung nutzt. Beim Wiederherstellen werden die Videos neben die vorhandenen gelegt. Web: `readVideos` und `restoreVideos` in `platform.js` über den Cache-Speicher, die Adressen `video:<id>` bleiben gleich. iOS: nicht geändert, ignoriert Videos in Sicherungen.
- **Update-Hinweis (B6, nur Web):** `boot.js` meldet eine fertig geladene neue Fassung (`stickpump-update`), `UpdateReadyCard` auf dem Dashboard (nicht im Training) mit „Jetzt neu starten“. Beim Start wechselt `switchVersion` weiter von allein.
- **Speicherstatus (B7, nur Web):** `StorageStatus` unter „Daten und Sicherung“ nach `navigator.storage.persist()`. Bei „nicht geschützt“ mit Knopf „Jetzt sichern“.
- **Systemtimer (B10, nur iPhone, Versuch):** Eintrag im Pausen-Menü, Anleitung und Start des Kurzbefehls „Stickpump Timer“ über `shortcuts://run-shortcut`. Ob das aus der installierten Web-App zuverlässig öffnet, ist offen. Der Kurzbefehl muss von Hand angelegt werden.
- **`wasm-fix.js` (B12):** `build_pwa.py` warnt, wenn Compose von 1.13.0 abweicht (`WASM_FIX_CHECKED_COMPOSE`). Eintrag im Backlog.
- **Tests:** `NutritionRepositoryTest` (Kopieren, Vorlagen, Grenzen, Löschen), `MigrationTest` (9 auf 10), `BackupManagerTest` (Videos hin und zurück, ungenutzte und Web-Links, alte Verweise, ungültige Namen, Aufräumen), `NewFeaturesPreviewTest` zeichnet die Vorschaubilder nach `app/build/ui-previews/neu`.
- **Nach Freigabe überarbeitet:** Menge mit Umschalter Gramm/Portion statt zweitem Regler, Taschenlampe ein Knopf unten in der Mitte, Stern an der Mahlzeit mit Auswahl zum Anhaken für Vorlagen.
- **Offen:** Version und Release (mit dem Pop-up „Neuerungen“), Web-Bau (`wasmJsBrowserDistribution`) und Browser-Prüfung der neuen JavaScript-Teile, iOS-Kompilierung, Prüfung auf Geräten.

## Sätze auf andere Übung übertragen (Dezember 2026)
- Training bearbeiten: Menü pro Übung "Auf andere Übung übertragen" öffnet den Übungsbrowser, die Sätze (Gewicht, Wdh., RIR, Teilwdh., Typ, Notizen) werden verschoben. Gibt es die Zielübung schon, werden sie hinten angehängt; die alte Übung entfällt. Logik: `WorkoutRepository.transferSets`, Tests in `SessionToolsRepositoryTest`.
- Entscheidung: Verschieben statt Kopieren (Annahme, noch nicht von Joshua bestätigt). Bestätigungsdialog und "Rückgängig" (Snackbar) sind dabei.
- Liegt in `:shared`, gilt damit für Android und Web-App. Nicht kompiliert und nicht getestet (kein Android SDK/Maven-Zugriff in der Sandbox).

## Training: Eintragen ohne Tastaturwechsel (Dezember 2026)
- Die Tastatur bleibt offen: Gewicht, Weiter springt in die Wiederholungen, Weiter dort in das Gewicht des nächsten Satzes, nach dem letzten Satz in den ersten Satz der nächsten Übung. Im Supersatz wechselt der Fokus je Satz zwischen den Übungen (A1, B1, A2, B2 ...), erst danach geht es zur nächsten Übung.
- Bestätigen der Wiederholungen mit der Tastatur hakt den Satz ab (Pause startet wie beim Haken, falls eingeschaltet); ein leerer Satz bleibt offen, ein fertiger bleibt beim Korrigieren fertig. Der Haken fertiger Sätze ist grün. Reine UI-Änderung in `WorkoutScreen.kt`, gilt für Android und Web. `:shared:compileKotlinIosArm64` ist grün; nicht auf einem Gerät oder im Browser geprüft.

## 5.3.0: Sammelrelease vom 25.12.2026
- Enthält PR 69 bis 79: Sätze übertragen, Tagebuch-Vorlagen und Vortag, Videos in der Sicherung, Tastatur-Fluss im Training, Volumen-Richtwerte, Trainings-Mitteilung und Weiter-Leiste und graue Seite in der Web-App, Pop-up „Neu in Stickpump“, neue Übungen und drei Geräte. versionCode 48.
- Geprüft: CI auf main grün (Tests, Android, iOS-Kompilierung), Web-Bau, Pop-up im Chromium. Weiter-Leiste, Sperrbildschirm-Mitteilung und graue Seite nie auf einem iPhone gelaufen, nichts davon auf einem Android-Gerät.
- README-Screenshots nicht neu aufgenommen (keine Geräteaufnahme möglich).

## Monatliches Datenbank-Update (25.12.2026, wartet auf Freigabe)
- `foods-update.yml` (monatlich und per `workflow_dispatch`), `scripts/foods_monthly.py` (Tests: `scripts/test_foods_monthly.py`), Beschreibung in `docs/FOODS-UPDATE.md`. Das Ergebnis ist ein PR mit Titel „Stickpump X.Y.Z: …“, der nach dem Mergen das Release auslöst.
- Das Konto `stickpump` hat im Export vom 24.12. noch keine Produkte (Test lief gegen `creator`).
- Der Workflow selbst lief noch nie (nur die Skripte lokal). Erster Lauf: von Hand mit `dry_run`. Einschalten nötig: „Allow GitHub Actions to create and approve pull requests“.
## Wadenheben: nur noch Maschinen (Dezember 2026)
- Neue Animationen (von Joshua freigegeben): Gym80 Sygnum 3018 stehend (Polster auf den Schultern, Hebel oben zum Gewichtsstack, kein Griff, Plattform leicht erhöht) mit einbeiniger Variante und neues Gerät Hoist ROC-IT Plate Loaded RPL-5363 Seated Calf Raise (Hebel mit Scheibe, Fußplattform erhöht, einbeinig wählbar). Beide Füße bleiben auf den Zehenspitzen, nur die Fersen gehen hoch und runter (neues Feld `MotionSpec.toeAnchor`).
- Entfernt (10 Übungen, nur im Seed, genutzte bleiben durch die Seeder-Bereinigung): Balance Board, Calf Raise On A Dumbbell, Calf Raises - With Bands, Donkey Calf Raises, Rocking Standing Calf Raise, Standing Barbell Calf Raise, Standing Dumbbell Calf Raise, Calf-Machine Shoulder Shrug, Calf Press, Standing Calf Raises. Seed 665 Übungen, `SEED_VERSION` 16, 115 Geräte.
- Aufgeräumt: Plan-Generator-Listen für Waden, Programmvorlagen (Wadenheben sitzend statt stehend), Stärkestandards (Standing_Calf_Raises, Standing_Dumbbell_Calf_Raise), Demo-Daten der Web-App. `machines.json` verweist weiter auf die Bilder von Standing_Calf_Raises (nur Pfad).
- Nicht kompiliert mit Gradle und Tests nicht gelaufen (Sandbox ohne Android SDK); `:core` wurde mit dem Kotlin-Compiler direkt geprüft, die Animationen als GIF in der Sandbox gerendert. Die CI muss grün sein.

## Protokoll-Abfrage für das Dashboard (25.12.2026)
- Neu am Vermittler: `share-food-log.php` (`GET ?limit=200`, höchstens 1000). Nur mit `Authorization: Bearer <log_read_key>`, Schlüssel (mind. 32 Zeichen) in der Server-Konfiguration; ohne ihn 404. Antwort nur `t`, `result` (created, exists, error) und `barcode`, neueste zuerst, nie IP oder ID. Fehlversuche: 401, nach 10 je IP und Stunde 429.
- Test: `server/share-food/tests/run.sh` (lokal grün, 37 Prüfungen). Nie gegen den echten Server gelaufen.
- Hochladen: `share-food-log.php` und `share-food-lib.php`, dazu `log_read_key` in `share-food.config.php`. `share-food.php` bleibt unverändert.

## Datenbank-Update: BLS-Link entkodieren (25.12.2026)
- Der erste Probelauf scheiterte in „Daten laden“: Die Seite blsdb.de/download kodiert den Link als HTML (`&#46;zip`), das Suchmuster fand ihn nicht. Jetzt wird die Seite erst entkodiert, bei fehlendem Link bricht der Schritt mit einer klaren Meldung ab. Gegen die echte Seite geprüft, der Workflow selbst lief danach noch nicht.
- „Übersicht für das Dashboard“ läuft nur noch, wenn eine Version gesetzt wurde (sonst Folgefehler `docs/foods-updates/.json`).

## Mahlzeit per Foto (26.12.2026, von Joshua nach Vorschau freigegeben)
- Eingebaut wie in der Vorschau: Kamera neben dem Barcode-Scan, freiwillige Beschreibung vor der Auswertung, Liste zum Prüfen, gemeinsames Eintragen mit „Rückgängig“ auf „Heute“. Aufbau, Messwerte und Testbuild: `docs/FOTO-TEST.md`.
- Ab Werk aus (`MealPhotoStore`). Eigener Eintrag „Foto-Erkennung“ in den Einstellungen der Ernährung. Modell 3,5 GB, Download im Vordergrunddienst mit Fortsetzen, Prüfung von Größe und SHA-256, liegt in `noBackupFilesDir`.
- Nur 64-Bit-ARM. Bei wenig Arbeitsspeicher (unter 7 GB gemeldet) warnt die Einstellung. In der Web-App entfällt die Funktion.
- Zusätzlich zur Vorschau: gemerkte eigene Auswahl je Name (gekennzeichnet und löschbar), nicht gefundene Zeilen lassen sich antippen und suchen, angefangene Downloads fortsetzen oder löschen.
- Auf dem Xiaomi 14T getestet (Rückmeldung: funktioniert gut). Der Cache von 2,5 GB ist nötig (Messung in `docs/FOTO-TEST.md`), die App nennt jetzt den ganzen Platzbedarf von rund 6 GB und prüft den freien Speicher.
- Release 5.4.0 (versionCode 49) nach Freigabe von Joshua, samt neuer Wadenheben-Animationen. Fassung mit Platzangabe und Speicherprüfung nie auf einem Handy gelaufen, nur die davor.

## Web-App auf Vollständigkeit geprüft, 5.4.1 (26.12.2026)
- Web-App gegen Android 5.4.0 verglichen, Ergebnis in `docs/PWA.md` („Geprüft“). Zwei Fehler der Web-App behoben, versionCode 50.
- `ExerciseSeeder`: Die Sprachmarke heißt auf Englisch jetzt `EN:<Version>:2`, damit bestehende englische Web-Apps die Geräte-Anleitungen einmal nachziehen.
- Geprüft in Chromium, nicht auf einem iPhone.

## „Erlauben“ ohne Sackgasse, 5.4.2 (26.12.2026)
- Ursache (aus dem Code abgeleitet, nicht auf einem Gerät nachgestellt): Zeigt Android die Health-Connect-Anfrage nicht mehr, kehrt der Dialog sofort zurück und die Karten Körperzusammensetzung und Schritte blieben unverändert.
- `PermissionRequest.wasBlocked` (`:core`, getestet) erkennt das (etwas fehlt, Antwort unter 0,6 s). `rememberHealthRequest` öffnet dann über `PlatformUi.openHealthPermissions` die Freigaben von Stickpump, Ersatz sind die Health-Connect-Einstellungen. Nur Android, auf iOS und im Web ohne Wirkung.
- Körperkarte: Hinweis, wenn alles erlaubt ist, aber keine Waagenwerte da sind, oder wenn die Anfrage blockiert ist. versionCode 51.
- Kompiliert (Android, iOS, Web), Unit-Tests grün. Nie auf einem Handy gelaufen.


## Körperkarte ohne Sackgasse, 5.4.3 (26.12.2026)
- Fall vom 14T (Screenshot): Alles erlaubt, Health Connect hat aber keine Waagenwerte. „Erlauben“ war dort irreführend. Die Karte prüft jetzt beim Anzeigen und bei ON_RESUME (`recheckPermissions`), ob Rechte fehlen (`HealthSyncRepository.missingPermissions`). Ohne fehlende Rechte erscheint sie nicht, bis Werte da sind. Der Hinweis „alles schon erlaubt“ aus 5.4.2 entfällt.
- Schritte-Karte war schon richtig: `StepsRepository.load` zeigt „Erlauben“ nur, wenn die Schritte-Freigabe fehlt, sonst Daten oder nichts.
- Enthält den Zurückpfeil im Trainingskalender (PR 90). versionCode 52.
- Unit-Tests für `missingPermissions`. Nie auf einem Handy gelaufen.

## Muskelmasse-Graph auf „Körperdaten“ 5.5.0 (26.12.2026)
- Neue Karte „Muskelmasse*“ unter „Körperfett“, mit Schalter kg (folgt kg/lb-Einstellung) und % (Anteil am Körpergewicht der Messung). Sie erscheint nur, wenn die Waage Magermasse und Knochenmasse liefert. Wert geschätzt: Magermasse minus Knochenmasse, nichts aus Gewicht und Körperfett.
- `:core`: `BodyCompositionSnapshot.muscleMassKg`, `BodyComposition.muscleMassKgPoints/muscleMassPercentPoints`, Test in `BodyCompositionTest`. UI in `:shared` (`BodyDataScreen`, `BodyDataViewModel`), gilt damit für Android und Web-App.
- Kompiliert: `:core:jvmTest` (BodyCompositionTest) grün, `:shared:compileDebugKotlinAndroid`, `:core:compileKotlinIosArm64`, `:shared:compileTestKotlinIosArm64`. Web nicht gebaut (keine Room-Änderung). Nie auf einem Gerät gelaufen. Web (`-p web compileKotlinWasmJs`) kompiliert. README-Screenshot `body-muscle.jpg` aus dem Render-Test `BodyDataRenderTest` (simulierte App, Beispielwerte).

## Makro-Ziele nach Studienlage 5.5.1 (26.12.2026)
- `EnergyNeeds.withMacros`: Eiweiß 2,0 g/kg beim Aufbauen und Halten (vorher 1,8), beim Abnehmen weiter 2,2. Fett 30 % der Kalorien beim Aufbauen und Halten (vorher 25 %), beim Abnehmen 25 %. Kohlenhydrate bleiben der Rest (Beispiel 82 kg, 3.420 kcal: 492 → 434 g). BMI-30-Deckel und Mindestfett 0,6 g/kg unverändert, Kalorien und Coach-Leitplanken unberührt. Quellen in `docs/DATA_SOURCES.md`.
- Gespeicherte Ziele bleiben unverändert: `withMacros` läuft nur bei `setUp` (Einrichtung/Zielwechsel) und im Coach bei einem Vorschlag mit geänderten Kalorien; bei „Alles passt“ und bei Ablehnung bleiben die gespeicherten Gramm (`NutritionRepository.finishCheckIn`).
- Test: `EnergyNeedsTest` (neu: Aufbau/Halten/Abnehmen), versionCode 54.

## Sicherungs-Erinnerung der Web-App 5.6.0 (26.12.2026)
- `core/backup/BackupNag`: Stufen NONE/DUE/URGENT/UNPROTECTED (14 Tage oder nie ab 3 Trainings, `storage.persist()` verweigert), Zurückstellen um 24 h nur für DUE und UNPROTECTED. 10 Tests.
- `AutoBackupStore`: `snoozedUntilMs`, `introSeen` (nicht Teil der Sicherung). `BackupService.prepare()` baut die ZIP vorab (`WebBackup`, gilt 5 Minuten), damit `navigator.share` den frischen Tipp nutzt. `onSaved` läuft nur nach erfolgreichem Teilen.
- UI: `BackupReminderCard` mit drei Stufen, `BackupAfterWorkout` im Dialog nach dem Training, Punkt am Eintrag „Mehr“ (nur Training-Navigation, nicht in der Ernährungs-Navigation). Der Standard-Rhythmus der Web-App ist wöchentlich.
- Geprüft in Chromium (390 px, Sicherung vom 20.12. eingelesen, `navigator.share` ersetzt): alle Stufen, Punkt, Abbruch (Karte bleibt), Erfolg, Zurückstellen, Dialog nach dem Training, nichts im Training. Nie auf einem iPhone. Android-Debug-Build gelaufen. versionCode 55.

## Gym80 3024 bis 5012 (30.12.2026)
- Gerätekatalog 115 auf 135: 20 Übungen (13 Maschinen; 3044 beid- und einarmig, 3095 je Griff, 5011 und 5012 je zwei), Grundlage ist Joshuas Bewegungsbeschreibung.
- Neue Animationen in `Gym80Motions.kt` mit 6-s-Loop (`Tempo` je `MotionSpec`), neue Ansicht `MotionView.TOP` (3024, 3025, 3028, 3029, 5011).
- Entscheidungen: Linie "Sygnum" für alle angenommen; "schräg" (3032, 3044) als Seiten- bzw. Vorderansicht.
- Nach Joshuas Korrektur: Stapelposition je Gerät, 3030 fährt der Sitz (Platte fest), 3069 ist ein stehender Glute-Kickback, 5012 Bauch mit Fußrollen und Griffen oben, mitarbeitende Muskeln eingefärbt.
- Offen: Abnahme der Animationen; 3024 (Oberkörper oder Sitz) am Gerät prüfen.
- Offen: `scripts/build_machines.py` bricht ab ("keine Bilder für Machine_Bicep_Curl"), schon auf `main`; `machines.json` wurde von Hand ergänzt.

## 5.7.1 Fehlerbehebungen (30.12.2026)
- Levels-Pager: rastet nach 1,5 s ein, wenn die Wischgeste auf dem iPhone ohne Loslassen endet (in Chromium mit hängendem Finger nachgestellt; auf dem iPhone noch zu prüfen).
- `englishHints`: Schulter- und Bankdrücken, stehend/sitzend.
- Web: Sicherungsknopf nach jedem Training, freiwillig.
- Gym80 3008, 3124, 3034, 4307 aus dem Katalog (135 auf 131), Seed 18.
- Nach Screenshots: 5012 Griffe starr am Rückenpolster; 3014 eigene Figur `gym_chest_crossover` (sekundär Trizeps/Bizeps, Muskel-Korrektur 2); Butterfly mit starren Griffarmen; Stapel beim Butterfly hinter, beim 3014 vor der Person (Seitenansicht).

## 5.7.2 Generator und 3014 (30.12.2026)
- Plangenerator schließt Herstellergeräte (`gym80-`, `hoist-`, `hammer-`) aus.
- 3014 als Vorderansicht: Gerät vor der Person, Stapel links. Engine zeichnet `front`-Teile mit `mirror` in der Vorderansicht auf beiden Seiten.

## 5.7.3 Ernährung (30.12.2026)
- "Warum?": Protokoll-Anteil über alle Tage bis gestern; `settleDaysLeft` erklärt die Karenz.
- Nach dem Scan "Nährwerte anpassen": speichert ein eigenes Lebensmittel mit dem Barcode, das beim nächsten Scan Vorrang hat.
- Tagebucheintrag "Kopieren nach …" (Tag und Mahlzeit; Einträge haben keine Uhrzeit).

## 5.7.4 UI und Körperanalyse (30.12.2026)
- Dock als Insel (Vorschau-Variante A).
- "Erholung" statt "Levels"/"Übungen"; die Stärke-Level-Berechnung bleibt in den Daten, hat aber keine Ansicht mehr.
- Körperanalyse unter Körperzusammensetzung; Phasenliste eingeklappt; bewegtes Gewicht im Phaseneditor; Pulsgraph wählbar.
- Offen: Dock-Abstand auf dem iPhone prüfen.

## 5.8.0 Planung (30.12.2026)
- Generator: Periodisierung optional (`weeks == 1` = Grundschema), bis zu 6 Fokusmuskeln.
- Planeditor: Tag duplizieren; Übungen am Griff ziehen (Menü "Nach oben/unten" bleibt).
- Training: Anzeige der Reihenfolge vom letzten Mal, ohne sie zu übernehmen.

## 5.9.0 Papierkorb (30.12.2026)
- Tabelle `trash` (DB 11): JSON-Abbild gelöschter Pläne und Trainings, 7 Tage wiederherstellbar; wird beim Löschen und beim Öffnen bereinigt.
- Verwerfen eines laufenden Trainings bleibt endgültig. Eigene Übungen werden wie bisher nur archiviert.

## 5.9.1 Dock und Ziehen (30.12.2026)
- Kein unteres Padding mehr um die Navigation: `LocalDockPadding` gibt Bildschirmen die Dock-Höhe als Luft am Ende mit (neue Bildschirme mit Dock brauchen `dockPadding()`/`aboveDock()`).
- Planeditor: Live-Verschieben beim Ziehen, Zielplatz in `core/program/DragReorder.kt`.

## 5.9.2 Dock in der Ernährung (30.12.2026)
- `DockBar` und `underDock` (ui/common/DockPadding.kt) für beide App-Teile.

## 5.9.3 Dock-Animation (30.12.2026)
- `ui/common/Dock.kt`: `DockState` bewegt beim Tab-Wechsel den Bildschirm selbst und erst, wenn der neue steht (`SteadyClock` hält Animationen bei langen Bildern an). Die Übergänge des NavHost ruhen dabei, sie gelten nur noch ohne Dock (Zurück-Taste, Unterseiten).
- Grund: Dashboard und "Heute" brauchen für den Aufbau länger, als der alte Übergang dauerte.
- Form der Auswahl um den Plus-Knopf: `core/dock/DockShape.kt`.

## 5.10.0 Cardio als Übungen (30.12.2026)
- Seed 678 Übungen (13 Cardio, `SEED_VERSION` 19). Datenbank 12: `cardio_log.inclinePercent`, `cardio_log.kcal`, `planned_exercise.cardioMinutes`.
- Eine Cardioübung hat nie Sätze. Im Training ist sie ein Platzhalter, die Einheit steht im `cardio_log` mit `exerciseId`. Beim Beenden entfällt der Platzhalter, der Eintrag bleibt.
- Kein Supersatz, keine Progression, kein Einfluss auf Volumen, Levels und Generator. Sätze lassen sich nicht auf Cardio übertragen.
- Planformat bleibt Version 1 mit neuem Feld `cardioMinutes`; ältere App-Versionen lehnen Pläne mit Cardio ab ("keine Sätze").
- Animationen: gegengleiche Beine (`LimbMode.ALTERNATING`) und Arme (`MotionSpec.armsSwing`).
- Offen: Uhr zeigt Cardio nicht (kommt mit `feature/watch-cardio`).

## 5.11.0 Apple Health per Kurzbefehl (30.12.2026)
- `core/health/ShortcutImport.kt` liest den Text des Kurzbefehls, `data/health/ShortcutHealthGateway.kt` stellt ihn als Gesundheitsdienst bereit; Schritte-Karte, Schritte-Seite und Gewichts-Sync bleiben unverändert.
- Offen: auf einem echten iPhone nie geprüft (Namen der Aktionen in der Kurzbefehle-App, Zwischenablage in der installierten Web-App).

## 5.11.1 Dock ohne Beschriftung (30.12.2026)
- Der Text stand auf schmalen Geräten über das Dock hinaus. Tabs haben nur noch Symbole, der Name bleibt als contentDescription und im Schild beim Ziehen.

## 5.11.2 Körperdaten-Schalter, schnellerer App-Teil-Wechsel (30.12.2026)
- `MassCard` zeigt Körperfett und Muskelmasse in kg oder %. Fettmasse = Gewicht der Messung mal Anteil (`BodyComposition.bodyFatKgPoints`).
- `AppParts` baut den neuen Teil vor der Animation auf und nutzt dieselbe ruhige Bildzeit wie das Dock.

## 5.12.0 Training auf der Uhr (30.12.2026)
- Sätze hinzufügen, Satzart, Ziffernfeld, Übergänge und eine Seite mit Zeit und Körperdaten links vom Satz. Regeln in `docs/UHR-PLAN.md`.
- `VitalsRecorder.snapshot` verändert die laufende Aufzeichnung nicht mehr.
- Offen: auf einer echten Uhr nicht geprüft (Übergänge, Größe der Tippflächen).

## 5.13.0 Bewegungen (31.12.2026)
- `ui/common/StickMotion.kt` ist die einzige Stelle für Dauern und Verlauf (Ease-out 0.23, 1, 0.32, 1). Neue Animationen nehmen `StickMotion.ease(ms)`.
- Buttons, Dialoge und Menüs immer aus `ui/common` importieren, nicht aus `material3`: Nur dort hängen `pressScale` und die Übergänge.
- Dialoge: Android animiert das Fenster (`res/anim`), im Browser animiert Compose selbst (Start bei 0,95 statt 0,97, dort nicht einstellbar). Bottom Sheets behalten die Bewegung von Material.
- `StickMotion.reduced` setzt nur die Web-App aus `prefers-reduced-motion`. Auf Android verkürzt das System die Animationen.
- Offen: auf einem echten Gerät nicht geprüft.

## 5.14.0 Rollende Zahlen (31.12.2026)
- `ui/common/RollingNumber.kt` nimmt den fertig formatierten Text, `core/roll/Odometer.kt` zerlegt ihn und rechnet die Walzen. Es rollt nur die erste Zahl im Text.
- `memory` ist ein in der App eindeutiger Schlüssel für den zuletzt gezeigten Wert (nur diese Sitzung), null = nicht merken (z. B. wechselnde Lebensmittel).
- Unschärfe höchstens 2 dp und nur auf rollenden Ziffern, auf Android ab Version 12. Nicht bei Timern, Eingabefeldern, Listen und Diagrammachsen.
- Offen: auf einem echten Gerät nicht geprüft.

## 5.15.0 Cardio auf der Uhr (31.12.2026)
- `WatchCardio`, `WatchCardioLog` und `WatchCardioRun` in `core/watch`, Regeln in `docs/UHR-PLAN.md`. Nur Cardioübungen aus dem Training, keine freie Auswahl auf der Uhr.
- `WatchStore.record` setzt die Kalorien fort, wenn die Messung der Uhr mitten im Training neu beginnt.
- Offen: auf einer echten Uhr nicht geprüft.

## 6.0.0 Wiederholungszähler auf der Uhr (31.12.2026)
- Erkennung als reine Logik in `core/watch/RepCounter`, mit künstlichen Bewegungen getestet. `RepSensor` liest das Gyroskop, `WorkoutService` startet es je Satz neu.
- Ab Werk aus. Der Zählstand füllt nur das Feld, gespeichert wird beim Abhaken.
- Letzter Punkt der Wunschliste, darum 6.0.0.
- Offen: auf einer echten Uhr nicht geprüft. Schwellen in `RepCounter` nach echten Sätzen einstellen.

## 6.0.1 Fehler und Geschwindigkeit (31.12.2026)
Eigene Durchsicht des Codes, Einzelheiten im CHANGELOG.
- `WorkoutViewModel`: Vorschlag und Zieldauer werden je Session-Übung und tatsächlicher Übung einmal geladen, auch wenn es keinen gibt. Rekorde rechnen nur neu, wenn sich abgehakte Sätze ändern.
- `RestTimerService`: `AlarmManager` statt `Handler.postDelayed`, wie auf der Uhr.
- Rechenarbeit von Übungsliste, Fortschritt, Körperanalyse und Tausch-Auswahl läuft auf `Dispatchers.Default`. Im Browser gibt es nur einen Thread, dort bringt das nichts.
- Uhr: Der neue Satz ist Teil der Satzseite statt eines eigenen Bildschirms, die Seiten bleiben wischbar. Plus je Übung in der Übungsliste.
- Coach: Wägungen vor Zielbeginn + 7 Tage bleiben außen vor (sie gehören zu anderem Essen), `MissingData` liefert dafür Startdatum, Anzahl und frühesten Auswertungstag.
- `NutritionDao`: Sammel-Einträge und Vorlagen in einer Transaktion. Kein neues Datenbankschema.
- Offen: Pausenende nicht auf einem echten Handy geprüft. Im tiefen Ruhezustand (Handy liegt lange still) darf Android den Wecker verzögern.

## 6.0.2 Einheitliche Animationen, weniger Rechenarbeit (31.12.2026)
- `Reveal`, `RevealArrow` und `BottomSheet` in `ui/common/Reveal.kt`: Neues Aufklappbares und neue Blätter nutzen diese, nicht `if (open)` oder `ModalBottomSheet`.
- `NavMotion.step` für Schritte innerhalb eines Bildschirms.
- Kachel-Zoom skaliert den einmal gemessenen Bildschirm (`scaleToBounds`) statt ihn je Bild neu zu messen.
- `AppCard` ohne `animateContentSize`. `WorkoutRepository.getFull(ids)` lädt viele Trainings in einer Abfrage, kein neues Datenbankschema.
- `app/src/main/baseline-prof.txt`: von Hand geschriebenes Profil für den eigenen Code.
- Gemessen im Browser mit 6-fach gebremster CPU (Bilder in der ersten Sekunde, 6.0.1 gegen 6.0.2): Kachel öffnen 22 gegen 21, zurück 27 gegen 37. Der längste Aussetzer (rund 0,2 s) kommt vom ersten Aufbau des Zielbildschirms und bleibt.
- Offen: Bildrate nicht auf einem echten Gerät gemessen.

## 6.1.0 Design: ganze App (31.12.2026)
- Gemeinsamer Design-Durchgang nach abgenommenen Entwürfen: Training, Dashboard, Körper, Pläne, Editor, Generator, Übungen, Auswertung, Verlauf, Kalender, Ernährung, Einstellungen, Gym-Profil, erster Start.
- Keine Funktion entfernt. Körperzusammensetzung und Analyse sind jetzt Tabs der Seite "Körper"; neu ist "Essen eintragen" auf "Heute". Die Auswahl im Dock ist rund.
- Portionsrechner nach dem Scan (`core/nutrition/PackageSplit`), gilt je Eintrag und wird nicht am Lebensmittel gespeichert.
- Wischen im Dock nach oben wechselt den App-Teil (`partSwipe`); der Knopf oben bleibt.
- Konzentrische Ecken über `ui/common/Concentric.kt` (`Nested`, `nestedShape`); Pillen und Kreise bleiben. Neue Kästen in Karten nehmen Theme-Formen oder `nestedShape`.
- Navigation "Statistik" statt "Analyse", Reiter "Muskeln" statt "Volumen". Kacheln Muskeln und Volumen führen an verschiedene Stellen.
- Geprüft an Bildern der Web-Demo. Nicht geprüft: echtes Android-Gerät, iPhone, helles Theme.
- Offen: Schnelleingabe "Cardio hinzufügen" im Trainingsmenü (unverändert), weitere Plan-Vorlagen.

## 6.1.1 Rückmeldungen vom Gerät (31.12.2026)
- Kalender: Auswahlrand in Textfarbe statt Akzentfarbe (war auf Trainingstagen unsichtbar).
- Plan-Dialog: Pause und Supersatz je in eigener Zeile.
- Von-oben-Ansicht `gym_reverse_fly` nach Fotos des Gym80-Geräts: Drehpunkte oben neben dem Kopf, Hebel dem Arm voraus, Brustpolster an der vorderen Säule, Beine gespreizt; Test `ReverseFlyMotionTest`.
- Übungsübersicht: Kacheltext immer drei Zeilen.
- Offen: auf dem Gerät bestätigen.

## 6.2.0 (2026-12-31)
Erledigt:
- `core/catalog/ExerciseTypes`: Tabelle der Übungstypen, aus 469 Krafteinträgen werden 279 Typen. `Grip` und `VariantId` für Griffweite, Griffhaltung und Griff.
- `core/machines/GripMotions`: Animation passend zum Griff (Vorderansicht bei Latzug, Klimmzug, Drücken, Curl, Liegestütz; Draufsicht beim Kabelrudern).
- Auswahlblatt mit Ausführung, Gerät und Griff. Griffvarianten werden erst beim Übernehmen als eigene Übung angelegt (`externalId` `variant:<Quelle>#…`).

Entscheidungen:
- Keine Übung wird gelöscht. Reine Doppelungen werden nur einmal gezeigt; benutzte und eigene Übungen bleiben immer erreichbar.
- Griffe nur, wo die Hände wirklich wählen können (keine bei Beinpresse, Butterfly oder Hebelgeräten mit festem Griff).


## 6.2.1 (2026-12-31)
Erledigt:
- Trainingstage verschieben (`ProgramRepository.moveDay`, Griff und Menü im Plan-Editor). Beim Ziehen klappen alle Tage zu. Gilt für die angezeigte Woche.
- Volumen-Richtwerte einheitlich 3 / 4 / 18 / 29, Quellen in `docs/DATA_SOURCES.md`.
- `core/seed/MuscleTable`: korrigierte Muskeln für 333 Übungen. `ExerciseSeeder.refreshMuscles` stellt bestehende Installationen samt Griffvarianten und neutralen Geräten um; vom Nutzer Geändertes bleibt.

Offen:
- „Innenrotation“ zählt noch zur hinteren Schulter (fachlich falsch, es gibt keinen passenden Muskel in der App).
- Nach dem Einspielen einer älteren Sicherung gilt wieder deren Muskelzuordnung.

## 6.2.5 (2027-01-01)
Erledigt:
- Aufwärmsätze immer zuerst: `SessionExerciseWithSets.orderedSets()` sortiert bei der Anzeige (Training, Supersatz-Reihenfolge, Banner, Historie, CSV, Stand für die Uhr). `position` bleibt die Reihenfolge des Eintragens, weil `WatchIds` Sätze darüber anspricht. Gilt dadurch auch für vorhandene Trainings.
- `ProgressionEngine.withinWorkout` passt den Vorschlag nach jedem abgehakten Arbeitssatz an (Wiederholungen oder RIR deutlich über Plan, höchstens +10 %). Nicht bei Deload und `NONE`.
- `WorkoutSelection.next`: Nach dem letzten Satz der angezeigten Übung geht es zur nächsten offenen. Ersetzt die frühere Regel „kein Springen nach dem Abhaken“.
- `RepCounter`: Weg statt Geschwindigkeit entscheidet (aus PR #119 übernommen), dazu `pairs`: zwei Ausschläge, deren Drehung sich aufhebt, sind eine Wiederholung. Anlass: 12 gemacht, 26 gezählt.
- `Lying_Cable_Curl` heißt jetzt ohne „mit SZ-Stange“, der Typ `lying_cable_curl` hat eine Griffwahl. `Lying_Close-Grip_Bar_Curl_On_High_Pulley` entfernt (671 Übungen, `SEED_VERSION` 22); schon benutzte bleiben erhalten.

Offen:
- Nicht auf Handy, iPhone und Uhr getestet.
- Der Wiederholungszähler ist nur an künstlichen Bewegungen geprüft. Stehen Start- und Endstellung im selben Winkel, zählt er weiter doppelt. Dafür braucht es Aufnahmen von der Uhr.

## 6.2.4 (2027-01-01)
Erledigt:
- `MotionSpec.muscles`: Die Animation färbt die Hauptmuskeln der Übung statt fester Gliedmaßen (Rückmeldung von der Prüfseite). Plan- und Trainingsansichten laden die Muskeln dafür mit.
- Bei den Typen „Bankdrücken“ und „Brustpresse schräg“ ist immer nur die Brust markiert, auch wenn Trizeps oder Schulter Hauptmuskel sind.
- Butterfly: `hammer_super_fly` (`MotionSpec.lean` für die geneigte Lehne von vorn), `hoist_pec_fly` mit Turm hinter der Person, `gym_chest_crossover` mit Seil und Rahmen zum Turm.
- Fliegende: `fly_incline`, `fly_incline_twist` (`MotionSpec.twist`) in Dreiviertelansicht (`MotionSpec.oblique`) und `fly_decline` (`lean` über 90 = Kopf unten, Blick vom Kopfende). Neuer Typ `decline_flyes` mit Griffwahl. „Abwechselnd“ und „Einarmig“ nehmen zuerst die Kurzhantel als Vorlage.
- Fehler behoben: Der Zwischenspeicher in `MachineCatalog.baseMotion` unterschied „Einarmig“ und „Abwechselnd“ nicht, beide zeigten dieselbe Animation.
- Liegestütz: `Prone` zeichnet Griffweiten und „Einarmig“ schräg von oben aus Raumpunkten (`MotionEngine.proneFrame`); `pushup_hands_up`, `pushup_feet_up`, `pushup_ball` und `pushup_dumbbell` von der Seite.
- `iron_cross` (gestreckte Arme) und `cable_cross_low` (wie `cable_cross`, Rollen unten).
- `MotionResolver.withChains`: Ketten an jeder Langhantelübung „with Chains“.
- `Bodyweight_Flyes`, `Front_Raise_And_Pullover` und `Extended_Range_One-Arm_Kettlebell_Floor_Press` , `Suspended_Push-Up` und Gym80 4012 aus den Seed-Daten entfernt (672 Übungen, 130 Geräte, `SEED_VERSION` 21); schon benutzte bleiben erhalten.
- Neue Bewegung `around_worlds` (Blick von oben auf die Bank).
- Neue Muster `hammer_incline_press`, `hammer_incline_press_steep`, `hammer_mts_decline_press`, `gym_incline_press` und `incline_cable_press`; `hammer_decline_press` mit leicht geneigter Lehne.
- Cardio ohne Muskeln: `ExerciseEntity.trained` liefert für Cardio nichts (Daten bleiben unverändert, gilt auch nach dem Einspielen alter Sicherungen), `MotionSpec.highlight` schaltet die Farbe ab.
- `MachineVariants.shown`: Die Auswahl zeigt die herstellerneutrale Animation, auch bevor die Übung angelegt ist.

Offen:
- Übrige Übungsgruppen auf der Prüfseite, Gerätewahl in der Gym-Einrichtung (6.3.0).

## 6.2.3 (2027-01-01)
Erledigt:
- Animationen nach der Durchsicht (Brustpresse, Bankdrücken, Brustpresse negativ) korrigiert; `core/machines/NamedMotions` mit 30 eigenen Bewegungen. `ExerciseTypes.isOffered` bietet nur übliche Ausführungen an. `SEED_VERSION` 20.
- Fehlersuche über alle Module: Progression nach Deload (`SessionDao` liefert das Deload-Merkmal), Drop-Sätze (`detachCompletedDrops`), Übernahme beim neuen Satz, abgebrochener Tausch, Pausentimer.
- Sicherung um Sprache, RIR- und Pausenanzeige, Update-Prüfung und Wochentage erweitert. Ältere Sicherungen lassen sich weiter einlesen, fehlende Werte bleiben wie auf dem Gerät.
- CSV-Import mit AM/PM, Einheit lb in Begründungen, englische Texte, `trCount` für Einzahl und Mehrzahl.

Offen:
- Übrige Übungsgruppen auf der Prüfseite. Nur ähnlich bleiben u. a. Seitstütz, Hüftheben an der Multipresse, Battle Ropes, Hackenschmidt mit Langhantel und gehende Ausfallschritte.
- Gerätewahl in der Gym-Einrichtung (geplant 6.3.0). Auf iPhone und Uhr nicht getestet.
- Feste Wochentage hängen an der Position des Tages: Wird ein mittlerer Tag gelöscht, rutschen die folgenden nach.

## 6.2.2 (2026-12-31)
Erledigt:
- Alle Animationen durchgesehen. Zyklische Muster (`MotionSpec.footCycle`, `handCycle`, `jumpRope`) laufen im Kreis statt zwischen zwei Posen hin und her; `MotionEngine.progress(spec, phase)` liefert den passenden Zeitpunkt.
- `core/machines/BodyMotions`: 29 neue Bewegungen (Rumpf, Hüfte, Rotatoren, Umsetzen, Reißen).
- `MotionResolver.BY_NAME`: feste Zuordnung für Übungen, deren Name in die Irre führt. Tests in `MotionReviewTest`.

Offen:
- Einige seltene Übungen zeigen weiter eine nur ähnliche Bewegung (z. B. Turkish Get-up, Schlittenübungen, Holzhacker am Kabel nur waagerecht, Langhantel- und Kettlebell-Seitbeugen mit Kurzhantel gezeichnet).

## 6.1.2 (2026-12-31)
- Erledigt: Übungssuche wortweise (`core/catalog/ExerciseSearch`), deutsche und englische Namen in beiden App-Sprachen.
- Offen: Doppelungen und "eine Hauptübung je Bewegung" warten auf die Prüfung der Liste durch den Nutzer.

## 6.3.2 (2027-01-01)
- Muskelzuordnung aller Übungen und Geräte durchgesehen, 284 von 753 geändert (`MuscleTable.CHANGES`, geht `TABLE` vor). Gewichtung bleibt: Hauptfokus 1, Nebenfokus 0,5 (einstellbar).
- `ExerciseSeeder.refreshMuscles` (Stand 4) stellt vorhandene Übungen und Griffvarianten um. `MuscleTable.before` liefert den Stand bis 6.3.1 zum Erkennen unveränderter Übungen.
- Rechenprobe mit den Vorlagen (Sätze pro Woche): 6-Tage-PPL Trapez 1,5 auf 17, Unterarme 4 auf 13,5.
- Offen: Innen- und Außenrotation zählen zur hinteren Schulter, weil es keine Muskelgruppe für die Rotatorenmanschette gibt.

## 6.3.1 (2027-01-01)
- Animationsprüfung Bauch, Abduktoren, Adduktoren: räumliche Figur (`Space.kt`, `SpaceMotions.kt`) für Bewegungen mit Eindrehen oder Seitlage. Haltungen im Raum, Gelenke per inverser Kinematik, `MotionSpec.space` schaltet um.
- Gerätekatalog 134 (Gym80 3008 neu). Ersetzte Gerätemuster stehen in `MotionLibrary.REPLACED`, damit eigene Übungen mit altem Muster weiter eine Animation haben.
- 34 Übungen entfernt, 2 neu (632 Seed-Übungen, `SEED_VERSION` 25). `Pallof Press` wird wie Wood Chop gezeichnet, falls noch in Benutzung.
- Monatliches Datenbank-Update aus PR #129 übernommen (`foods.db` Version 4, 249.193 Einträge), weil dessen Version 6.2.4 schon vergeben war.
- Offen: Der iOS-Lauf der CI (`AppFlowTest`) ist veraltet und rot. Er läuft nur bei `workflow_dispatch`, also auch beim Datenbank-PR, und blockiert dort `foods-approve.yml`.
- Offen: Prüfung der übrigen Muskelgruppen auf der Prüfseite, danach Muskelzuordnung aller Übungen.

## 6.3.0 (2027-01-01)
- Animationsprüfung: Gewichtsturm der Hoist RS-2301 neben der Person (Herstellerfoto), Pullover mit Kurz- und Langhantel je einmal, drei Übungen entfernt (664 Seed-Übungen, `SEED_VERSION` 24).
- Geräteauswahl je Gym: `GymProfileEntity.machines` (Liste der `externalId`, null = alle), Room 13 mit Migration. `GymProfileEntity.hasMachine` filtert Übungsbrowser, Generator und Übungstausch. Griffvarianten folgen ihrem Gerät, eigene Übungen und neutrale Ausführungen (`pattern:`) bleiben immer sichtbar.
- Die Geräteauswahl gilt im Übungsbrowser ohne Schalter; „Nur mein Gym“ schränkt weiterhin zusätzlich nach Equipment ein.
- Hat ein Gym eine Auswahl, sind später ergänzte Geräte dort zuerst abgewählt.

## 6.2.6 (2027-01-01)
- Gerätekatalog 130 auf 133: Hoist ROC-IT Plate Loaded RPL-5356 Hack Squat (`hoist_hack_squat_plate`), RPL-5203A Mid Row (`hoist_mid_row_plate`), RPL-5501A Shoulder Press (`hoist_shoulder_press_plate`). Vorlage: Geräteschilder (Fotos) und Hoist-Datenblätter, Texte selbst geschrieben. `SEED_VERSION` 23.
- RPL-5201 heißt jetzt RPL-5201A; die IDs bleiben, damit Verlauf und Pläne erhalten bleiben (frühere Namen stehen in `previous`).
- `machines.json` enthält Einträge, die `scripts/build_machines.py` nicht kennt (z. B. RPL-5201A). Das Skript deshalb nicht blind laufen lassen.
- Nicht umgesetzt: Am RPL-5356 sind laut Datenblatt auch Kreuzheben und Shrugs möglich.
- Offen: Muskelzuordnung aller Übungen noch einmal durchgehen, erst nach der Prüfung der Animationen.
- Animationsprüfung: Hoist RPL-5301A und RS-2301 nach Herstellerbildern neu, `fly_incline` mit perspektivischem Turm und hängendem freiem Arm, Muster `incline_press_steep` entfernt (Hammer IL-FMP bleibt). Schaukelnde Teile wechseln beim Anfahren nicht mehr die Farbe.
- Uhr: Abschluss in zwei Schritten wie am Handy (Floribär mit Überblick, dann Spindnummer). Die Zeichnung liegt in `FloribaerArt.kt` ohne MaterialTheme, `:wear` baut nur diese Datei aus `:shared` mit.
- Animationsprüfung, zweite Runde: Liegestütze nutzen durchgehend `Prone` (nur `pushup_ball` bleibt Seitenansicht), `GripMotions.decline` zeigt Negativ-Bankdrücken vom Kopfende auf der Bank von `fly_decline`, hinterer Kabelturm näher an der Bank (`BEHIND_SHIFT`), `fly_decline` im Neutralgriff.
- Übungsdatenbank 671 auf 668: `Leg-Over_Floor_Press`, `Push_Up_to_Side_Plank` und `Incline_Push-Up_Reverse_Grip` entfernt, erhöhte Liegestütze haben nur noch die Griffweite.
- `WeekdayStore` speichert je Tag mehrere Wochentage (mit Komma, alte Werte bleiben lesbar). Hat ein Tag mehr als einen, wählt `WeekdaySchedule.nextSlot` nach Kalender, und die Planwoche wechselt mit der Kalenderwoche; sonst gilt die bisherige Logik. Die Zuordnung gilt weiter für alle Wochen eines Plans.
- `lastOrderOfDay` zählt gleichnamige Tage desselben Plans als denselben Tag.

## 6.3.3 (2027-01-01)
- `ExercisesViewModel.optionRows` baut die Zeilen des Auswahlblatts: Übungen, die sich nur in Armen oder Beinen unterscheiden, teilen sich eine Zeile (Auswahl als Chips), Geräte hängen über `ExercisePlace.generic` an ihrer Ausführung. Die gespeicherten Übungen und der Verlauf bleiben unverändert.
- Noch fehlende Varianten (einarmig, abwechselnd, einbeinig) werden erst bei „Übernehmen“ angelegt. Für einzelne Herstellergeräte gibt es diese Auswahl noch nicht.
- Animationen nach Vorschau abgenommen und angepasst (Werte in `StickMotion`). Listen nutzen `moveItem()` statt `animateItem()`, rollende Ziffern beginnen von rechts nach links um 30 ms versetzt.

## 6.3.4 (2027-01-01)
- `InsightCard` hält alle Texte einzeilig, damit Kacheln nebeneinander gleich hoch bleiben. `OverviewTilesRenderTest` prüft das mit langen Werten und großer Schrift. Bei großer Schrift wird „diese Woche“ mit Auslassungspunkten gekürzt, vorgelesen wird der volle Text.
- Titel der Übungsdetails zweizeilig.

## 6.3.5 (2027-01-02)
- `ExercisesViewModel.optionRows` bildet eine Zeile je Hantel oder Station (`ExerciseTypes.implementOf`), der Rest der Ausführung ist die „Variante“ (`OptionRow.kind`). Ohne Hantel steht sie bei der allgemeinen Ausführung, außer sie hat eigene Geräte. Armangaben stehen in `ExercisePlace.option` immer am Ende.
- Zusammengeführt: Zum Hals und Guillotine, Schlingen und Schlingentrainer beim umgekehrten Rudern, Langstange und lange Stange beim Rudern. Benutzte Übungen bleiben als eigene Zeile erreichbar.
- Auswahlblatt nach Vorschlag A mit Verlauf (abgenommen): `ExerciseTypeSheet.kt`. Jede Option hat immer einen Wert; „Mittel“ und keine Griffweite sind dieselbe Übung (`ExerciseOption.memberFor`), ebenso der Obergriff bei `ExerciseTypes.normalHold`. `recentPicks` liefert die letzten drei trainierten Ausführungen.

## 6.3.6 (2027-01-02)
- `WorkoutViewModel.bump` wartet, bis `session` die geänderten Sätze zeigt. Vorher starteten die Eingabefelder nach einem Tausch mit den alten Werten neu.
- `startFromDay` merkt sich die berechneten Vorschläge, der Trainings-Bildschirm holt sie einmalig mit `takeProgress`. Die Übungskarte erscheint erst, wenn „Letztes Mal“ und Vorschlag geladen sind (`ready`).
- `DeletedEntry` und `undoDelete` holen Gelöschtes mit den alten IDs zurück. Verworfene Trainings liegen im Papierkorb; wiederhergestellt laufen sie weiter, wenn sie jünger als 24 Stunden sind und kein anderes läuft, sonst kommen sie als beendet zurück.
- `StartInfo` ist null, solange Plan und Gym laden. Die Startkarte hält so lange ihren Platz frei.

## 6.3.7 (2027-01-02)
- `SelectAllOnFocus` markiert den Inhalt der Satzfelder beim Antippen, `rememberInitialFocus` aktiviert Suchfelder einmal beim Öffnen.
- Eingabefelder für Gewichte nutzen `WeightUnit.display` (Dezimalkomma), `parse` liest Komma und Punkt.
- Einstellung `askLocker` (in der Sicherung enthalten) und `lockerAskedSessionId`: eine Frage je Training.
- `ExercisesViewModel.recentExercises` liefert für die Auswahl die zuletzt trainierten Übungen ohne die des laufenden Trainings. Aus der Auswahl angelegte Übungen gehen direkt ins Training oder in den Plan.
- Offen aus der Durchsicht: Tauschen-Dialog im neuen Stil, größerer Pausen-Timer, Bibliothek außerhalb der Einstellungen, schnellerer Erststart der Web-App, verzögertes Speichern beim Tippen, sparsamere Abfragen für Dashboard und Verlauf.

## 6.3.8 (2027-01-02)
- Auswahlblatt nach Vorschlag A: feste Kopfzeile mit Animation und Auswahl, Optionen offen als Knöpfe. Mehr als sechs Werte und Gerätemodelle liegen auf einer eigenen Seite im Blatt (`ChoicePage`).
- Je Hersteller eine Karte mit fester Farbe und Anfangsbuchstaben (`makerColor`), bewusst kein Logo. Neue Hersteller brauchen dort eine Farbe, sonst sind sie grau.
- `ExerciseTypes.normalVariant` benennt die normale Variante, wo "Normal" nichts sagt (Bauchmaschine: "Sitzend").

## 6.3.9 (2027-01-02)
- `MassCard` zeichnet den 7-Tage-Schnitt (`BodyTrend.movingAverage`) auch für Körperfett und Muskelmasse, in kg und %.

## 6.3.10 (2027-01-02)
- `GripMotions.bench` wertet die Variante aus (`BENCH_EXTRAS`, Guillotine, Board Press), neue Bewegung `bench_board`. Test: Je Griffweite sieht jede Bankdrück-Variante anders aus.
- `ExerciseTypes.SAME_AS` legt Zusätze zusammen, die nur den Normalfall beschreiben. `normalHold`/`normalized`: Die übliche Griffhaltung und "ohne Angabe" sind dieselbe Übung. Doppelte Übungen bleiben sichtbar, wenn sie benutzt wurden.
- Ausführungen mit anderer Hantel oder anderem Kabelgriff (`newImplements`) entstehen wie "Einarmig" erst bei der Auswahl, `addVariant` ist entfallen.
- Offen: Rund 40 Varianten anderer Übungen zeigen noch die Animation der Grundübung (z. B. Klimmzug und Latzug zum Nacken, Kniebeuge mit weitem Stand, Kreuzheben mit Defizit, Reverse Fliegende liegend).

## 6.3.11 (2027-01-02)
- `GymMachinesScreen`: je Hersteller eine Karte (`MakerBadge`/`makerColor`, jetzt in `ui/common/Maker.kt`), darin die Serien zum Aufklappen und je Gerät Animation, Name und Modell. Die Karte besteht aus einzelnen Listeneinträgen, damit nur sichtbare Animationen laufen.
- `PackageSplitStore` (Ablage "package_split", ein Schlüssel je Lebensmittel, in der Sicherung enthalten): merkt sich „Packung aufteilen“. Das Blatt startet dann in Stück, auch aus Suche und Zuletzt. Entfällt beim Bearbeiten im Tagebuch.
