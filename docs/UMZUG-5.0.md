# Umzug auf die neue App-ID (Stickpump 5.0)

Ab 5.0 heißt die Android-App-ID `de.stickpump.app` (vorher `de.gymtracker`), für App und Uhr. Der Signaturschlüssel bleibt gleich.
Android behandelt die neue App als **andere App**: Sie wird **neben** der alten installiert, ein Update über die alte App gibt es nicht.
Die alte App darf erst weg, wenn die Daten in der neuen geprüft sind.

## Was eine Sicherung enthält und was nicht
Enthalten: die ganze Datenbank (Pläne, Trainings, Übungen, Ernährung, Körperdaten), Einstellungen (Einheit, Pausenzeiten, Landmarks, Startbereich), Profil, Körperanalyse.
**Nicht enthalten, danach neu machen:** Berechtigungen (Health Connect, Kamera, Benachrichtigungen, App-Installation), Einstellung der automatischen Sicherung (Ordner, Intervall) und Google-Drive-Anmeldung, Kopplung/Stand der Uhr, Einrichtungs-Status (Onboarding-Hinweise), Unterstützer-Schlüssel und Hinweis-Zähler, **die Wochentags-Zuordnung der Trainingstage** (Ablage `schedule`: welcher Plan-Tag auf welchen Wochentag fällt, Anzeige und Uhr), **eigene Übungsbilder und -videos** (siehe unten) und der Abgleichsstand der Uhr (`watch`, nur technisch).

### Eigene Bilder und Videos
Die Sicherung enthält nur die Verweise (Content-URIs), nie die Dateien. Die App sagt das selbst: "Verlinkte eigene Bilder und Videos sind nicht enthalten." Die URI-Freigabe gehört zusätzlich der alten App und gilt in der neuen nicht. Nach dem Umzug zeigen eigene Bilder und lokale Videos ins Leere und müssen je Übung neu ausgewählt werden. Die Dateien selbst bleiben auf dem Handy. https-Links bleiben gültig. Mitgelieferte Übungsbilder sind nicht betroffen.
Vorher notieren oder fotografieren, bei welchen eigenen Übungen du Medien hinterlegt hast. **Wochentags-Zuordnung vorher notieren** (Plan, Tag, Wochentag), oder sie nach dem Umzug neu setzen.

## Schritte
1. **Alte App:** Einstellungen > "Daten und Sicherung" > "Manuelle Sicherung" > "Sicherung erstellen", Datei an einen Ort legen, der den Umzug überlebt (Download-Ordner/Drive). Zusätzlich die Datei im Projekt `backup/` aufheben.
2. **Neue App 5.0 installieren** (APK von GitHub). Die alte bleibt vorerst. Beim ersten Start die Einrichtung überspringen.
3. **Wiederherstellen:** dort "Wiederherstellen" > "Datei auswählen", die Datei aus Schritt 1 wählen. Sicherungen der alten App (`de.gymtracker`) werden vollständig gelesen, auch ältere Datenbankstände (Test deckt alle älteren Datenbankversionen ab).
4. **Prüfen:** Verlauf (Trainingsanzahl, letztes Training), Pläne, Ernährungstagebuch, Gewichtsverlauf, Einstellungen. Erst wenn alles stimmt, weiter.
5. **Berechtigungen neu:** Health Connect (Berechtigungen für die neue App erteilen; bereits geschriebene Trainings bleiben in Health Connect der alten App zugeordnet), Kamera für den Barcode-Scan, Benachrichtigungen, "Apps installieren" für Updates.
6. **Google Drive:** In der Google Cloud Console einen **neuen Android-OAuth-Client** anlegen: Paketname `de.stickpump.app`, SHA-1 des Release-Schlüssels (siehe `docs/DRIVE_SETUP.md`). Der alte Client gilt nur für die alte App. In der App neu anmelden, Sicherungsordner neu wählen.
7. **Uhr:** Die Uhr-App hat dieselbe neue ID. Die alte Uhr-App kann sich **nicht** darauf aktualisieren. Neue Uhr-APK 5.0 auf der Uhr installieren (wie bisher), danach die alte Uhr-App entfernen. Beide Apps (Handy und Uhr) müssen 5.0 sein, sonst verbinden sie sich nicht.
8. **Alte App deinstallieren** erst nach Schritt 4 bis 7. Danach sind ihre Daten weg.

## Was passiert beim Update aus der alten App?
- **4.7.2 und älter:** Die App findet 5.0, lädt die APK und startet die Installation. Android installiert sie als neue App neben der alten (keine Fehlermeldung, kein Datenverlust). Die alte App zeigt danach weiter "Update verfügbar".
- **Mit der neuen Update-Prüfung (PR 50):** Die Paketprüfung bricht ab ("Paketname passt nicht"), weil es eine andere App ist. Dann die 5.0-APK von GitHub von Hand installieren.
- **Ab 5.0:** Updates innerhalb der neuen App laufen normal, gleicher Paketname, gleicher Schlüssel.
