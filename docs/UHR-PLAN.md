# Uhren-App: Plan und Stand (22.12.2026)

Reihenfolge: Ernährung (fertig), iPhone-Version (4.1.0, fertig), Wear OS (dieser Stand), Apple Watch (offen, optional).

## Entschieden mit Joshua
- Testgerät: Samsung Galaxy Watch 6.
- Das Handy bleibt die Quelle, die Uhr merkt sich den Plan und funktioniert auch ohne Verbindung.
- Vitaldaten: Puls live und Kalorien, sonst nichts.
- Satzeingabe: Vorschlag mit einem Tipp bestätigen, Gewicht und Wiederholungen mit Knöpfen ändern. Kein Drehen an Krone oder Lünette nötig.

## Aufbau
- `:core` (`core/watch`): Protokoll, Rechenregeln und Aktionen der Uhr, ohne Android. Eine Apple-Watch-App kann denselben Code nutzen.
- `:shared` (`data/watch/WatchSync`): Handy-Seite. Baut den Stand für die Uhr und trägt ihre Eingaben in die Datenbank ein.
- `:app` (`data/watch/WearLink`): Übertragung über den Wearable Data Layer.
- `:wear`: die Uhr-App (Compose for Wear OS, Health Services). Gleiche App-ID und Signatur wie das Handy, das verlangt der Data Layer.

## Abgleich
- Zwei Datensätze statt einzelner Nachrichten: `/stickpump/state` (Handy an Uhr) und `/stickpump/outbox` (alle unbestätigten Eingaben der Uhr). Geht etwas verloren oder kommt es
  doppelt, stimmt es nach der nächsten Übertragung wieder. Der Data Layer überträgt über Bluetooth und holt nach, sobald die Verbindung steht.
- Ein Training wird über seinen Startzeitpunkt erkannt. Der steht auch fest, wenn die Uhr ohne Handy startet. Vor dem Start gelten Platzhalter-IDs nach der Stelle im Plan.
- Jede Eingabe hat eine ID und wird nur einmal verarbeitet. Das Handy liest die Liste der verarbeiteten IDs immer vor der Datenbank. Umgekehrt spränge die Uhr kurz zurück (Flackern in 4.2.0).
- Geänderte Sätze: Ist der Satz noch unbestätigt, ändert die Uhr ihre Eingabe selbst, sonst schickt sie ihn noch einmal. Das Handy erkennt ihn an ID oder Uhrzeit.
- Startet ein Training am Handy, öffnet es die Uhr-App (`RemoteActivityHelper`). Das geht nur bei verbundener Uhr.
- Konflikte: Ein auf der Uhr gemachter Satz geht nie verloren. Ist die Übung am Handy entfernt oder das Training dort schon beendet, wird der Satz angehängt. Läuft am Handy
  inzwischen ein anderes Training, entstehen zwei. Nur ein am Handy verworfenes Training nimmt keine Eingaben mehr an.
- Ohne Uhr rechnet und sendet das Handy nichts. Es beginnt erst, wenn sich die Uhr-App das erste Mal meldet.

## Updates der Uhr-App
- Ohne Play Store darf das Handy nichts auf der Uhr installieren. Die Uhr kann sich aber selbst aktualisieren, wenn sie einmal die Erlaubnis dafür bekommen hat.
- Das Handy schickt seine Version mit. Ist sie neuer, lädt die Uhr auf Tastendruck genau diese Version von GitHub. Android prüft die Signatur.

## Schrittweite
Plus und Minus ändern das Gewicht immer um 0,5 kg (lb: 1 lb), unabhängig vom Gym-Profil. Wunsch von Joshua nach dem ersten Gerätetest. Die Vorschläge der Progression folgen weiter dem Gym-Profil.

## Sätze hinzufügen und Satzart (5.12.0)
- Kein neues Ereignis im Protokoll, sonst könnten ältere Handy-Apps die ganze Liste nicht lesen. Ein hinzugefügter Satz ist ein `LogSet` mit seinem Zeitpunkt als ID (`WatchIds.isAdded`).
  Handy und Uhr erkennen ihn am Zeitpunkt des Abhakens wieder. Zurücknehmen entfernt ihn.
- Seit 6.0.3: Meldet das Handy `setEditing`, gehen Hinzufügen und Löschen sofort als `addSet` und `removeSet` ans Handy. Der offene Satz trägt dort seinen Zeitpunkt in `completedAt` als Kennung.
  Bei älteren Handy-Apps bleibt ein hinzugefügter Satz bis zum Abhaken nur auf der Uhr (`WatchClient.added`).
- Gelöscht wird nie der letzte Satz einer Übung und nichts, solange das Handy den Start von der Uhr nicht bestätigt hat (Sätze zählen dann nach ihrer Stelle).
- Die Satzart steht im `LogSet`. Ein Drop-Satz hängt sich an den letzten erledigten Satz davor.

## Cardio (5.15.0)
- Die Uhr meldet in `WatchOutbox.cardio`, dass sie Cardio kann. Erst dann schickt das Handy diese Übungen und bekommt das Ereignis `cardio`. So bleiben alte und neue Versionen verträglich.
- Die laufende Einheit steht in `WatchClient.cardio` und übersteht einen Neustart. Gespeichert wird nach der Bestätigung. Endet das Training am Handy, zählt sie bis dahin.
- Für die Einheit startet Health Services eine passende Sportart mit Distanz, danach wieder Krafttraining. Kalorien und Puls des Trainings laufen über beide weiter.
- Kein GPS: spart die Standort-Erlaubnis und Akku. Die Strecke am Gerät ist meist genauer, darum lässt sie sich vor dem Speichern ändern.
- Offen: auf einer echten Uhr nicht geprüft, vor allem welche Sportarten die Galaxy Watch 6 mit Distanz misst.

## Wiederholungszähler (6.0.0, Beta)
- Seit 6.0.3: Eine Umkehr zählt erst ab einem Drehwinkel (gegen Zittern), Wege unter 70 % des üblichen sind Teilwiederholungen und zählen nicht. Nur mit künstlichen Bewegungen geprüft.
- Gyroskop mit 50 Hz. Eine Wiederholung ist eine Drehung des Handgelenks hin und zurück um die Achse mit der meisten Bewegung. Es zählt die letzte zusammenhängende Folge ab drei.
- Läuft im Dienst statt in der Oberfläche, weil der Bildschirm beim Satz meist dunkel ist. Start nach der Pause, Neustart nach jedem Satz, höchstens 10 Minuten am Stück.
- Der Zählstand trägt die Zahl der erledigten Sätze mit sich, so landet er nie beim nächsten Satz. Von Hand geändert gilt vor gezählt. Mit dem Abhaken steht die Zahl fest.
- Nichts davon geht ans Handy außer der bestätigten Zahl, das Protokoll bleibt gleich.
- Offen: Die Schwellen sind mit künstlichen Bewegungen bestimmt. Beim Gerätetest je Übung gezählte und echte Zahl notieren, dazu den Akkuverbrauch.

## Vitaldaten
- Eine Zeile je Training in `session_vitals` (Datenbank 7): Pulswerte alle 5 Sekunden, 0 = Lücke, dazu Kalorien. In Sicherungen enthalten.
- Health Services liefert Kalorien nur mit Grundumsatz. Darum steht es so an der Karte und wird nicht aufs Ernährungsziel angerechnet.
- Zeichnet schon eine andere App ein Training auf (z. B. Samsung Health), misst Stickpump nicht, denn der Start würde deren Aufzeichnung beenden.
- Ohne Erlaubnis funktioniert alles außer Puls und Kalorien.

## Abweichungen vom ersten Plan
- Kein "Training pausieren": Das kennt auch das Handy nicht, es gibt nur Satzpausen.
- RIR wird nach dem Satz abgefragt statt auf derselben Seite, weil er dort nicht mehr passt. Nur wenn RIR in den Einstellungen an ist.
- Freies Training lässt sich nur am Handy starten, weil die Übungsauswahl dort liegt.

## Stand der Phasen
| Phase | Stand |
|---|---|
| W0 Protokoll und Datenmodell | fertig, getestet |
| W1 Modul und Build | fertig |
| W2 Abgleich | Logik getestet, Übertragung selbst nur kompiliert |
| W3 Steuerung, W4 Satzeingabe | fertig, in Robolectric bedient und gerendert, Ansichten von Joshua freigegeben |
| W5 Puls und Kalorien | Speicherung getestet, Messung nur kompiliert, Pulskarte freigegeben |
| W6 Gerätetest und Beta | Beta 4.2.0 am 22.12.2026 auf der Galaxy Watch 6 getestet: ganzes Training samt Puls und Spindnummer kam am Handy an. Rückmeldungen umgesetzt, zweiter Test offen |

## Erster Gerätetest (W6)
1. Handy-App und Uhr-App aus demselben Build installieren (gleiche Signatur).
2. Uhr-App öffnen: Der Plan erscheint, ohne dass am Handy etwas zu tun ist.
3. Training auf der Uhr starten, Sätze abhaken, am Handy mitlesen. Danach umgekehrt.
4. Bluetooth am Handy aus, zwei Sätze loggen, wieder an: Beide Sätze kommen an.
5. Pausenende bei dunklem Bildschirm: Die Uhr vibriert pünktlich.
6. Training beenden: Spindnummer auf der Uhr, Puls und Kalorien am Handy im Trainingsverlauf.
7. Akkuverbrauch nach einem ganzen Training notieren.

## Apple Watch (offen)
Natives SwiftUI, Übertragung mit WatchConnectivity, dasselbe Protokoll aus `:core`. Braucht praktisch ein Apple-Entwicklerkonto (99 USD im Jahr) und eine echte Uhr zum Testen.
