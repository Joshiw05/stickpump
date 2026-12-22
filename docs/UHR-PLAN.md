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
- Jede Eingabe hat eine ID und wird nur einmal verarbeitet.
- Konflikte: Ein auf der Uhr gemachter Satz geht nie verloren. Ist die Übung am Handy entfernt oder das Training dort schon beendet, wird der Satz angehängt. Läuft am Handy
  inzwischen ein anderes Training, entstehen zwei. Nur ein am Handy verworfenes Training nimmt keine Eingaben mehr an.
- Ohne Uhr rechnet und sendet das Handy nichts. Es beginnt erst, wenn sich die Uhr-App das erste Mal meldet.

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
| W6 Gerätetest und Beta | Beta 4.2.0 veröffentlicht, Gerätetest offen |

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
