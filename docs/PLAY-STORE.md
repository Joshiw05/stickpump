# Veröffentlichung im Google Play Store

Stand: 23. Dezember 2026. Die Android-App erscheint zusätzlich zu den GitHub-Releases. Beide Wege bleiben bestehen.

## Build

- `gradle --no-daemon :app:bundlePlay` erzeugt das signierte AAB (`app/build/outputs/bundle/play/app-play.aab`).
  Schlüssel wie beim Release: `../signing/keystore.properties` (das ist der **Upload-Schlüssel**).
- Die Variante `play` ist ein eigener Build-Typ (wie `release`, ohne Selbst-Update):
  `src/play/AndroidManifest.xml` entfernt `REQUEST_INSTALL_PACKAGES`, `BuildConfig.SELF_UPDATE` ist `false`,
  die Einstellungen zeigen keine Update-Suche. Die GitHub-Variante (`:app:assembleRelease`) ist unverändert.
- targetSdk 36 (Pflicht für neue Apps seit 31.08.2026). Die Uhr-App (`:wear`) ist im ersten Play-Release nicht dabei,
  ihr Updater (`WatchUpdater`) muss vorher ebenfalls in eine Play-Variante.
- versionCode steigt mit jedem Upload; Play lehnt doppelte Codes ab.

## App-Kennung
Auf diesem Branch ist `applicationId = de.stickpump.app` (App und Uhr), dieselbe wie bei iOS. Der Code-Namensraum bleibt `de.gymtracker`.
`main` und die GitHub-Releases behalten `de.gymtracker`. Folgen:
- Beide Versionen lassen sich **parallel installieren**; sie haben getrennte Daten. FileProvider-Autoritäten und Dienste leiten sich aus der Kennung ab.
- Daten wechseln über die Sicherung (Einstellungen > Sicherung): Die Sicherungsdatei prüft den Paketnamen nicht, Wiederherstellen geht also von GitHub nach Play.
- **Health Connect:** Berechtigungen für die neue Kennung neu erteilen. **Drive:** neue OAuth-Android-Client-ID für `de.stickpump.app` (SHA-1 siehe Signatur); ob die Sicherungen im versteckten App-Ordner der GitHub-Version sichtbar sind, ist ungeprüft. Sicherer: Sicherungsdatei aus Drive/Ordner einmal manuell wiederherstellen.
- Uhr-App: muss dieselbe Kennung wie die Handy-App haben, sonst findet der Abgleich nicht statt; ist im Branch schon gesetzt.
- `main` in diesen Branch mergen kann bei `applicationId` in `app/` und `wear/build.gradle.kts` konfligieren: immer die Play-Zeile behalten.

## Signatur
Entschieden (23.12.2026): Play App Signing mit **von Google erzeugtem App-Signaturschlüssel**. Der bisherige Release-Schlüssel dient nur
als Upload-Schlüssel. Folge: GitHub-Installationen (andere Signatur) lassen sich nicht über Play aktualisieren. Wer wechselt, sichert in der
App, deinstalliert und stellt aus der Sicherung wieder her.
**Google-Drive-Sicherung:** Die OAuth-Client-ID (`docs/DRIVE_SETUP.md`) gilt für Paketname plus SHA-1. Nach dem ersten Upload den SHA-1 des
*App-Signaturschlüssels* (Play Console > Setup > App-Signatur) als zweite Android-Client-ID hinterlegen, sonst schlägt die Anmeldung in der
Play-Version fehl. Dasselbe gilt für Tester über den Test-Link.

## Konto und Freigabe (Joshua)
1. Entwicklerkonto (25 USD, Ausweis, Adresse). Händlerstatus (DSA) angeben.
2. App anlegen, Paketname `de.gymtracker` (nach dem ersten Upload nicht mehr änderbar).
3. Geschlossener Test: mindestens 12 Tester, 14 Tage am Stück eingetragen, danach „Produktion beantragen“.
4. App-Inhalte ausfüllen (Texte unten), Datenschutz-URL eintragen (dieselbe wie in Health Connect).

## Texte für die Play Console

**Kurzbeschreibung (80 Zeichen):** Offline-Trainingstagebuch für Kraft und Muskelaufbau, mit Ernährung. Ohne Konto.

**Datensicherheit:**
- Erhobene Daten: keine werden an den Entwickler oder Dritte gesendet. „Keine Daten gesammelt“ ist nur richtig, solange die
  optionale Google-Drive-Sicherung (Datei geht in den privaten App-Ordner des eigenen Kontos, kein Server des Entwicklers)
  als Nutzeraktion gilt; im Zweifel „Dateien/Dokumente, Gesundheits- und Fitnessdaten: werden geteilt = nein, optional, verschlüsselt bei Übertragung“ angeben.
- Daten löschbar: ja (App deinstallieren oder Daten löschen). Verschlüsselung bei Übertragung: ja (HTTPS).

**Health-Connect-Formular (je Typ: Zweck für den Nutzer):**
- Körpergewicht, Körperfett, Magermasse, Knochenmasse, Körperwasser: Verlauf der Körperzusammensetzung anzeigen und den Kalorienbedarf
  der Ernährung daraus anpassen (Coach). Lesen nur nach Freigabe.
- Grundumsatz: Kalorienbedarf mit gemessenem Wert abgleichen.
- Schritte: Alltagsaktivität im Dashboard (letzte 7 Tage), nicht gespeichert.
- Verlauf lesen (`READ_HEALTH_DATA_HISTORY`): ältere Gewichtsmessungen für den Gewichtsverlauf übernehmen (Importvorgang).
- Training schreiben (`WRITE_EXERCISE`): beendete Trainings optional in Health Connect eintragen (Schalter in den Einstellungen).

**Vordergrunddienst `specialUse` (Subtyp `rest_timer`):** Zeigt während des Trainings den laufenden Pausen- und Sitzungs-Timer
als dauerhafte Benachrichtigung, damit er mit gesperrtem Bildschirm weiterläuft und der Nutzer nach der Pause erinnert wird.
Der Nutzer startet ihn mit dem Trainingsbeginn und beendet ihn mit dem Training. Es gibt keine passende Standardkategorie.

**Kamera:** nur für den Barcode-Scan, Bild bleibt im Speicher.

**Zielgruppe:** ab 18 (Ernährungscoach mit Kalorienzielen; Coach schlägt unter 18 Jahren kein Defizit vor).

## Store-Eintrag: Marken
Gerätenamen (Hammer Strength, Gym80, Hoist) nicht im Titel, in der Beschreibung oder in Screenshots nennen; dort nur
„Gerätebewegungen als Animation“. In der App stehen sie als reine Gerätebezeichnung (siehe `docs/DATA_SOURCES.md`).
Attribution in der App: Einstellungen > Lizenzen und Quellen (Open Food Facts ODbL, BLS CC BY 4.0).

## Entscheidung: kostenpflichtige App (23.12.2026, ersetzt Trinkgeld/Play Billing)
Die Play-Version wird als **bezahlte App** angelegt. Das Trinkgeld über Play Billing entfällt.
- **Unumkehrbar:** Eine als kostenlos angelegte App lässt sich nie auf bezahlt umstellen (umgekehrt schon). Beim Anlegen in der Play Console deshalb
  „Bezahlt“ wählen, nie „Kostenlos“. Der Paketname `de.stickpump.app` ist ebenfalls nach dem ersten Upload fest. (Quelle: Drittbericht, vor dem Anlegen in der Console gegenprüfen.)
- **Gebühr:** Paid Apps in der EWR, UK, USA, Australien, Japan: 20 % (Neuinstallation) bzw. 25 % plus 5 % Abrechnungsgebühr. Übrige Märkte: 15 % bis 1 Mio. USD Jahresumsatz, danach 30 %. Stand Hilfeseite 21.12.2026.
- **Zahlungsprofil:** Verkauf braucht ein Google-Zahlungsprofil mit Steuerangaben (USt-Id/Steuernummer). Bei Verkauf mit Gewinnabsicht gilt man als **Händler**:
  Play zeigt bei privaten Konten Anschrift und Telefonnummer öffentlich (EWR/UK ab 1.3.2027, Name unter „Angeboten von“). Für Händler Pflicht: Impressum-Angaben,
  Widerrufsbelehrung/Verbraucherrecht, Gewerbeanmeldung und Steuer klären (Steuerberatung). Eine Adresse, die nicht die Privatadresse ist (Geschäftsadresse), vor der Kontoanlage klären.
- **Geschlossener Test:** Laut Google müssen Tester eine bezahlte App auch im offenen/geschlossenen Test kaufen; nur der interne Test (zählt nicht zu den 12) ist frei.
  Mögliche Wege (alle vor Beginn der 14 Tage selbst probieren): (a) Sonderpreis 0 € (Aktionen dauern 1–14 Tage, 30 Tage Pause, daher für 14 Tage Test knapp);
  (b) Promo-Codes (bis 500 pro Quartal und App; ob sie im reinen Closed Test wirken, ist nicht dokumentiert); (c) Tester zahlen den Preis (Rückerstattung innerhalb 2 Std. möglich, danach nur über dich).
  Alternative: ein zweiter, kostenloser Test-Eintrag mit eigenem Paketnamen ist sinnlos, weil die 12-Tester-Pflicht für die echte App gilt.
- **Preis:** einmalig 6,99 € (Entscheidung Joshua, 23.12.2026, gleich in beiden Stores). Play rechnet den Preis je Land um; er lässt sich später ändern.
- **Datenschutz/Support:** Webseite stickpump.de statt GitHub Pages (eigener Thread); die URL kommt ins Store-Listing und in Health Connect. Dieselbe Seite für beide Stores.
- Das Trinkgeld (Play Billing, Berechtigung `BILLING`) wird nicht gebaut.

## Tag der Store-Veröffentlichung: GitHub auslaufen lassen (Entscheidung Joshua: langfristig raus, bis zum echten Release bleibt es)
Bis dahin laufen die GitHub-Betas unverändert. Nichts löschen oder umstellen, bevor die Punkte unten geklärt sind.
1. **Letzte GitHub-Version vorbereiten:** Ein letztes Release mit Hinweis in Update-Bereich und Changelog („Stickpump gibt es jetzt im Play Store / App Store, diese Version erhält keine Updates mehr“) und Anleitung: in der alten App Sicherung erstellen, Play-Version installieren, Sicherung wiederherstellen. Beide Apps können parallel laufen (andere Kennung, getrennte Daten).
2. **Datenwechsel:** Funktioniert über die Sicherungsdatei. `BackupFormat.APP_ID` ist fest `de.gymtracker` und unabhängig von der Kennung, die Wiederherstellung prüft nur diesen Wert. Health Connect und Drive müssen in der Play-Version neu verbunden werden. Vor dem Release einmal mit echter GitHub-Sicherung auf einem Gerät testen (nie geprüft).
3. **Selbst-Update:** Die GitHub-Variante fragt `api.github.com/repos/Joshiw05/stickpump/releases` ab. Wird das Repo privat, liefert die API ohne Anmeldung 404 und die App zeigt „Release nicht gefunden“ bzw. Update-Fehler; installiert bleibt alles lauffähig. Deshalb Punkt 1 *vor* dem Privatschalten veröffentlichen und einige Wochen warten. Die AltStore-Quelle (`altstore.json`) und iOS-Updates (IPA im Release) brechen ebenfalls.
4. **Repo privat schalten:**
   - Lizenz: Umgestellt (PR 33, Stand 23.12.2026): neuer eigener Code steht unter „Alle Rechte vorbehalten“. Bis 4.4.0 veröffentlichte Stände bleiben unter MIT (`docs/LICENSE-MIT-bis-4.4.0.txt`) und in Forks und Kopien nutzbar; Privatschalten widerruft das nicht. Drittdaten behalten ihre Lizenz; auch ein Datenbankanteil unter ODbL (Open Food Facts) muss laut `docs/DATA_SOURCES.md` offen bleiben („liegt mit dem Skript offen im Repo“): vor dem Privatschalten rechtlich prüfen, wie die Pflicht erfüllt wird.
   - **GitHub Actions:** Öffentliche Repos haben kostenlose Minuten, private nur ein Kontingent (Free-Plan 2.000 Minuten im Monat, macOS-Läufer zählen zehnfach, also ca. 200 Mac-Minuten). Die CI-Jobs `ios` und `ipa` laufen auf macOS und sind lang (bis 90 Minuten): Ein privates Repo würde das Kontingent schnell aufbrauchen. Vorher Plan oder Kosten prüfen und iOS-Jobs nur bei Bedarf laufen lassen.
   - **stickpump-ios** checkt den gemeinsamen Code aus diesem Repo öffentlich aus. Bei privatem Repo braucht es ein Token (Deploy-Key oder Secret) im iOS-Repo, sonst bricht sein Build. Das iOS-Repo selbst bliebe öffentlich leer oder wird ebenfalls privat.
   - Issues und die Datenschutz-Verlinkung auf GitHub (`PRIVACY.md`) entfallen; die Adresse kommt dann von stickpump.de.
