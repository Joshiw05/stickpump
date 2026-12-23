# Google Drive Sicherung einrichten (einmalig, optional)

Die App braucht keinen Server und kein Client-Secret. Google erkennt die App an Paketname und Signatur.

1. https://console.cloud.google.com: neues Projekt anlegen.
2. "APIs und Dienste" > Bibliothek: **Google Drive API** aktivieren.
3. "OAuth-Zustimmungsbildschirm": Typ Extern, App-Name und deine E-Mail eintragen, Bereich `.../auth/drive.appdata` hinzufügen. Danach **"In Produktion veröffentlichen"** (der Bereich ist nicht sensibel, es ist keine Prüfung nötig). Im Status "Test" läuft die Zustimmung nach 7 Tagen ab.
4. "Anmeldedaten" > OAuth-Client-ID erstellen > Typ **Android**: Paketname `de.gymtracker` (GitHub) bzw. `de.stickpump.app` (Play-Branch), SHA-1 des Release-Schlüssels
   (`keytool -list -v -keystore <keystore> -alias <alias>`). Für Debug-Builds einen zweiten Client mit dem Debug-SHA-1 anlegen.
5. App installieren, Einstellungen > Automatische Sicherung > "Mit Google Drive verbinden".

Die Sicherungen liegen im versteckten App-Bereich deines Drive (nur diese App sieht sie, sie zählen zu deinem Speicher).
