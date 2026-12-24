# Datenschutzerklärung für Stickpump

Stand: 24. Dezember 2026

Stickpump ist eine private Android-App zum Tracken von Krafttraining und Ernährung. Sie wird von einer Privatperson entwickelt und ohne Gewinnabsicht kostenlos angeboten.

## Kurz gesagt

- Alle Trainings- und Ernährungsdaten bleiben auf deinem Gerät.
- Es gibt keinen Server der App, kein Benutzerkonto, keine Werbung, kein Tracking und keine Analyse-Dienste.
- Es werden keine Daten an den Entwickler oder an Dritte übermittelt oder verkauft.

## Welche Daten die App verarbeitet

Die App speichert lokal auf deinem Gerät, was du selbst einträgst: Trainingspläne, Übungen, Sätze (Gewicht, Wiederholungen, RIR), Notizen, gegessene Lebensmittel, Körpergewicht, Größe, Geburtsjahr und Einstellungen. Die Lebensmitteldatenbank ist Teil der App, Suche und Barcode-Abfrage laufen ohne Internet.

Optional und nur nach deiner Freigabe liest die App über **Health Connect** (Android) oder **Apple Health** (iPhone) Körpergewicht und Körperfettanteil (unter Android zusätzlich die Schritte der letzten 7 Tage fürs Dashboard, ohne sie zu speichern) und kann absolvierte Trainings dorthin schreiben. Diese Daten verlassen dein Gerät dadurch nicht über die App.

Mit der optionalen **Uhr-App** (Wear OS) misst deine Uhr nach deiner Freigabe während des Trainings Puls und Kalorien. Uhr und Handy tauschen Trainingsplan, Sätze, Spindnummer und diese Messwerte über die Google-Play-Dienste direkt miteinander aus. Gespeichert werden sie auf dem Handy, einen Server der App gibt es auch dafür nicht. Tippst du auf der Uhr auf **Uhr-App aktualisieren**, lädt sie die neue Version direkt von GitHub.

## Web-App auf dem iPhone

Die Web-App unter app.stickpump.de speichert alles im privaten Speicher des Browsers auf deinem Gerät. Der Webserver liefert nur die Dateien der App aus und bekommt keine deiner Eingaben. Wie bei jeder Webseite sieht er beim Laden und bei der Suche nach Updates deine IP-Adresse. Der Zugriff auf andere Server ist technisch gesperrt. Apple Health nutzt die Web-App nicht.

## Sicherungen

Du entscheidest, ob und wohin gesichert wird:

- **Ordner-Sicherung:** Die App schreibt eine Sicherungsdatei in einen Ordner, den du selbst auswählst (zum Beispiel lokal oder bei einem Cloud-Anbieter deiner Wahl). Für die Übertragung ist dann dieser Anbieter verantwortlich.
- **Android-Sicherung:** Wenn auf deinem Gerät die Android-Sicherung aktiviert ist, kann Android die App-Daten in deinem Google-Konto sichern. Das steuert Android, nicht die App.
- **Google Drive (optional):** Wenn du in den Einstellungen „Mit Google Drive verbinden“ wählst, fragt die App über die Google-Play-Dienste nach der Berechtigung `drive.appdata`. Damit kann die App **ausschließlich** in einem versteckten, privaten App-Ordner deines eigenen Google Drive Sicherungsdateien anlegen, lesen und löschen. Auf deine übrigen Dateien in Google Drive hat die App keinen Zugriff. Die Sicherungen gehen direkt von deinem Gerät zu deinem Google Drive, ohne Umweg über einen Server des Entwicklers. Die Daten aus Google-APIs werden nur für diese Sicherungsfunktion verwendet und nicht weitergegeben. Die Verbindung kannst du jederzeit in der App beenden und in deinem Google-Konto unter „Drittanbieter-Apps mit Kontozugriff“ widerrufen.

Die Nutzung von Daten aus Google-APIs entspricht der [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy), einschließlich der Anforderungen zur eingeschränkten Nutzung (Limited Use).

## Berechtigungen

- **Internet:** für die optionale Google-Drive-Sicherung und für die Update-Suche. Unter Android fragt die App beim Start einmal die öffentliche Release-Liste von GitHub ab (abschaltbar unter Version und Patchnotes > Update, sonst nur auf Tastendruck). Dabei sieht GitHub deine IP-Adresse; es werden keine Daten aus der App übertragen. Eine neue Version wird nie ohne deine Bestätigung installiert. Vor dem Installieren prüft die App die geladene Datei: SHA-256 gegen die Angabe von GitHub, Paketname, Signaturschlüssel (muss derselbe wie der der installierten App sein) und Build-Nummer. Besteht eine Prüfung nicht, wird nichts installiert.
- **Apps installieren:** nur, um ein von dir ausgelöstes Update aus den GitHub-Releases dieser App zu installieren. Android fragt dafür einmal nach.
- **Kamera:** nur für den Barcode-Scan und erst nach deiner Freigabe. Die Bilder werden auf dem Gerät ausgewertet und nicht gespeichert.
- **Benachrichtigungen, Vordergrunddienst, Vibration:** für Pausen- und Trainings-Timer.
- **Körpersensoren, körperliche Aktivität (nur Uhr-App):** für Puls und Kalorien im Training, erst nach deiner Freigabe.
- **Health Connect, Apple Health:** nur nach deiner Freigabe, siehe oben.

## Freiwillige Unterstützung

Unter „Entwickler unterstützen“ (Einstellungen) gibt es einen Knopf, der erst nach deinem Tippen die Seite https://ko-fi.com/stickpump im Browser öffnet. Betrag und Bezahlung laufen dann ausschließlich über Ko-fi und den von dir gewählten Zahlungsanbieter, für die deren Datenschutzerklärungen gelten. Dabei sieht Ko-fi deine IP-Adresse und deine Eingaben dort. Die App übermittelt dabei keine Daten, und mit einer Unterstützung wird nichts freigeschaltet.

## Löschen

Du kannst alle Daten löschen, indem du die App deinstallierst oder ihre Daten in den Android-Einstellungen löschst. Sicherungen in deinem Ordner oder Google Drive löschst du dort selbst. Den versteckten App-Ordner in Google Drive kannst du in Google Drive unter Einstellungen > „Apps verwalten“ leeren.

## Kontakt

Fragen zum Datenschutz bitte über die [Issues im GitHub-Repository](https://github.com/Joshiw05/stickpump/issues) oder an die Support-E-Mail-Adresse, die im Google-Zustimmungsdialog der App angezeigt wird.

## Änderungen

Änderungen an dieser Erklärung werden in diesem Repository veröffentlicht.
