# Stickpump-Webseite bei Hetzner (konsoleH) einrichten

Zugangsdaten (Kundennummer, Passwörter, FTP) gibst du nur bei Hetzner ein, nie im Chat.

**Das ZIP enthält:**
- `public_html/`: die fertige Webseite
- `stickpump-config.example.php`: Vorlage für das Kontaktformular (kommt NICHT nach `public_html`)

## 1. Domain im Paket prüfen
Produktübersicht > dein Webhosting-Paket. Unter „Domains im Hosting-Paket“ muss `stickpump.de` stehen.

## 2. HTTPS einschalten
Produktübersicht > Domain `stickpump.de` wählen > links **SSL/HTTPS**.
1. Unter „SSL-Accounts“ bei der Domain **Zertifikat installieren** > **Let's-Encrypt-Zertifikat** wählen und am Zeilenende auf **Aktualisieren** klicken. Das dauert oft einige Minuten, den Status siehst du unter „SSL-Zertifikate“.
2. Danach dort die Option **HTTPS-Weiterleitung** auf **Ein** stellen. Sie wirkt erst, wenn das Zertifikat installiert ist.

Hetzner-Anleitungen: [SSL-Guide](https://docs.hetzner.com/de/managed/ssl/ssl-guide), [SSL-Accounts](https://docs.hetzner.com/de/managed/ssl/ssl-accounts).

## 3. Postfächer anlegen
Domain `stickpump.de` wählen > links **E-Mail > Mailboxen**. Lege diese drei Postfächer an, mit je eigenem Passwort, das du selbst wählst und im Passwortmanager speicherst:
- `support@stickpump.de`
- `datenschutz@stickpump.de`
- `kontakt@stickpump.de` (bekommt auch die Nachrichten aus dem Kontaktformular)

Wenn du nicht drei Postfächer lesen willst, richte bei Hetzner eine Weiterleitung auf dein privates Postfach ein. Wichtig: Das Impressum nennt `kontakt@`, du musst ihn also regelmäßig lesen.

## 4. PHP-Version prüfen
Hosting-Menü links **PHP**: Eine aktuelle Version (8.1 oder neuer) einstellen. Das Kontaktformular braucht das.

## 5. Dateien hochladen
Hosting-Menü links **(S)FTP/SSH** für die Zugangsdaten. Hochladen per **WebFTP** im Browser oder mit einem FTP-Programm wie WinSCP oder FileZilla.
1. ZIP auf dem Computer entpacken.
2. Den **Inhalt** von `public_html/` in das Webverzeichnis der Domain legen (`public_html` im Hosting). `index.html` muss direkt darin liegen. Die versteckte Datei `.htaccess` muss mit hoch.
3. **Kontaktformular einrichten:** `stickpump-config.example.php` kopieren, in `stickpump-config.php` umbenennen und **eine Ebene über `public_html`** ablegen (im Home-Verzeichnis, nicht im Webordner). Darin eintragen:
   - `to`: `kontakt@stickpump.de`
   - `from`: `kontakt@stickpump.de`
   - `secret`: mindestens 32 zufällige Zeichen, zum Beispiel aus dem Passwortgenerator deines Passwortmanagers. Nur in dieser Datei, nie weitergeben.
   - `dry_run_file`: `null` lassen.

## 6. Testen
1. `http://stickpump.de` ruft automatisch `https://` auf.
2. Alle Seiten durchklicken (Start, Funktionen, Installation, Support, Datenschutz, Impressum), Sprachknopf oben rechts prüfen.
3. `https://stickpump.de/_lib.php` muss einen Fehler „403 Verboten“ zeigen, nicht Code oder eine leere Seite.
4. Kontaktformular ausfüllen und senden: Die Nachricht muss in `kontakt@` ankommen (auch im Spam-Ordner nachsehen). Kommt nichts an, steht „Kontaktformular nicht verfügbar“ oder ein Fehler auf der Seite: dann Schritt 5.3 prüfen.

## 7. Vor dem Veröffentlichen
Im Impressum fehlen noch Name und Anschrift (rote Platzhalter in `impressum.html`, die einzige Stelle). Erst nachtragen, dann die Seite weitergeben.
