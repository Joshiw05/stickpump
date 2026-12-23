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

## Trinkgeld „Entwickler unterstützen“ und Händlerstatus
- Play: Ein Trinkgeld braucht kein Play Billing, wenn 100 % beim Entwickler ankommen und nichts freigeschaltet wird (kein Abzeichen, keine Funktion).
  Ob ein Link auf eine externe Zahlungsseite *innerhalb* der App erlaubt ist, nennt die Seite nicht; vor dem Einbau in der Play-Version klären
  (Play-Support oder Play Billing als Einmalkauf ohne Gegenleistung). Der Link außerhalb der App (README, Store-Seite) ist unkritisch.
- Händlerstatus (EU-Händler/Trader): Wer wiederkehrend Geld verlangt oder annimmt, kann als Händler gelten. Dann zeigt Play bei privaten Konten
  Anschrift und Telefonnummer öffentlich an (EWR/UK ab 1.3.2027, zusätzlich Name unter „Angeboten von“). Falsche Angabe „kein Händler“ kann zur
  Kontosperre führen. Die Einstufung ist rechtlich und gehört vor dem Einbau geklärt.

## Entscheidung: Trinkgeld gehört fest zur Play-Version
Zahlungsweg: **Play Billing**, ein verbrauchbarer In-App-Artikel (mehrere Beträge, z. B. 1/3/5 €), der nichts freischaltet, Gegenleistung nur „Danke“.
Damit entfällt die offene Frage nach dem externen Link. Folgen:
- Google behält Gebühren: In der EWR laut Hilfeseite für einmalige Artikel 20–25 % plus 5 % Abrechnungsgebühr (Stand 21.12.2026, vor Umsetzung neu prüfen).
- Google-Zahlungsprofil (Händlerkonto) mit Steuerangaben ist nötig. Das spricht stark für Händlerstatus (siehe oben): Anschrift und Telefonnummer wären öffentlich.
- Umsetzung später in `:app` (Play Billing Library) hinter derselben Schnittstelle wie auf iOS (`PlatformUi`), Texte und Oberfläche in `:shared` nach Freigabe der Vorschau im Thread „Entwickler unterstützen“. Die GitHub-Variante zeigt keinen Kauf (kein Billing, nur Hinweis/Link), sofern Joshua nichts anderes will.
- Neue Berechtigung `com.android.vending.BILLING` und Eintrag in Datensicherheit (Kaufdaten verarbeitet Google).
