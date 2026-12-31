# Web-App (PWA) fürs iPhone

Die Web-App ersetzt die IPA: kein App Store, kein Entwicklerkonto, keine Neu-Signierung nach sieben Tagen. Sie läuft unter `https://app.stickpump.de` und wird
im Browser über „Teilen > Zum Home-Bildschirm“ installiert (Safari, seit iOS 16.4 auch Chrome und andere). Alle Daten liegen auf dem Gerät, der Server liefert nur die Dateien der App aus.
Voraussetzung ist iOS 18.2 (WebAssembly mit Speicherbereinigung).

## Funktionsvergleich

| Funktion | Web-App auf dem iPhone | Anmerkung |
|---|---|---|
| Training, Sätze, RIR, Supersätze, Drop-Sets, Warm-ups, Scheibenrechner, Übungstausch, Cardio (Übungen, Zieldauer, Steigung, Kalorien) | geht | gemeinsamer Code |
| Pläne, Vorlagen, Generator, Progression, Gym-Profile | geht | gemeinsamer Code |
| Dashboard, Levels, Körperkarte, Volumen, Kalender, Verlauf bearbeiten | geht | gemeinsamer Code |
| Ernährung, Coach Floribär, eigene Lebensmittel | geht | gemeinsamer Code |
| Lebensmitteldatenbank | geht | wird beim ersten Öffnen der Ernährung einmalig geladen (14 MB), danach offline |
| Eigene Lebensmittel mit Barcode an Open Food Facts teilen, mit Hersteller und Foto; Liste nach Status, Löschen mit Rückgängig | geht | über den Vermittler auf stickpump.de |
| Mahlzeit per Foto erkennen | geht nicht | Das Modell (3,5 GB) läuft im Browser eines iPhones nicht. Der Schalter in den Einstellungen und die Kamera beim Eintragen erscheinen nur unter Android |
| Barcode-Scan | geht | Kamera im Browser, Auswertung auf dem Gerät |
| Start ohne Internet | geht | nach dem ersten Start |
| Deutsch und Englisch, hell und dunkel, kg und lb | geht | |
| Sicherung von Hand und Wiederherstellen | geht | gleiches Dateiformat wie Android und iOS, in beide Richtungen. Speichern über das Teilen-Blatt, zum Beispiel in iCloud Drive |
| CSV und JSON, Pläne teilen und importieren | geht | Plan-Dateien nur über „Importieren“, nicht durch Antippen in der Dateien-App |
| Hinweis zur Einrichtung als App | geht | nur in der Web-App: Karte auf dem Dashboard (wegtippbar) und Eintrag unter „Mehr“, Anleitung je nach Browser. In der installierten App erscheint beides nicht. Die native App braucht ihn nicht |
| Update | geht | ohne Zutun: Die App fragt beim Start und bei jeder Rückkehr nach einer neuen Fassung, lädt sie im Hintergrund und wechselt beim nächsten Start. Die Daten bleiben. Der Abschnitt „Update“ auf der Versionsseite entfällt deshalb |
| Neuerungen nach dem Update | geht | nur in der Web-App: Einmal pro neuer Version ein Dialog „Neu in Stickpump“ mit den Punkten aus dem Changelog (höchstens 3 Versionen), Knopf „Alles klar“. Frische Installation und Wiederherstellung zeigen nichts. Android zeigt die Änderungen schon im Update-Dialog vor der Installation |
| Systemtimer per Kurzbefehl | Versuch | Nur iPhone: Ein Eintrag im Pausen-Menü startet einen Kurzbefehl „Stickpump Timer“ der Kurzbefehle-App, der den Timer des Systems setzt. Ob das aus der installierten Web-App zuverlässig öffnet, ist nie auf einem iPhone geprüft |
| Taschenlampe beim Scan | eingeschränkt | Nur wo der Browser sie meldet (meist Chrome auf Android, nicht Safari). Android hat sie immer, wenn die Kamera eine hat |
| Hinweis „Neue Version geladen“ und Speicherstatus | nur Web | Karte auf dem Dashboard (nicht im Training) und Karte unter „Daten und Sicherung“ |
| Pausen-Timer | eingeschränkt | Ton am Ende, solange die App offen ist. Der Bildschirm bleibt im Training an. Ist das iPhone gesperrt oder eine andere App vorn, kommt kein Signal |
| Automatische Sicherung | eingeschränkt | Eine Web-App darf nicht selbst in Ordner schreiben. Stattdessen erinnert die App (Standard wöchentlich, einstellbar): Karte im Dashboard in drei Stufen (fällig; 14 Tage oder nie nach 3 Trainings; Browser schützt den Speicher nicht), dazu nach jedem Training ein dezenter, freiwilliger Knopf „Jetzt sichern“ im Abschlussdialog, ein Punkt am Eintrag „Mehr“ ab Stufe 2 und einmalig eine Erklärung nach dem ersten Training. Fällige Stufe 1 und 3 lassen sich bis morgen zurückstellen, Stufe 2 nicht. Die Datei ist beim Antippen schon gebaut (Safari verlangt einen frischen Tipp fürs Teilen-Blatt). Als gesichert zählt es nur, wenn das Teilen nicht abgebrochen wurde. Im Training selbst erscheint nichts |
| Eigene Videos | geht | Kopie im Browser-Speicher, Teil der Sicherung (die ZIP wird dadurch größer, beim Sichern und Wiederherstellen liegen alle Videos im Arbeitsspeicher) |
| VoiceOver | eingeschränkt | Beschriftungen, Rollen und Zustände sind da. Eingabefelder ohne eigene Beschriftung nennen nur ihren Inhalt. Auf einem iPhone ungeprüft |
| Schritte und Gewicht aus Apple Health | Umweg | Nur iPhone: Ein selbst angelegter Kurzbefehl legt die letzten 30 Tage (optional auch Körperfett und fettfreie Masse) in die Zwischenablage, die App liest sie ein (Anleitung unter „Mehr“, „Apple Health“). Nie auf einem iPhone geprüft |
| Trainings an Health | geht nicht | Apple gibt Web-Apps keinen Zugriff. Gewicht und Körperfett lassen sich von Hand eintragen, der Verlauf aus einer Sicherung bleibt |
| Google Drive direkt | geht nicht | bräuchte eine Anmeldung bei Google in der Web-App. Ersatz: Teilen-Blatt |
| Mitteilung im Training (Sperrbildschirm) | eingeschränkt | Nur in der installierten App, nach einmaliger Erlaubnis beim ersten Tippen im Training. Zeigt Übung und nächsten Satz, ein Tipp öffnet die App. Ohne Server kein mitlaufender Timer, kein Signal am Pausenende, nicht fest angeheftet (wegwischbar) |
| Mitteilungen bei geschlossener App, Live-Aktivität, Widget | geht nicht | Mitteilungen für Web-Apps brauchen einen Server, den es bewusst nicht gibt |
| Uhr | geht nicht | Uhr-App gibt es nur für Wear OS |

**Wichtig für Nutzer:** Wer das Symbol vom Home-Bildschirm löscht, löscht auch die Daten. Der Browser und das Symbol haben getrennte Speicher.

## Aufbau
- `web/` ist ein eigener Gradle-Bau (`web/settings.gradle.kts`), weil er neuere Versionen von Kotlin und Compose braucht als Android und iOS. Erst Compose 1.13 beschreibt die Oberfläche im Browser vollständig für Bildschirmleser. Der Bau der beiden Apps bleibt davon unberührt.
- Bildschirme, Regeln und Texte kommen unverändert aus `:shared` und `:core`. Room 2 kennt keinen Browser, deshalb übersetzt der Bau eine Kopie der gemeinsamen Quellen mit Room 3 (Task `sharedForWeb`). Das Datenbankschema ist gleich, der Identitätswert von Room auch.
- `resources/db-worker.js`: SQLite in einem Worker, Datei im privaten Speicher des Browsers (OPFS). Eine Wiederherstellung wird erst geprüft und beim nächsten Start getauscht, ein Abbruch lässt den alten oder den neuen Stand übrig, nie einen halben.
- `resources/sw.js`: Offline-Start und Update. Eine neue Version wird vollständig geladen, bevor sie gilt. Nutzerdaten liegen nicht in diesem Cache.
- `resources/wasm-fix.js`: Umgehung für einen Fehler in Safari 27.2 (WebKit 329421), der die App in allen Browsern auf iOS 27.2 weiß ließ. Entfernen, sobald niemand mehr iOS 27.2 nutzt.
- `resources/boot.js`: Start und Startfehler. Gibt die Datenbank frei, sobald die Seite in den Vor/Zurück-Speicher des Browsers wandert, und meldet, wenn der Browser nichts zeichnet.
- `resources/platform.js`: Dateien, Teilen, Kamera, Ton, Bildschirm an.
- `server/htaccess`: Umleitung auf die eine richtige Adresse und Sicherheitsregeln. Die App darf nur mit ihrem eigenen Server und dem Vermittler für „Lebensmittel teilen“ sprechen (Content-Security-Policy). Neue Dienste müssen dort bei `connect-src` eingetragen werden.
- `fonts/`: Symbole und Emojis, die Compose sonst von Google nachladen würde.

## Bauen und veröffentlichen
```
gradle -p web wasmJsBrowserDistribution
python3 scripts/build_pwa.py        # web/build/Stickpump-PWA-<Version>.zip
python3 scripts/build_demo.py       # web/build/Stickpump-Demo-<Version>.zip, gehört zu jedem Web-Build
```
Der Inhalt des ZIP gehört direkt in den Ordner der Subdomain (`public_html/app`), einschließlich der versteckten Datei `.htaccess`. Alte Dateien dürfen liegen bleiben.
Zum Aktualisieren `sw.js` zuletzt hochladen, damit niemand eine halbe Version lädt. Die CI baut beide ZIPs bei jedem Pull Request, der Release-Workflow hängt sie an jedes Release. Das Demo-ZIP gehört bei jeder Version nach `stickpump.de/demo`.

## Demo auf der Webseite
`python3 scripts/build_demo.py` macht aus der fertigen Web-App den Ordner `web/build/demo` für `stickpump.de/demo`. Es ist dieselbe App mit `data-demo` in der `index.html`:
- Beispieldaten aus `DemoData.kt`, bei jedem Aufruf neu und bis heute. Keine Einrichtung.
- Alles liegt nur im Arbeitsspeicher: Datenbank, Einstellungen, Lebensmittel. Kein Service Worker, kein Eintrag in OPFS, localStorage oder Cache. Neu laden setzt alles zurück.
- Ohne Sicherung, Spenden- und Einrichtungshinweis, Kamera, Videos und Teilen an Open Food Facts. Eine eigene Content-Security-Policy verbietet Anfragen an andere Adressen.
- Einbettbar nur auf stickpump.de (`server/htaccess-demo`). Direkt geöffnet steht oben „Demo, nichts wird gespeichert“ mit Link zur Startseite. Im Rahmen der Webseite fehlt der Balken, dort steht der Hinweis daneben.
- Etwa 7,5 MB beim ersten Aufruf, dazu 0,6 MB Lebensmittel (rund 12.000 statt 249.000) erst beim Eintragen.
Den Ordner nimmt der Webseiten-Bau auf, das Web-ZIP der App enthält ihn nicht.

## Geprüft
- Erster Start (Chromium, 4-fach gebremste CPU, 20 Mbit): Inhalt nach etwa 4 Sekunden, die Übungen sind nach etwa 9 Sekunden vollständig. Folgestarts 0,4 bis 2,2 Sekunden.
- Kern-Tests laufen auch als Wasm in Node, lokal und in der CI.
- Serverregeln (`web/server/htaccess`) mit einem echten Apache geprüft: Umleitung von stickpump.de/app ohne Schleife, Dateitypen, Kompression.
- Chromium (Größe eines iPhones): Einrichtung, Training mit Neustart mittendrin, Lebensmittelsuche, Barcode aus einem Testvideo, CSV, Sprachwechsel, Start bei abgeschaltetem Server, Update von einer alten auf eine neue Version mit Daten, zweites Fenster.
- Sicherungen: eine echte aus Version 2.2.0 (Datenbank 4) und eine aus dem aktuellen Android-Code (Datenbank 8) eingelesen, eine aus der Web-App mit dem Android-Code eingelesen. iOS schreibt dasselbe Format, eine Datei von einem iPhone lag nicht vor.
- WebKitGTK 2.52 (Grundlage von Safari): Einrichtung, Texteingabe und Training. Der dauerhafte Speicher fehlt in der Linux-Fassung und war dort ersetzt.
- WebKitGTK 2.54.3 (hat den Fehler von Safari 27.2, in einer eigenen Ubuntu-Umgebung): 5.1.0 blieb weiß wie auf dem iPhone, 5.1.2 zeigt Einrichtung, Dashboard, Lebensmittelsuche und Eintragen. Der dauerhafte Speicher war auch hier ersetzt.
- Dateiauswahl (5.1.3, WebKitGTK 2.54.3 und Chromium): Sicherungen in der Einrichtung und unter „Mehr“, defekte Datei, Abbruch, CSV, Plan, Foto (nur die Lesefunktion, nicht der Dialog) und Video. Mit 5.1.2 ging die Auswahl im WebKitGTK wie auf dem iPhone verloren. Neustart mit den eingelesenen Daten nur in Chromium.
- iPhone 16 Pro Max (iOS 27.2.1): 5.1.0 blieb weiß, 5.1.2 startet, auch vom Home-Bildschirm. Mit 5.1.3 klappt dort das Einlesen einer Sicherung. 4.7.2 lief als installierte Web-App nur auf Android.
- Vollständigkeit (5.4.0, Chromium): Update von 5.3.0 mit eingelesener Sicherung, Neuerungen-Dialog, Vortag, Vorlagen, Portionen, Eintragen mit Enter, Sätze übertragen, neue Übungen und Geräte, Sicherung. Dabei gefunden und mit 5.4.1 behoben: Einfrieren beim Überschreiben von markiertem Text (Fehler in Compose 1.13, Umgehung in `boot.js`) und fehlende englische Geräte-Anleitungen. `build_pwa.py` bricht jetzt ab, wenn eine JSON-Datei aus den Android-Assets in `WEB_ASSETS` fehlt.
