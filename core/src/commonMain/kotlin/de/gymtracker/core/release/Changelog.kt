package de.gymtracker.core.release

/** Entwicklungsstand: Alpha war alles vor der Signierung, Beta ab der signierten Veröffentlichung. Ein volles Release ist es noch nicht. */
enum class ReleaseChannel(val label: String) { ALPHA("Alpha"), BETA("Beta") }

data class ReleaseNote(val version: String, val notes: List<String>) {
    val channel: ReleaseChannel get() = Changelog.channelOf(version)
}

object Changelog {
    /** Erste Version mit Beta-Status (Signierung). */
    const val FIRST_BETA = "2.3.0"

    fun channelOf(version: String): ReleaseChannel =
        if (compare(version, FIRST_BETA) >= 0) ReleaseChannel.BETA else ReleaseChannel.ALPHA

    /** Vergleicht Versionsnummern wie "2.3.10" und "2.3.4" zahlenweise; Zusätze nach einem Bindestrich ("-beta.1") zählen nicht. */
    fun compare(a: String, b: String): Int {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** Neueste zuerst. */
    val releases: List<ReleaseNote> = listOf(
        ReleaseNote("4.5.0", listOf(
            "Nährwerte direkt eintragen: Kalorien und Makros der Portion ohne ein Lebensmittel anzulegen",
            "Körperdaten: Messungen mit nur Magermasse, Wasser, Knochen oder Grundumsatz zeigen jetzt ihre Werte",
            "Der Coach zeigt im Gewichtsdiagramm die letzte Messung des Tages wie das Dashboard",
            "Zahlen mit Dezimalkomma statt Punkt, Übungsnamen in den Levels auf Deutsch, Wochenbeschriftung unter den Säulen nicht mehr abgeschnitten",
            "Ein Tipp neben ein Fenster schließt bei offener Tastatur zuerst die Tastatur",
        )),
        ReleaseNote("4.4.0", listOf(
            "Nährwert-Ampel beim Eintragen von Lebensmitteln, nach dem Scan und in der Suche, immer mit Begründung",
            "\"Alle Nährwerte\" zeigt auch Zucker, gesättigtes Fett, Ballaststoffe und Salz für die gewählte Menge",
            "Dashboard: Karte \"Körperzusammensetzung\" mit Fettanteil, geschätzter Muskelmasse und Detailseite (Freigabe der neuen Werte nötig)",
            "Animationen überarbeitet: Kniebeugen zu Kasten und Bank, Kabelrudern, hintere Schulter, Aufrechtrudern",
        )),
        ReleaseNote("4.3.0", listOf(
            "Dashboard: Schritte-Karte aus Health Connect mit Tagesziel und den letzten 7 Tagen (nur Android)",
            "Trainingspläne als .stickpump-Datei teilen und nach einer Vorschau importieren",
            "Eigene Lebensmittel in den Einstellungen auswählen und als Datei exportieren",
            "Uhr: erledigte Sätze ändern, Gewicht in 0,5-kg-Schritten, Flackern behoben, Update direkt auf der Uhr",
            "Uhr: öffnet sich, wenn du am Handy ein Training startest",
            "Übungsliste nur noch mit Krafttraining, Animationen überarbeitet",
            "Fenster beim Barcode-Scan quadratisch, kein doppelter Abstand mehr über der Kopfzeile",
        )),
        ReleaseNote("4.2.0", listOf(
            "Neue Uhr-App für Wear OS: Training starten, Sätze eintragen und beenden, ohne das Handy anzufassen (Anleitung auf GitHub)",
            "Puls und Kalorien von der Uhr stehen danach im Trainingsverlauf",
            "Eine laufende Pause bleibt erhalten, wenn du den Trainings-Bildschirm verlässt",
        )),
        ReleaseNote("4.1.0", listOf(
            "Stickpump gibt es jetzt auch fürs iPhone, installiert wird über AltStore (Anleitung auf GitHub)",
            "iPhone: Warnung, bevor die Signierung nach 7 Tagen abläuft",
            "Doppelten Abschnitt \"Automatische Sicherung\" in den Einstellungen entfernt",
            "Android und iPhone teilen sich jetzt denselben Code, deine Daten bleiben erhalten",
        )),
        ReleaseNote("4.0.1", listOf(
            "Kalorienziel korrigiert: Alltag und Krafttraining zählen getrennt, das Ziel war vorher deutlich zu hoch",
            "Dein gespeichertes Ziel ändert sich erst, wenn du die Einrichtung der Ernährung einmal neu durchgehst",
            "Barcode-Scan erkennt Codes waagerecht und senkrecht",
            "Einstellungen übersichtlicher: Karten mit eigenen Seiten statt einer langen Liste",
        )),
        ReleaseNote("4.0.0", listOf(
            "Neuer App-Teil Ernährung: Tagebuch mit Kalorien und Makros, Wechsel über den runden Button oben rechts",
            "245.000 Lebensmittel ohne Internet durchsuchen, Barcode scannen oder eigene Lebensmittel anlegen",
            "Coach Floribär macht jede Woche einen begründeten Vorschlag, der erst nach deiner Bestätigung gilt",
            "Einstellung für den Startbereich, Auswahl der App-Teile im Onboarding",
            "Behoben: ältere Sicherungen lassen sich wieder einspielen",
        )),
        ReleaseNote("3.2.2", listOf(
            "Deutlich kleinere App: Der Download schrumpft von rund 15 auf rund 3,4 MB, ohne Änderungen am Funktionsumfang",
        )),
        ReleaseNote("3.2.1", listOf(
            "Gewichtsvergleich im Trainingsabschluss als korrekter deutscher Satz, bewegtes Gewicht mit Komma (2,79 t)",
        )),
        ReleaseNote("3.2.0", listOf(
            "In-App-Update: In der Versionsübersicht nach einer neueren Version suchen, die signierte APK aus den GitHub-Releases laden und direkt installieren",
            "Trainingsabschluss: Zum bewegten Gesamtgewicht gibt es einen lustigen, wechselnden Vergleich (z. B. 10.000 Döner gehoben)",
            "Die Suche läuft nur auf Tastendruck; Android prüft die Signatur, Daten bleiben erhalten",
        )),
        ReleaseNote("3.0.0", listOf(
            "Lebhaftere App: Kacheln im Dashboard (Trainings, Gewichtstrend) zoomen beim Antippen zum Ziel-Screen und wieder zurück",
            "Schalter und Filter-Chips mit leichtem Bounce und schnellem Umschalten, Karten geben beim Drücken federnd nach",
            "Karten mit wechselndem Inhalt öffnen und schließen sich weich statt sprunghaft",
            "Stickman-Animationen: Knie und Ellbogen beugen anatomisch richtig",
            "Alle Animationen folgen der Systemeinstellung \"Animationen entfernen\"",
        )),
        ReleaseNote("2.6.0", listOf(
            "Onboarding: direkt nach der Begrüßung die letzte Sicherung aus Google Drive oder einem Ordner zurückholen, die übrigen Schritte entfallen",
            "Nach einer Wiederherstellung wird die Erlaubnis für Health Connect neu eingeholt",
            "Überspringen gilt nur für den aktuellen Schritt; Mann/Frau muss gewählt werden",
            "Sicherungsschritt im Onboarding bietet Google Drive statt der Android-Sicherung an",
        )),
        ReleaseNote("2.5.0", listOf(
            "Optional: automatische Sicherung direkt in dein Google Drive (versteckter App-Bereich, nur diese App kann ihn lesen)",
            "Die Ordner-Sicherung bleibt unverändert; ohne Verbindung sendet die App nichts",
        )),
        ReleaseNote("2.4.1", listOf(
            "Neuer Abschnitt Version in den Einstellungen mit Versionsübersicht und Patchnotes",
            "Alpha/Beta-Kennzeichnung: Alpha vor 2.3.0, Beta ab 2.3.0",
        )),
        ReleaseNote("2.4.0", listOf(
            "Körperanalyse: bewegtes Gewicht je Phase im Vergleich",
            "Spindnummer beim Trainingsstart eintragen, nach dem Training angezeigt",
            "Trainingsabschluss mit Überblick und Floribär",
        )),
        ReleaseNote("2.3.4", listOf(
            "Wochentag im Tagesnamen wird erkannt und nicht doppelt angezeigt",
            "Karte zeigt \"Heute erledigt\" mit Kurzdaten, danach das nächste Training",
        )),
        ReleaseNote("2.3.3", listOf("Geräte (Hersteller) beim Übungstausch als optionaler Zusatz")),
        ReleaseNote("2.3.2", listOf("Supersatz wechselt nach einem Satz automatisch zur Partnerübung")),
        ReleaseNote("2.3.1", listOf(
            "Absturz beim Öffnen einer Übung behoben",
            "Verlauf als kleine Kachel, gegliedert nach Kalenderwoche und Jahr",
        )),
        ReleaseNote("2.3.0", listOf(
            "Trainingsvorschlag nach Wochentag, Trainingstag frei wählbar",
            "Wochenübersicht Mo bis So, gleiche Übungen verschiedener Geräte zusammengefasst",
            "Onboarding mit Planwahl, Muskelfokus, Mann/Frau und Cloud-Sicherung",
            "Hantelbank als Ausstattung, Varianten einarmig/beidarmig/abwechselnd/einbeinig",
            "Realistischere Levellogik",
        )),
        ReleaseNote("2.2.1", listOf("Körperanalyse: Phasen, Gewichtsband, Vergleich von Körperfett und Kraft")),
        ReleaseNote("2.2.0", listOf(
            "Planerzeugung nach Level, optionale Deload-Woche, Glossar, Onboarding",
            "Rekorde, CSV-Export, Health Connect, Vorlagen, Erholungskarte",
        )),
        ReleaseNote("2.1.0", listOf("Vereinfachte Übungsauswahl, neue Startseite")),
        ReleaseNote("2.0.0", listOf("Erstes Major Release \"Stickpump\" mit eigenem Icon")),
    )
}
