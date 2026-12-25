# Backlog

- Schulteranteile sind per Namens-Heuristik zugeordnet (Phase 2). Einzelne Fehlzuordnungen per Override-Tabelle korrigieren.
- Deutsche Übungsnamen (Übersetzungstabelle) und deutsche Ausführungstexte.
- 14 Seed-Übungen haben keine Bilder.
- Optional: eigene Demo-Video-Bibliothek (lokale Dateien oder Links).
- Optional: Health Connect für Körpergewicht.
- iOS: Pausen-Countdown als Live Activity auf dem Sperrbildschirm (eigene Swift-Erweiterung), direkte Verbindung zu Google Drive (iOS-Client-ID nötig).

- Echte Gerätefotos/-animationen je Hersteller (Bildrechte klären oder selbst fotografieren); aktuell generische Demos.
- Weitere Gerätelinien (Hammer Strength Select/HD, Hoist Mi6, Gym80 Edition Line), Gerätesuche per Barcode/QR im Gym.
- Bottom-Nav hat 6 Tabs: Einstellungen in ein Overflow-Menü verlegen.
- Eigenes Baseline-Profil per Macrobenchmark erzeugen (braucht Gerät oder Emulator).

- Animationen: Listen gestaffelt einfahren (animateItem), Häkchen zeichnen, Zahlen hochzählen, Dashboard-Balken aufbauen, Kachel-Zoom für Übungs- und Plan-Listen

- Ernährung: Taschenlampe beim Barcode-Scan, Rezepte/Mahlzeiten als Vorlage, Zucker/Ballaststoffe/Salz als Tagessumme und bei eigenen Lebensmitteln, Nährwerte nach Health Connect schreiben, Datenbank per App-Update unabhängig aktualisieren
- Wackeliger Test (nur Robolectric): Der App-Start in Tests schreibt Einstellungen aus mehreren Threads, Robolectrics Ersatz für `SharedPreferences.apply()` verträgt das selten nicht (`QueuedWork`, NullPointerException). Der Fehler landet dann im nächsten Test.
- Uhr: Kachel und Zifferblatt-Komplikation zum schnellen Start, Anzeige bei abgesenktem Handgelenk, zusätzlichen Satz anhängen, Puls nach Health Connect schreiben
- Tests: `WorkoutViewModelTest` und `WorkoutViewModelToolsTest` wackeln selten (Datenbank wird geschlossen, während das ViewModel noch arbeitet; `finishSaves…` sieht das Ergebnis zu spät). Auch auf `main`

- Schritte auf dem iPhone: `AppleHealthGateway.readDailySteps` und `stepsPermission` (StepCount) ergänzen, Android hat die Karte seit der Schritte-Funktion. Erst sinnvoll, wenn Apple Health mit freier Apple-ID geprüft ist.
- Schrittziel einstellbar machen (bisher fest 10.000).
- `web/.../wasm-fix.js` (Umgehung für WebKit-Bug 329421, iOS 27.2) entfernen, sobald WebKit den Fehler behebt oder niemand mehr iOS 27.2 nutzt. `scripts/build_pwa.py` warnt, wenn Compose steigt (`WASM_FIX_CHECKED_COMPOSE`).
