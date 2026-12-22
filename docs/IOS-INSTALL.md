# Stickpump auf dem iPhone installieren (AltStore)

Die iOS-App lief bisher nur im Simulator, noch nie auf einem echten iPhone.
Der erste Release mit iPhone-Datei steht noch aus. Vorher ist die Quelle unten noch leer.

## Einmal einrichten
1. AltServer auf dem Computer (Windows oder Mac) und damit AltStore auf dem iPhone installieren: [Anleitung von AltStore](https://faq.altstore.io). Dafür reicht eine kostenlose Apple-ID.
2. Auf dem iPhone unter Einstellungen > Allgemein > VPN und Geräteverwaltung der eigenen Apple-ID vertrauen und unter Einstellungen > Datenschutz und Sicherheit den Entwicklermodus einschalten.
3. In AltStore unter "Sources" diese Quelle hinzufügen:
   `https://raw.githubusercontent.com/Joshiw05/stickpump/main/altstore.json`
4. Stickpump aus der Quelle installieren. AltStore signiert die App dabei mit deiner Apple-ID.

## Updates und Erneuern
- Neue Versionen erscheinen in AltStore. In Stickpump führt "Version und Patchnotes" > "Nach Update suchen" direkt dorthin.
- Mit einer kostenlosen Apple-ID gilt die Signatur 7 Tage. AltStore erneuert sie im Hintergrund, wenn iPhone und Computer im selben WLAN sind und AltServer läuft. Sonst in AltStore "Refresh" antippen.
- Stickpump warnt vorher: Mitteilung einen Tag vor dem Ablauf und Karte im Dashboard ab zwei Tagen vorher. Hat AltStore schon erneuert, "Schon erneuert" antippen.
- Ist die Signatur abgelaufen, startet die App nicht mehr. Die Daten bleiben erhalten, solange die App nicht gelöscht wird.
- Deshalb eine automatische Sicherung einrichten, am besten in iCloud Drive (Einstellungen > Daten und Sicherung).
- Höchstens drei so installierte Apps sind gleichzeitig möglich.

## Umzug von Android
Unter Android eine Sicherung erstellen, die Datei auf das iPhone bringen und dort unter "Daten und Sicherung" wiederherstellen.

## Ungeprüft
- Ob das Ablaufdatum in der App nach einer Erneuerung durch AltStore stimmt. Bleibt es alt, warnt Stickpump zu früh.
- Ob Apple Health mit einer kostenlosen Apple-ID über AltStore funktioniert, zeigt erst ein Gerät. Fehlt das Recht, meldet die App Apple Health als nicht verfügbar und läuft sonst normal.
