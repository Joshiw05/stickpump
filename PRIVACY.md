# Datenschutzerklärung für Stickpump

Stand: 26. Dezember 2026

Stickpump ist eine private Android-App zum Tracken von Krafttraining und Ernährung. Sie wird von einer Privatperson entwickelt und ohne Gewinnabsicht kostenlos angeboten.

## Kurz gesagt

- Alle Trainings- und Ernährungsdaten bleiben auf deinem Gerät.
- Es gibt kein Benutzerkonto, keine Werbung, kein Tracking und keine Analyse-Dienste. Einen Server der App gibt es nur für die freiwillige Funktion „Lebensmittel teilen“ (siehe unten) und nur, wenn du sie ausdrücklich auslöst.
- Es werden keine Daten an den Entwickler oder an Dritte übermittelt oder verkauft.

## Welche Daten die App verarbeitet

Die App speichert lokal auf deinem Gerät, was du selbst einträgst: Trainingspläne, Übungen, Sätze (Gewicht, Wiederholungen, RIR), Notizen, gegessene Lebensmittel, Körpergewicht, Größe, Geburtsjahr und Einstellungen. Die Lebensmitteldatenbank ist Teil der App, Suche und Barcode-Abfrage laufen ohne Internet.

Optional und nur nach deiner Freigabe liest die App über **Health Connect** (Android) oder **Apple Health** (iPhone) Körpergewicht und Körperfettanteil (unter Android zusätzlich die Schritte der letzten 7 Tage fürs Dashboard, ohne sie zu speichern) und kann absolvierte Trainings dorthin schreiben. Diese Daten verlassen dein Gerät dadurch nicht über die App.

Mit der optionalen **Uhr-App** (Wear OS) misst deine Uhr nach deiner Freigabe während des Trainings Puls und Kalorien. Uhr und Handy tauschen Trainingsplan, Sätze, Spindnummer und diese Messwerte über die Google-Play-Dienste direkt miteinander aus. Gespeichert werden sie auf dem Handy, einen Server der App gibt es auch dafür nicht. Tippst du auf der Uhr auf **Uhr-App aktualisieren**, lädt sie die neue Version direkt von GitHub.

## Web-App auf dem iPhone

Die Web-App unter app.stickpump.de speichert alles im privaten Speicher des Browsers auf deinem Gerät. Der Webserver liefert nur die Dateien der App aus und bekommt keine deiner Eingaben. Wie bei jeder Webseite sieht er beim Laden und bei der Suche nach Updates deine IP-Adresse. Der Zugriff auf andere Server ist technisch gesperrt, mit einer Ausnahme: „Lebensmittel teilen“ sendet auf deinen Tipp an stickpump.de. Apple Health nutzt die Web-App nicht.

## Sicherungen

Du entscheidest, ob und wohin gesichert wird:

- **Ordner-Sicherung:** Die App schreibt eine Sicherungsdatei in einen Ordner, den du selbst auswählst (zum Beispiel lokal oder bei einem Cloud-Anbieter deiner Wahl). Für die Übertragung ist dann dieser Anbieter verantwortlich.
- **Android-Sicherung:** Wenn auf deinem Gerät die Android-Sicherung aktiviert ist, kann Android die App-Daten in deinem Google-Konto sichern. Das steuert Android, nicht die App.
- **Google Drive (optional):** Wenn du in den Einstellungen „Mit Google Drive verbinden“ wählst, fragt die App über die Google-Play-Dienste nach der Berechtigung `drive.appdata`. Damit kann die App **ausschließlich** in einem versteckten, privaten App-Ordner deines eigenen Google Drive Sicherungsdateien anlegen, lesen und löschen. Auf deine übrigen Dateien in Google Drive hat die App keinen Zugriff. Die Sicherungen gehen direkt von deinem Gerät zu deinem Google Drive, ohne Umweg über einen Server des Entwicklers. Die Daten aus Google-APIs werden nur für diese Sicherungsfunktion verwendet und nicht weitergegeben. Die Verbindung kannst du jederzeit in der App beenden und in deinem Google-Konto unter „Drittanbieter-Apps mit Kontozugriff“ widerrufen.

Die Nutzung von Daten aus Google-APIs entspricht der [Google API Services User Data Policy](https://developers.google.com/terms/api-services-user-data-policy), einschließlich der Anforderungen zur eingeschränkten Nutzung (Limited Use).

## Lebensmittel teilen (freiwillig)

Unter Einstellungen > Eigene Lebensmittel kannst du ein selbst angelegtes Lebensmittel **mit gültigem Barcode** an die öffentliche Datenbank [Open Food Facts](https://world.openfoodfacts.org) senden. Das passiert nie automatisch, sondern nur, wenn du bei diesem Lebensmittel auf „Teilen“ tippst, die Vorschau „Das wird öffentlich“ gesehen hast, bestätigst, dass die Werte von der Verpackung stammen, und auf „Jetzt senden“ tippst.

- **Was gesendet wird:** Barcode, Name, Kalorien, Eiweiß, Kohlenhydrate und Fett je 100 g, optional die Portionsgröße, die App-Version und die App-Sprache, dazu eine zufällige Installations-ID. Die ID wird einmal auf dem Gerät erzeugt, hat keinen Bezug zu dir oder deinem Gerät und dient nur dazu, dass Open Food Facts bei Missbrauch einzelne Installationen sperren kann, ohne alle Nutzer zu treffen. Auf Wunsch kommt ein Foto der Nährwerttabelle dazu, das du selbst aus deiner Fotogalerie wählst (nur dieses eine Bild, die App liest keine anderen Fotos). Es ist freiwillig, und du bestätigst, dass du es selbst gemacht hast und es unter CC BY-SA 3.0 veröffentlicht wird. Tagebuch, Körpergewicht, Ziele und Trainingsdaten werden nie gesendet.
- **Wohin:** Die App sendet an einen kleinen Vermittler unter `stickpump.de` (Server des Entwicklers bei Hetzner), der das Produkt bei Open Food Facts unter einem gemeinsamen Konto der App einträgt. Er gibt nur neue Barcodes weiter und überschreibt nie einen vorhandenen Eintrag. Der Vermittler speichert keine Inhalte der Anfrage, auch das Foto nicht (er reicht es nur durch). Für die Missbrauchsbegrenzung hält er kurzzeitig (höchstens 24 Stunden) Zähler, die aus IP-Adresse und Installations-ID nur als Prüfsumme abgeleitet sind, und ein Protokoll mit Zeit, Ergebnis und Barcode, ohne IP-Adresse.
- **Öffentlich und dauerhaft:** Bei Open Food Facts sind die Angaben öffentlich und stehen unter der Datenbanklizenz ODbL bzw. der Inhaltslizenz DbCL. Sie lassen sich nicht zurückziehen. Open Food Facts verarbeitet sie nach [seinen Bedingungen](https://world.openfoodfacts.org/terms-of-use). Ein Bezug zu dir wird nicht übermittelt, das Produkt erscheint unter dem Konto der App.
- **Hersteller:** Der Name des Herstellers wird als Marke mitgesendet (er steht bei Open Food Facts bei jedem Produkt). Du trägst ihn selbst ein und er wird an deinem Eintrag gespeichert.
- **Merkt sich die App lokal:** Ob und wann ein Eintrag geteilt wurde, steht nur auf deinem Gerät (in der Datenbank und damit in deiner Sicherung), nicht beim Vermittler.
- **Nur mit weltweit eindeutigem Barcode** (nicht bei eigenen Rezepten, Waagen-Etiketten oder Hausnummern) gibt es „Teilen“. Warum nicht, zeigt die Liste.

## Foto-Erkennung (freiwillig, nur Android)

Unter Einstellungen > Foto-Erkennung kannst du einschalten, dass die App Lebensmittel auf einem Foto erkennt. Ab Werk ist das aus.

- **Fotos bleiben auf dem Gerät:** Das Modell läuft vollständig auf deinem Handy. Weder das Foto noch deine Beschreibung noch das Ergebnis werden gesendet. Die App liest nur das Bild, das du aufnimmst oder auswählst, und löscht ihre Kopie nach der Auswertung.
- **Download des Modells:** Erst wenn du auf „Jetzt laden“ tippst, lädt die App das Modell (3,5 GB) von huggingface.co. Dabei sieht der Anbieter Hugging Face deine IP-Adresse, Daten aus der App werden nicht übertragen. In den Einstellungen kannst du das Modell jederzeit löschen.
- **Gemerkte Auswahl:** Tauschst du ein erkanntes Lebensmittel aus, merkt sich die App das nur auf deinem Gerät. Beim nächsten Mal kannst du es dort löschen.

## Berechtigungen

- **Internet:** für die optionale Google-Drive-Sicherung, für die Update-Suche, für „Lebensmittel teilen“ und für den Download des Modells der Foto-Erkennung (beides nur auf deinen Tipp). Unter Android fragt die App beim Start einmal die öffentliche Release-Liste von GitHub ab (abschaltbar unter Version und Patchnotes > Update, sonst nur auf Tastendruck). Dabei sieht GitHub deine IP-Adresse; es werden keine Daten aus der App übertragen. Eine neue Version wird nie ohne deine Bestätigung installiert. Vor dem Installieren prüft die App die geladene Datei: SHA-256 gegen die Angabe von GitHub, Paketname, Signaturschlüssel (muss derselbe wie der der installierten App sein) und Build-Nummer. Besteht eine Prüfung nicht, wird nichts installiert.
- **Apps installieren:** nur, um ein von dir ausgelöstes Update aus den GitHub-Releases dieser App zu installieren. Android fragt dafür einmal nach.
- **Kamera:** nur für den Barcode-Scan und die freiwillige Foto-Erkennung, erst nach deiner Freigabe. Die Bilder werden auf dem Gerät ausgewertet und nicht dauerhaft gespeichert.
- **Benachrichtigungen, Vordergrunddienst, Vibration:** für Pausen- und Trainings-Timer und den Download des Modells der Foto-Erkennung.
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
