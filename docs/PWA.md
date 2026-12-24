# Web-App (PWA) fürs iPhone

Die Web-App ersetzt die IPA: kein App Store, kein Entwicklerkonto, keine Neu-Signierung nach sieben Tagen. Sie läuft unter `https://app.stickpump.de` und wird
in Safari über „Teilen > Zum Home-Bildschirm“ installiert. Alle Daten liegen auf dem Gerät, der Server liefert nur die Dateien der App aus.
Voraussetzung ist iOS 18.2 (WebAssembly mit Speicherbereinigung).

## Funktionsvergleich

| Funktion | Web-App auf dem iPhone | Anmerkung |
|---|---|---|
| Training, Sätze, RIR, Supersätze, Drop-Sets, Warm-ups, Scheibenrechner, Übungstausch, Cardio | geht | gemeinsamer Code |
| Pläne, Vorlagen, Generator, Progression, Gym-Profile | geht | gemeinsamer Code |
| Dashboard, Levels, Körperkarte, Volumen, Kalender, Verlauf bearbeiten | geht | gemeinsamer Code |
| Ernährung, Coach Floribär, eigene Lebensmittel | geht | gemeinsamer Code |
| Lebensmitteldatenbank | geht | wird beim ersten Öffnen der Ernährung einmalig geladen (14 MB), danach offline |
| Eigene Lebensmittel mit Barcode an Open Food Facts teilen, mit Hersteller und Foto; Liste nach Status, Löschen mit Rückgängig | geht | über den Vermittler auf stickpump.de |
| Barcode-Scan | geht | Kamera im Browser, Auswertung auf dem Gerät |
| Start ohne Internet | geht | nach dem ersten Start |
| Deutsch und Englisch, hell und dunkel, kg und lb | geht | |
| Sicherung von Hand und Wiederherstellen | geht | gleiches Dateiformat wie Android und iOS, in beide Richtungen. Speichern über das Teilen-Blatt, zum Beispiel in iCloud Drive |
| CSV und JSON, Pläne teilen und importieren | geht | Plan-Dateien nur über „Importieren“, nicht durch Antippen in der Dateien-App |
| Hinweis zur Einrichtung als App | geht | nur in der Web-App: Karte auf dem Dashboard (wegtippbar) und Eintrag unter „Mehr“, Anleitung je nach Browser. In der installierten App erscheint beides nicht. Die native App braucht ihn nicht |
| Update | geht | ohne Zutun: Die App fragt beim Start und bei jeder Rückkehr nach einer neuen Fassung, lädt sie im Hintergrund und wechselt beim nächsten Start. Die Daten bleiben. Der Abschnitt „Update“ auf der Versionsseite entfällt deshalb |
| Pausen-Timer | eingeschränkt | Ton am Ende, solange die App offen ist. Der Bildschirm bleibt im Training an. Ist das iPhone gesperrt oder eine andere App vorn, kommt kein Signal |
| Automatische Sicherung | eingeschränkt | Eine Web-App darf nicht selbst in Ordner schreiben. Stattdessen erinnert eine Karte im Dashboard täglich oder wöchentlich |
| Eigene Videos | eingeschränkt | Kopie im Browser-Speicher, nicht Teil der Sicherung |
| VoiceOver | eingeschränkt | Beschriftungen, Rollen und Zustände sind da. Eingabefelder ohne eigene Beschriftung nennen nur ihren Inhalt. Auf einem iPhone ungeprüft |
| Apple Health, Schritte, Trainings an Health | geht nicht | Apple gibt Web-Apps keinen Zugriff. Gewicht und Körperfett lassen sich von Hand eintragen, der Verlauf aus einer Sicherung bleibt |
| Google Drive direkt | geht nicht | bräuchte eine Anmeldung bei Google in der Web-App. Ersatz: Teilen-Blatt |
| Mitteilungen bei geschlossener App, Live-Aktivität, Widget | geht nicht | Mitteilungen für Web-Apps brauchen einen Server, den es bewusst nicht gibt |
| Uhr | geht nicht | Uhr-App gibt es nur für Wear OS |

**Wichtig für Nutzer:** Wer das Symbol vom Home-Bildschirm löscht, löscht auch die Daten. Safari und das Symbol haben getrennte Speicher.

## Aufbau
- `web/` ist ein eigener Gradle-Bau (`web/settings.gradle.kts`), weil er neuere Versionen von Kotlin und Compose braucht als Android und iOS. Erst Compose 1.13 beschreibt die Oberfläche im Browser vollständig für Bildschirmleser. Der Bau der beiden Apps bleibt davon unberührt.
- Bildschirme, Regeln und Texte kommen unverändert aus `:shared` und `:core`. Room 2 kennt keinen Browser, deshalb übersetzt der Bau eine Kopie der gemeinsamen Quellen mit Room 3 (Task `sharedForWeb`). Das Datenbankschema ist gleich, der Identitätswert von Room auch.
- `resources/db-worker.js`: SQLite in einem Worker, Datei im privaten Speicher des Browsers (OPFS). Eine Wiederherstellung wird erst geprüft und beim nächsten Start getauscht, ein Abbruch lässt den alten oder den neuen Stand übrig, nie einen halben.
- `resources/sw.js`: Offline-Start und Update. Eine neue Version wird vollständig geladen, bevor sie gilt. Nutzerdaten liegen nicht in diesem Cache.
- `resources/platform.js`: Dateien, Teilen, Kamera, Ton, Bildschirm an.
- `server/htaccess`: Umleitung auf die eine richtige Adresse und Sicherheitsregeln. Die App darf nur mit ihrem eigenen Server und dem Vermittler für „Lebensmittel teilen“ sprechen (Content-Security-Policy). Neue Dienste müssen dort bei `connect-src` eingetragen werden.
- `fonts/`: Symbole und Emojis, die Compose sonst von Google nachladen würde.

## Bauen und veröffentlichen
```
gradle -p web wasmJsBrowserDistribution
python3 scripts/build_pwa.py        # web/build/Stickpump-PWA-<Version>.zip
```
Der Inhalt des ZIP gehört direkt in den Ordner der Subdomain (`public_html/app`), einschließlich der versteckten Datei `.htaccess`. Alte Dateien dürfen liegen bleiben.
Zum Aktualisieren `sw.js` zuletzt hochladen, damit niemand eine halbe Version lädt. Die CI baut das ZIP bei jedem Pull Request, der Release-Workflow hängt es an jedes Release.

## Geprüft
- Erster Start (Chromium, 4-fach gebremste CPU, 20 Mbit): Inhalt nach etwa 4 Sekunden, die Übungen sind nach etwa 9 Sekunden vollständig. Folgestarts 0,4 bis 2,2 Sekunden.
- Kern-Tests laufen auch als Wasm in Node, lokal und in der CI.
- Serverregeln (`web/server/htaccess`) mit einem echten Apache geprüft: Umleitung von stickpump.de/app ohne Schleife, Dateitypen, Kompression.
- Chromium (Größe eines iPhones): Einrichtung, Training mit Neustart mittendrin, Lebensmittelsuche, Barcode aus einem Testvideo, CSV, Sprachwechsel, Start bei abgeschaltetem Server, Update von einer alten auf eine neue Version mit Daten, zweites Fenster.
- Sicherungen: eine echte aus Version 2.2.0 (Datenbank 4) und eine aus dem aktuellen Android-Code (Datenbank 8) eingelesen, eine aus der Web-App mit dem Android-Code eingelesen. iOS schreibt dasselbe Format, eine Datei von einem iPhone lag nicht vor.
- WebKitGTK 2.52 (Grundlage von Safari): Einrichtung, Texteingabe und Training. Der dauerhafte Speicher fehlt in der Linux-Fassung und war dort ersetzt.
- iPhone: Joshua hat 4.7.2 am 24.12.2026 als installierte Web-App benutzt und meldet, dass sie super funktioniert. Einzelheiten sind nicht festgehalten. Einzeln ungeprüft: VoiceOver, Neustart nach Tagen, Foto-Auswahl und Senden beim Teilen von Lebensmitteln.
