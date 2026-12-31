# Download-Zähler für stickpump.de

`download.php` leitet zur neuesten APK auf GitHub weiter und zählt dabei jede Internetadresse einmal (IPv6: erste Hälfte).
`download.php?count` nennt die Zahl, die Startseite zeigt sie an. GitHub selbst kennt nur Abrufe, keine Personen.

- Hochladen: `download.php` nach `public_html/`. Die Knöpfe „Für Android laden“ verweisen auf `download.php`.
- Speicher: `stickpump-private/download-counter/downloads.txt` neben `public_html` (Ordner wie bei `share-food`).
  Erste Zeile ist der geheime Schlüssel, danach eine Prüfsumme je Adresse. Datei löschen setzt den Zähler zurück.
- Nicht gezählt: Updates aus der App, Downloads direkt von GitHub, Suchmaschinen.
- Grenzen: Wechselt die Adresse (Mobilfunk), zählt ein Gerät doppelt; mehrere Geräte im selben WLAN zählen einmal.
- Test: `bash test.sh` (braucht `php` und `curl`).
