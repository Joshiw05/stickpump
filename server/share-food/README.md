# Vermittler „Lebensmittel teilen“ (PHP)

Nimmt ein neues Produkt mit Barcode aus der Stickpump-App an und trägt es bei Open Food Facts (OFF) ein. Die App kennt nur die Adresse
`https://stickpump.de/api/share-food.php`, die Zugangsdaten zu OFF liegen nur auf dem Server.

## Vertrag

`POST /api/share-food.php`, `Content-Type: application/json`, höchstens 4 KB, mit Foto höchstens 1,5 MB. Optional zusätzlich `"photoJpegBase64"` (JPEG bis 1 MB, 100 bis 4000 px) und `"photoConfirmed": true`; das Foto geht als `imagefield=nutrition` an OFF.

```json
{"v":1,"appVersion":"4.8.0","appUuid":"<32 Hex, zufällig je Installation>","lang":"de","confirmedFromPackage":true,
 "food":{"barcode":"4006381333931","name":"Skyr Natur","brands":"Ehrmann","kcal":63,"proteinG":11,"carbsG":4,"fatG":0.2,"portionG":150}}
```

Antwort immer `{"status": ..., "message": "..."}`:

| status | HTTP | Bedeutung |
|---|---|---|
| `created` | 200 | Neu bei OFF angelegt. Zusatzfeld `photo`: `none`, `uploaded` oder `failed` (Produkt ist dann trotzdem angelegt) |
| `exists` | 200 | Barcode gibt es schon, nichts überschrieben |
| `rejected` | 400/403/405/413/415 | Eingabe ungültig oder Herkunft nicht erlaubt |
| `limited` | 429 | Limit erreicht, später erneut |
| `disabled` | 503 | Abgeschaltet oder nicht eingerichtet |
| `error` | 502 | OFF nicht erreichbar oder lehnt ab |

CORS: nur `https://app.stickpump.de` (Preflight `OPTIONS` wird beantwortet). Android- und iPhone-App senden keinen `Origin`-Header.

## Schutz

- `food.brands` (Hersteller, 1 bis 100 Zeichen) ist Pflicht; Apps bis 5.0.0 senden es nicht und bekommen `rejected` mit „Hersteller fehlt, bitte App aktualisieren“. Interne Barcodes (GS1: 020-029, 040-059, 200-299, 0000000, 980-999, bei EAN-8 mit 2 am Anfang) werden abgelehnt.
- Prüfung von Barcode (Prüfziffer), Name, Nährwerten wie in der App (`core/nutrition/FoodShare.kt`). Rohdaten werden nie durchgereicht, OFF bekommt eine feste Feldliste.
- Nur neue Produkte: Der Vermittler fragt vorher bei OFF nach dem Barcode.
- Limits: je IP 5 pro Stunde, je Installations-ID 10 pro Tag, insgesamt 100 pro Tag (Standardwerte) (änderbar in der Konfiguration). Gezählt wird mit Hashes, nicht mit Klartext.
- Die Installations-ID wird mit einem geheimen Salz gehasht (`app_uuid` bei OFF), damit OFF einzelne Nutzer sperren kann, ohne das App-Konto zu treffen.
- Abschalter: `"enabled" => false` in der Konfiguration oder eine leere Datei `DISABLED` im Datenordner.
- Das Protokoll (`log.txt` im Datenordner) enthält nur Zeit, Ergebnis und Barcode, keine IP und keine ID.

## Einrichtung (Joshua)

1. **Konto bei Open Food Facts anlegen:** Auf <https://world.openfoodfacts.org> oben auf „Anmelden“ → „Registrieren“. Benutzername z. B. `stickpump-app`, eine eigene E-Mail-Adresse und ein langes, einmaliges Passwort (Passwortmanager). Bestätige die E-Mail.
   Für den Test brauchst du ein **zweites Konto auf dem Testserver** <https://world.openfoodfacts.net> (Benutzer `off`, Passwort `off` für die Basic-Auth-Abfrage des Browsers), denn die Konten sind getrennt.
2. **App-Konto bei OFF bekannt machen:** Die [API-Dokumentation](https://openfoodfacts.github.io/openfoodfacts-server/api/) beschreibt das gemeinsame App-Konto („global account“) und bittet darum, Stickpump dort als App anzugeben. Lies den Abschnitt zur Authentifizierung vor dem Livegang noch einmal, die Doku ändert sich (Umstieg auf Keycloak/OAuth). Die Angaben `app_name`, `app_version` und `app_uuid` sendet der Vermittler automatisch mit.
3. **Dateien hochladen** (FTP/SFTP, Hetzner KonsoleH → Webspace):
   - `share-food.php` und `share-food-lib.php` nach `public_html/api/`.
   - `config.sample.php` **außerhalb** von `public_html` als `stickpump-private/share-food.config.php` (ein Ordner oberhalb von `public_html`, neben ihm).
4. **Zugangsdaten eintragen:** Öffne die Konfigurationsdatei direkt auf dem Server im Editor von KonsoleH oder per SFTP, trage `off_user` (Benutzername, keine E-Mail-Adresse), `off_password` und einen Zufallswert für `salt` ein (erzeugen mit `php -r "echo bin2hex(random_bytes(24));"` oder einem Passwortmanager). **Das Passwort nie in den Chat, ins Repo oder in eine E-Mail schreiben.**
5. **Test:** `environment` bleibt zuerst `'test'`. Dann nutzt der Vermittler den Testserver (mit dem Testkonto bei `off_user`/`off_password`). Sende ein Beispielprodukt aus einer Testversion der App und prüfe `status: created`. Erst danach `'environment' => 'live'` und das echte App-Konto eintragen.
6. **Prüfen, dass die Konfiguration nicht abrufbar ist:** `https://stickpump.de/stickpump-private/share-food.config.php` muss 404 liefern.
7. **Notbremse:** Lege per SFTP die Datei `stickpump-private/share-food-data/DISABLED` an, dann antwortet der Vermittler sofort mit `disabled`.

## Fehlersuche

Die Antwort bei 503 enthält ein Feld `reason` (nie Pfade oder Zugangsdaten):

| reason | Bedeutung |
|---|---|
| `config_not_found` | Die Konfigurationsdatei wurde an keinem der erwarteten Orte gefunden. Sie muss `stickpump-private/share-food.config.php` heißen und im selben Ordner liegen wie `public_html` (nicht darin). Gesucht wird neben `DOCUMENT_ROOT`, neben dem echten Pfad des Webordners, unter `$HOME`, im Home laut Systembenutzer und bei Hetzner unter `/usr/home/<name>/`, abgeleitet aus `/usr/www/users/<name>/`. |
| `config_unreadable` | Datei da, aber nicht lesbar: Dateirechte auf 640 oder 644 setzen. |
| `config_in_webroot` | Die Datei liegt im Webordner und wird bewusst nicht benutzt. |
| `config_invalid` | Die Datei liefert kein Array (Tippfehler, `return [` fehlt, `<?php` fehlt). |
| `switched_off` | `enabled` steht auf `false` oder die Datei `DISABLED` existiert. |

`off_user` ist der **Benutzername** des Open-Food-Facts-Kontos, nicht die E-Mail-Adresse (API-Doku: „user_id is the username of your account. You must not use your email address.“).

## Lokaler Test

`bash server/share-food/tests/run.sh` startet den Vermittler und eine Attrappe von OFF lokal (PHP 8) und prüft CORS, Eingabeprüfung, Limits, Abschalter und die Felder an OFF. Es geht nichts ins Netz.

## Wenn OFF die Anmeldung ändert

OFF will `user_id`/`password` langfristig durch OAuth ersetzen (laut Doku bleibt das alte Verfahren „für Rückwärtskompatibilität“ erhalten, ein Datum ist nicht bestätigt). Dann ändert sich nur `off_call` und `build_off_fields` in `share-food.php`, die App bleibt gleich.

## Protokoll lesen (Dashboard)

`GET /api/share-food-log.php?limit=200` (höchstens 1000), nur mit `Authorization: Bearer <log_read_key>`. Den Schlüssel (mindestens 32 Zeichen) trägst du in der Konfiguration als `log_read_key` ein; ohne ihn antwortet die Adresse mit 404. Antwort, neueste zuerst, nur diese drei Felder (nie IP oder Installations-ID):

```json
{"entries":[{"t":1798200000,"result":"created","barcode":"4337182012344"}]}
```

`result` ist `created`, `exists` oder `error`. Abgelehnte und begrenzte Anfragen stehen nicht im Protokoll. Falsche Schlüssel: 401, nach 10 Fehlversuchen je IP und Stunde 429. Gelesen werden `log.txt` und die ältere `log.txt.old`.
Reicht der Server den Header `Authorization` nicht durch (CGI/FastCGI), hilft in der `.htaccess` die Zeile `SetEnvIf Authorization "(.*)" HTTP_AUTHORIZATION=$1`.
