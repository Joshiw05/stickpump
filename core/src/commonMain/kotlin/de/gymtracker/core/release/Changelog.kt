package de.gymtracker.core.release

import de.gymtracker.core.i18n.tr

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
        ReleaseNote("6.3.11", listOf(
            tr("Gym-Profil: Die Geräteauswahl ist neu geordnet. Je Hersteller gibt es eine Karte mit seinen Serien, und jedes Gerät zeigt seine Animation.", "Gym profile: the machine selection is reorganised. Each manufacturer has a card with its series, and every machine shows its animation."),
            tr("Packung aufteilen: Gewicht und Anzahl der Teile werden je Lebensmittel gespeichert. Beim nächsten Scan kannst du die Menge direkt in Stück eintragen.", "Split package: weight and number of pieces are saved per food. On the next scan you can log the amount in pieces right away."),
        )),
        ReleaseNote("6.3.10", listOf(
            tr("Bankdrücken: Board Press, Guillotine und Pin Press haben eigene Animationen, auch mit gewähltem Griff.", "Bench press: board press, guillotine and pin press have their own animations, also with a chosen grip."),
            tr("Jedes Gerätemodell zeigt in der Auswahl seine Animation.", "Every machine model shows its animation in the list."),
            tr("Auswahl aufgeräumt: Bei der Griffhaltung entfällt „Normal“, und Varianten, die dasselbe meinen, stehen nur noch einmal da (z. B. Seitliche Crunches, Kniebeuge, Schulterdrücken). Schon trainierte Übungen bleiben erhalten.", "Tidier picker: “Standard” is gone from the hand position, and variations that mean the same are listed only once (e.g. oblique crunches, squat, shoulder press). Exercises you have already trained are kept."),
            tr("Andere Hanteln und Kabelgriffe sind normale Ausführungen, das „+“ zum Hinzufügen gibt es nicht mehr.", "Other weights and cable handles are regular variations now, the “+” button to add them is gone."),
            tr("Startseite: Im Wochenraster stehen auch die kommenden Tage der Woche.", "Dashboard: the week grid also shows the remaining days of the week."),
        )),
        ReleaseNote("6.3.9", listOf(
            tr("Körper: Auch Körperfett und Muskelmasse zeigen im Verlauf den 7-Tage-Schnitt, in Kilogramm und in Prozent.", "Body: body fat and muscle mass now show the 7-day average in their charts too, in kilograms and in percent."),
        )),
        ReleaseNote("6.3.8", listOf(
            tr("Auswahlblatt für Übungen neu aufgebaut: Die Animation mit deiner Auswahl bleibt oben stehen, alle Optionen sind sofort sichtbar und nichts klappt mehr auf und zu.", "Exercise picker rebuilt: the animation with your selection stays at the top, all options are visible right away and nothing folds open or closed."),
            tr("Gerätemodelle stehen auf einer eigenen Seite, je Hersteller in einer eigenen Karte mit eigener Farbe. Ein Tipp wählt das Modell und führt zurück.", "Machine models have their own page, with a separate card and colour for each manufacturer. One tap picks the model and takes you back."),
            tr("„Egal“ heißt jetzt „Ohne bestimmtes Modell“.", "“Any” is now called “No specific model”."),
        )),
        ReleaseNote("6.3.7", listOf(
            tr("Gewicht und Wiederholungen: Beim Antippen ist der alte Wert markiert, du kannst ihn direkt überschreiben. Gewichte stehen in allen Feldern mit Komma.", "Weight and reps: tapping a field selects the old value, so you can type over it right away."),
            tr("„Übung hinzufügen“ zeigt oben deine zuletzt benutzten Übungen. Eigene Übungen kannst du dort anlegen, sie werden gleich übernommen.", "“Add exercise” shows your recently used exercises at the top. You can create your own exercises there, and they are added right away."),
            tr("Nach der Spindnummer wird nur noch einmal je Training gefragt. Abschalten geht im Dialog oder unter Einstellungen, Training und Timer.", "You are asked for the locker number only once per workout. Switch it off in the dialog or in Settings, Workout and timer."),
            tr("Beim Suchen nach Lebensmitteln und Übungen ist das Suchfeld sofort aktiv.", "When searching for foods and exercises the search field is active right away."),
            tr("Ernährung: Gelöschte Einträge im Tagebuch lassen sich mit „Rückgängig“ zurückholen.", "Nutrition: deleted diary entries can be brought back with “Undo”."),
        )),
        ReleaseNote("6.3.6", listOf(
            tr("Übung tauschen: Gewicht und Wiederholungen zeigen sofort die Werte der neuen Übung. Bisher standen dort noch die der alten.", "Swapping an exercise: weight and reps show the values of the new exercise right away. Before, the old ones were still shown."),
            tr("Gelöschte Übungen, Sätze und Cardio-Einträge lassen sich 5 Sekunden lang mit „Rückgängig“ zurückholen, im Training und beim Bearbeiten.", "Deleted exercises, sets and cardio entries can be brought back with “Undo” for 5 seconds, during a workout and when editing."),
            tr("„Verwerfen“ legt ein Training mit abgehakten Sätzen für 7 Tage in den Papierkorb. Beim Beenden siehst du, wie viele Sätze noch offen sind.", "“Discard” moves a workout with checked sets to the trash for 7 days. When finishing you see how many sets are still open."),
            tr("Das Training startet schneller: „Letztes Mal“ und Smart Progression erscheinen zusammen mit den Sätzen, die Tabelle rutscht nicht mehr nach unten.", "Workouts start faster: “Last time” and Smart Progression appear together with the sets, and the table no longer moves down."),
            tr("Dashboard: „Training starten“ bleibt beim Laden an seinem Platz und startet immer das angezeigte Training.", "Dashboard: “Start workout” stays in place while loading and always starts the workout shown."),
        )),
        ReleaseNote("6.3.5", listOf(
            tr("Neues Auswahlblatt für Übungen: Hanteln und Stationen sind Knöpfe, darunter steht je Option eine Zeile mit dem gewählten Wert. Antippen klappt sie auf. Besondere Ausführungen wie „Ketten“ oder „Sitzend“ findest du bei „Variante“.", "New picker for exercises: weights and stations are buttons, with one line per option below showing the chosen value. Tap a line to expand it. Special versions such as “Chains” or “Seated” are found under “Type”."),
            tr("„Zuletzt benutzt“ zeigt oben im Auswahlblatt deine letzten drei Ausführungen mit Datum und Gewicht.", "“Recently used” at the top of the picker shows your last three variations with date and weight."),
            tr("Doppelte Einträge zusammengeführt, zum Beispiel „Guillotine“ und „Zum Hals“. Der enge Griff beim Kurzhantel-Bankdrücken steht jetzt bei „Griffweite“. Dein Verlauf bleibt erhalten.", "Merged duplicate entries, for example “Guillotine” and “To the neck”. The narrow grip for the dumbbell bench press is now found under “Grip width”. Your history is kept."),
        )),
        ReleaseNote("6.3.4", listOf(
            tr("Dashboard: Die Kachel „Körper“ bricht bei Gewichten wie 82,22 kg nicht mehr um und bleibt so hoch wie ihre Nachbarin. Der Fettanteil steht jetzt oben neben „Trend“.", "Dashboard: the “Body” tile no longer wraps for weights like 82.22 kg and stays as tall as its neighbour. Body fat now sits at the top next to “Trend”."),
            tr("Übungsdetails: Lange Übungsnamen stehen in zwei Zeilen und werden nicht mehr abgeschnitten.", "Exercise details: long exercise names use two lines and are no longer cut off."),
        )),
        ReleaseNote("6.3.3", listOf(
            tr("Übungsauswahl: Geräte stehen nur noch bei der Ausführung, zu der sie gehören, und ab vier Geräten nach Hersteller gruppiert und eingeklappt. Statt „Allgemein“ heißt die Ausführung dort „Gerät“.", "Exercise picker: machines are only listed under the variation they belong to, and from four machines on they are grouped by manufacturer and collapsed. That variation is now called “Machine” instead of “General”."),
            tr("„Einarmig“, „Beidarmig“, „Abwechselnd“ und „Einbeinig“ sind jetzt Optionen unter der Ausführung, keine eigenen Einträge mehr. Dein Verlauf bleibt erhalten.", "“Single-arm”, “Both-arm”, “Alternating” and “Single-leg” are now options below the variation instead of separate entries. Your history is kept."),
            tr("Der Kabelzug hat jetzt bei mehr Übungen eigene Optionen: einarmig, Griffhaltung oder Griff wie Seil, gerade Stange und SZ-Stange.", "The cable variation now has its own options for more exercises: single-arm, hand position or handle such as rope, straight bar and EZ bar."),
            tr("Sieben Animationen überarbeitet: Haken, Auswahl, Bildschirm- und Kachelwechsel, Listen, rollende Zahlen und der Start der Ernährung sind schneller fertig.", "Reworked seven animations: check mark, selection, screen and tile transitions, lists, rolling numbers and the start of nutrition now finish sooner."),
        )),
        ReleaseNote("6.3.2", listOf(
            tr("Muskelzuordnung aller Übungen durchgesehen und bei 284 angepasst. Trapez und Unterarme zählen jetzt bei Rudern, Klimmzügen und Latziehen mit, das Trapez auch bei Face Pulls, Seitheben und Schulterdrücken, die Unterarme bei allen Curls.", "Reviewed the muscles of all exercises and adjusted 284. Traps and forearms now count for rows, pull-ups and pulldowns, traps also for face pulls, lateral raises and shoulder presses, forearms for all curls."),
            tr("Die Übersichten für Sätze und Erholung rechnen damit auch für bereits eingetragene Trainings neu. Übungen, deren Muskeln du selbst geändert hast, bleiben unverändert.", "The set and recovery overviews are recalculated accordingly, including workouts you already logged. Exercises whose muscles you changed yourself stay as they are."),
            tr("Statt „Primär“ und „Sekundär“ steht bei Übungen jetzt „Hauptfokus“ und „Nebenfokus“.", "Exercises now show “Main focus” and “Secondary focus” instead of “Primary” and “Secondary”."),
        )),
        ReleaseNote("6.3.1", listOf(
            tr("Rund 50 Bauch-, Abduktoren- und Adduktoren-Übungen neu gezeichnet. Übungen mit Drehung, zum Beispiel Russian Twist, Wood Chop, Landmine 180er und Seitstütz, sind jetzt räumlich zu sehen.", "About 50 ab, abductor and adductor exercises redrawn. Exercises with rotation, such as Russian twist, wood chop, landmine 180s and side plank, are now shown in 3D."),
            tr("Neues Gerät: Gym80 Bauchcrunch (3008).", "New machine: Gym80 Abdominal Crunch (3008)."),
            tr("Mehrere Geräte zeigen die Bewegung des echten Geräts: Gym80 5012, 3006 und 3024, Hoist RS-2406, RS-2407, RS-2601, RS-2602 und RPL-5601, Hammer Strength PL-AB und MTSAB.", "Several machines now show the real machine's movement: Gym80 5012, 3006 and 3024, Hoist RS-2406, RS-2407, RS-2601, RS-2602 and RPL-5601, Hammer Strength PL-AB and MTSAB."),
            tr("Neue Übungen: beidarmiger Medizinball-Slam und Rumpfdrehung mit Kettlebell.", "New exercises: two-arm medicine ball slam and kettlebell twist."),
            tr("Crunch diagonal ist eine Ausführung von Crunch. Hüftheben an der Multipresse zählt zum Gesäß. „Sit-up mit Zusatzgewicht und Band“ heißt „Sit-up mit Zusatzgewicht“.", "The cross-body crunch is now a version of the crunch. The Smith machine hip raise counts toward glutes. In German, the weighted sit-up with bands is now simply the weighted sit-up."),
            tr("Anleitungen von fünf Übungen an die neue Ausführung angepasst, zum Beispiel Russian Twist am Kabelzug und Seitbeugen mit Gewichtsball im Stand.", "Instructions of five exercises updated to the new version, for example cable Russian twist and weighted ball side bend, both now standing."),
            tr("34 selten genutzte oder doppelte Bauch- und Adduktoren-Übungen entfernt, darunter Pallof Press (ähnlich: Wood Chop am Kabelzug). Übungen, die du schon benutzt hast, bleiben erhalten.", "Removed 34 rarely used or duplicate ab and adductor exercises, including the Pallof press (similar: cable wood chop). Exercises you have already used are kept."),
            tr("Lebensmitteldatenbank aktualisiert: 249.193 Einträge, 337 neu, darunter 1 über Stickpump geteilte.", "Food database updated: 249,193 entries, 337 new, 1 of them shared through Stickpump."),
        )),
        ReleaseNote("6.3.0", listOf(
            tr("Gym-Profil: Unter „Geräte“ wählst du aus, welche Geräte in deinem Gym stehen, sortiert nach Hersteller und mit Suche. Alle anderen sind im Übungsbrowser, im Plangenerator und beim Übungstausch ausgeblendet, solange dieses Gym ausgewählt ist.", "Gym profile: under “Machines” you choose which machines your gym has, sorted by brand and searchable. All others are hidden in the exercise browser, the plan generator and exercise swaps while this gym is selected."),
            tr("Ohne Auswahl bleibt alles wie bisher. Selbst angelegte Übungen sind immer sichtbar, Pläne und Verlauf ändern sich nicht.", "Without a selection everything stays as before. Exercises you created are always visible; plans and history don't change."),
            tr("Hoist ROC-IT Plate-Loaded ist im Herstellerfilter nur noch eine Serie statt zwei.", "Hoist ROC-IT Plate-Loaded is now one series in the brand filter instead of two."),
            tr("Brustpresse Hoist RS-2301: Der Gewichtsturm steht neben der Person wie am echten Gerät.", "Hoist RS-2301 chest press: the weight stack stands beside the person, as on the real machine."),
            tr("Pullover: Kurzhantel und Langhantel gibt es nur noch in je einer Ausführung.", "Pullover: dumbbell and barbell now come in one version each."),
            tr("Entfernt: Plyo-Liegestütze auf Kettlebells, Uhr-Liegestütz und der Negativ-Pullover mit weitem Griff. Übungen, die du schon benutzt hast, bleiben erhalten.", "Removed: plyo kettlebell push-ups, clock push-up and the wide-grip decline pullover. Exercises you have already used are kept."),
        )),
        ReleaseNote("6.2.6", listOf(
            tr("Drei neue Hoist-Geräte mit Gewichtsscheiben: Hack Squat (RPL-5356), Rudern sitzend (RPL-5203A) und Schulterdrücken (RPL-5501A), je mit eigener Animation und Anleitung.", "Three new plate-loaded Hoist machines: hack squat (RPL-5356), seated mid row (RPL-5203A) and shoulder press (RPL-5501A), each with its own animation and instructions."),
            tr("Der Hoist-Latzug mit Scheiben heißt jetzt wie auf dem Geräteschild RPL-5201A. Deine bisherigen Einträge bleiben erhalten.", "The plate-loaded Hoist lat pulldown is now called RPL-5201A, as on the machine label. Your existing entries are kept."),
            tr("Hoist-Brustpressen neu gezeichnet: Bei der RPL-5301A bewegt sich die aufgesteckte Scheibe mit, bei der RS-2301 sitzen Pressarme und Gewichtsturm wie am echten Gerät.", "Hoist chest presses redrawn: on the RPL-5301A the loaded plate moves along, on the RS-2301 the press arms and weight tower sit as on the real machine."),
            tr("Fliegende auf der Schrägbank: Der hintere Kabelturm passt zur Perspektive, einarmig hängt der freie Arm herunter.", "Incline flyes: the rear cable tower matches the perspective, and in the one-arm version the free arm hangs down."),
            tr("Uhr: Nach dem Beenden jubelt erst Floribär mit dem Überblick, danach kommt deine Spindnummer.", "Watch: after finishing, Floribär cheers with the summary first, then your locker number appears."),
            tr("Die Ausführung „Steile Schrägbank“ bei der Brustpresse schräg ist entfernt.", "The “Steep incline” version of the incline chest press has been removed."),
            tr("Negativ-Bankdrücken zeigt mit gewähltem Griff jetzt die Negativbank vom Kopfende statt einer flachen Bank. Fliegende negativ sind im Neutralgriff gezeichnet.", "Decline bench press with a chosen grip now shows the decline bench from the head end instead of a flat bench. Decline flyes are drawn with a neutral grip."),
            tr("Liegestütze haben einen einheitlichen Stil: Alle Ausführungen mit Körpergewicht sind schräg von oben zu sehen.", "Push-ups share one style: all bodyweight versions are shown at an angle from above."),
            tr("Plan: Ein Trainingstag kann jetzt mehrere Wochentage haben, zum Beispiel Brust am Dienstag und Freitag. Du stellst das im Plan über das Menü am Trainingstag unter „Wochentage festlegen“ ein.", "Plan: a training day can now have several weekdays, for example chest on Tuesday and Friday. Set it in the plan via the training day's menu under “Set weekdays”."),
            tr("„Reihenfolge letztes Mal“ gilt jetzt für alle gleichnamigen Tage eines Plans, auch über mehrere Wochen.", "“Order last time” now applies to all days of a plan with the same name, across weeks too."),
            tr("Erholung: Die Muskeln sind nach verbleibender Zeit sortiert, die längste steht oben.", "Recovery: muscles are sorted by remaining time, longest first."),
            tr("Entfernt: Floor Press mit überkreuztem Bein, Liegestütz zum seitlichen Unterarmstütz und der Untergriff bei erhöhten Liegestützen.", "Removed: leg-over floor press, push-up to side plank, and the underhand grip for elevated push-ups."),
        )),
        ReleaseNote("6.2.5", listOf(
            tr("Aufwärmsätze stehen immer vor den Arbeitssätzen, auch wenn du sie erst später hinzufügst. Das gilt im Training, in der Historie und auf der Uhr.", "Warm-up sets always come before the working sets, even if you add them later. This applies to the workout, the history and the watch."),
            tr("Smart Progression rechnet im laufenden Training mit: Läuft ein Satz deutlich leichter als geplant, steigt der Vorschlag für die übrigen Sätze sofort.", "Smart progression follows the current workout: if a set is clearly easier than planned, the suggestion for the remaining sets goes up right away."),
            tr("Nach dem letzten Satz wechselt die App zur nächsten offenen Übung, auch wenn du die Übung selbst ausgewählt hast oder auf der Uhr bestätigst.", "After the last set the app moves on to the next open exercise, even if you picked the exercise yourself or confirm on the watch."),
            tr("Uhr: Der Wiederholungszähler zählt beim Drücken Hin- und Rückweg nicht mehr doppelt. Zittern und halbe Wiederholungen zählen nicht.", "Watch: the rep counter no longer counts the way out and back twice on presses. Tremor and partial reps are ignored."),
            tr("Bizepscurl liegend am Kabelzug steht nur noch einmal in der Liste. SZ-Stange, gerade Stange, Seil, V-Griff und Einzelgriff wählst du darunter als Griff.", "Lying cable curl is listed only once. Choose EZ bar, straight bar, rope, V-handle or single handle below it as the grip."),
        )),
        ReleaseNote("6.2.4", listOf(
            tr("Die Animationen färben jetzt den Muskel ein, den die Übung trainiert: beim Bankdrücken und bei der Brustpresse die Brust statt der Arme, beim Rudern den Rücken.", "Animations now highlight the muscle the exercise trains: the chest instead of the arms for bench and chest press, the back for rows."),
            tr("„Around the Worlds“ hat eine eigene Bewegung bekommen.", "“Around the worlds” now has its own movement."),
            tr("Brustpresse schräg und negativ neu gezeichnet: Geräte mit Scheiben und mit Gewichtsstapel haben je ihr eigenes Gestell, am Kabelzug kommt das Kabel von hinten unten.", "Incline and decline chest press redrawn: plate-loaded and stack machines each have their own frame, and on the cable station the cable comes from behind and below."),
            tr("Butterfly-Geräte überarbeitet: Arme gehen ganz zusammen, Gewichtsstapel sind mit dem Gerät verbunden, Super Fly mit geneigter Lehne und Scheiben.", "Pec fly machines reworked: arms close fully, weight stacks are connected to the machine, Super Fly with a reclined backrest and plates."),
            tr("Fliegende auf der Schrägbank und der Negativbank zeigen jetzt die richtige Bank, „Mit Drehung“ dreht die Hanteln. Bei „Fliegende negativ“ kannst du zwischen Ober- und Neutralgriff wählen.", "Incline and decline flyes now show the right bench, and “with a twist” rotates the dumbbells. Decline flyes let you choose an overhand or neutral grip."),
            tr("„Abwechselnd“ bewegt bei selbst angelegten Ausführungen jetzt wirklich beide Arme im Wechsel.", "“Alternating” now really moves both arms in turn for variations you created."),
            tr("Liegestütze zeigen Griffweite, Kasten, Gymnastikball und Kurzhanteln. Ober- und Untergriff gibt es jetzt mit erhöhten Händen und mit erhöhten Füßen.", "Push-ups now show grip width, box, exercise ball and dumbbells. Overhand and underhand grips are available with hands or feet elevated."),
            tr("Kabelzug-Crossover von unten und Iron Cross haben eigene Animationen.", "Low cable crossover and iron cross have their own animations."),
            tr("Übungen mit Ketten zeigen die Ketten. „Fliegende mit Körpergewicht“, „Frontheben und Pullover“, der einarmige Floor Press mit großem Bewegungsradius, der Liegestütz am Schlingentrainer und der Gym80 Kabelzug Crossover (4012) sind entfernt.", "Exercises with chains now show the chains. “Bodyweight flyes”, “Front raise and pullover”, the extended range one-arm floor press, the suspended push-up and the Gym80 cable crossover (4012) have been removed."),
            tr("Cardio-Übungen haben keine Muskelgruppe mehr.", "Cardio exercises no longer have a muscle group."),
            tr("Die allgemeine Ausführung einer Maschine zeigt in der Auswahl ihre eigene Animation statt die eines Herstellergeräts.", "In the picker, the general variation of a machine shows its own animation instead of a brand machine."),
        )),
        ReleaseNote(
            "6.2.3",
            listOf(
                tr("Animationen: Bankdrücken, Brustpresse, negative Brustpresse und weitere Geräte nach Durchsicht neu gezeichnet. 30 Übungen haben jetzt ihre eigene Bewegung, zum Beispiel Good Morning, Thruster, Windmühle und Turkish Get-up.", "Animations: bench press, chest press, decline chest press and more machines redrawn after review. 30 exercises now have their own movement, for example good morning, thruster, windmill and Turkish get-up."),
                tr("Unter „Weitere Ausführung anlegen“ stehen nur noch Ausführungen, die es wirklich gibt. Einige Übungsnamen sind klarer.", "“Create another variation” only lists variations that really exist. Some exercise names are clearer."),
                tr("Nach einer Deload-Woche geht es mit dem Gewicht vom letzten normalen Training weiter. Zwei Deloads hintereinander gibt es nicht mehr.", "After a deload week you continue with the weight of your last normal workout. Two deloads in a row no longer happen."),
                tr("Training: Neue Sätze übernehmen die Werte des letzten Arbeitssatzes statt die eines Aufwärm- oder Drop-Satzes. Drop-Sätze bleiben beim richtigen Satz, und erledigte gehen nicht mehr verloren.", "Workout: new sets copy the last working set instead of a warm-up or drop set. Drop sets stay with the right set, and completed ones are no longer lost."),
                tr("Ein abgebrochener Übungstausch ersetzt beim nächsten „Übung hinzufügen“ keine Übung mehr. Wird der letzte Haken entfernt, endet auch der Pausentimer.", "A cancelled exercise swap no longer replaces an exercise the next time you add one. Unticking the last set also ends the rest timer."),
                tr("Die Sicherung enthält jetzt auch Sprache, RIR- und Pausenanzeige, Update-Prüfung und die Wochentage deiner Pläne.", "Backups now include language, RIR and rest display, update check and the weekdays of your plans."),
                tr("CSV-Import liest Uhrzeiten mit AM und PM richtig. Begründungen zeigen bei Einstellung lb auch lb.", "CSV import reads AM and PM times correctly. Explanations use lb when lb is set."),
                tr("Der Barcode-Scanner pausiert, solange du Nährwerte anpasst.", "The barcode scanner pauses while you adjust nutrition values."),
                tr("Englische App: letzte deutsche Texte übersetzt, Lizenzseite auf Englisch, Einzahl und Mehrzahl stimmen.", "English app: remaining German texts translated, licenses page in English, singular and plural are correct."),
            ),
        ),
        ReleaseNote("6.2.2", listOf(
            tr("Laufen, Gehen, Radfahren und andere Ausdauergeräte mit richtigem Bewegungsablauf", "Running, walking, cycling and other cardio machines now move correctly"),
            tr("Wadenheben im Sitzen: Die Fußballen bleiben stehen, nur die Ferse hebt sich", "Seated calf raise: the balls of the feet stay down, only the heels lift"),
            tr("Rund 130 Übungen zeigen jetzt ihre eigene statt einer nur ähnlichen Bewegung", "About 130 exercises now show their own movement instead of a merely similar one"),
        )),
        ReleaseNote("6.2.1", listOf(
            tr("Trainingstage im Plan lassen sich verschieben, am Griff oder über das Tagesmenü", "Training days in a plan can be moved, by the handle or from the day menu"),
            tr("Neue Volumen-Richtwerte nach aktuellen Studien; eigene Werte bleiben", "New volume guidelines based on current studies; your own values are kept"),
            tr("Trainierte Muskeln bei 333 Übungen berichtigt; auch frühere Wochen werden neu berechnet", "Corrected the trained muscles of 333 exercises; earlier weeks are recalculated too"),
        )),
        ReleaseNote("6.2.0", listOf(
            tr("Jeder Übungstyp steht nur noch einmal in der Liste; Hanteln, Geräte und Ausführungen stehen darunter", "Every exercise type is listed only once, with its weights, machines and variations beneath it"),
            tr("Griffweite, Griffhaltung und Griff wählbar, wo es sinnvoll ist, mit eigenem Verlauf und passender Animation", "Choose grip width, hand position and handle where it makes sense, with separate history and matching animation"),
        )),
        ReleaseNote("6.1.2", listOf(
            tr("Die Übungssuche findet Wörter in beliebiger Reihenfolge, auch Gerätenamen wie \"Butterfly Reverse\".", "Exercise search matches words in any order, including machine names such as \"Butterfly Reverse\"."),
            tr("Deutsche und englische Namen treffen in beiden App-Sprachen.", "German and English names match in both app languages."),
        )),
        ReleaseNote("6.1.1", listOf(
            tr("Ausgewählter Kalendertag ist umrandet, gleiche Abstände in der Übungsübersicht", "Selected calendar day is outlined, even spacing in the exercise overview"),
            tr("Reverse Butterfly richtig dargestellt, „Supersatz-Nr.“ ohne Umbruch", "Reverse butterfly animation fixed, superset number field no longer wraps"),
        )),
        ReleaseNote("6.1.0", listOf(
            tr("Neues Aussehen in der ganzen App: Dashboard, Pläne, Auswertung, Ernährung, Einstellungen und erster Start", "New look across the app: dashboard, plans, analysis, nutrition, settings and first start"),
            tr("Im laufenden Training: alle Aktionen sichtbar, Sätze und Vorschlag in Karten, Reihenfolge zum Aufklappen", "Running workout: all actions visible, sets and suggestion in cards, collapsible order"),
            tr("Vorlagen sortiert nach Level und Trainingstagen, runde Auswahl im Dock", "Templates sorted by level and training days, round selection in the dock"),
            tr("Portionsrechner nach dem Scan und Wischen im Dock nach oben zwischen Workout und Ernährung", "Serving calculator after scanning, and swipe up on the dock to switch between workout and nutrition"),
        )),
        ReleaseNote("6.0.2", listOf(
            tr("Animationen einheitlich: Aufklappen, Blätter von unten, Kacheln, Scan und Foto", "Consistent animations: expanding sections, bottom sheets, tiles, scan and photo"),
            tr("Weniger Rechenarbeit: zurück zum Dashboard, Karten, Trainings laden", "Less work for the phone: back to the dashboard, cards, loading workouts"),
        )),
        ReleaseNote("6.0.1", listOf(
            tr("Behoben: richtiger Gewichtsvorschlag nach einem Übungstausch, pünktliches Pausenende bei dunklem Bildschirm", "Fixed: correct weight suggestion after swapping an exercise, rest end on time with the screen off"),
            tr("Uhr: Satz mit einem Tipp hinzufügen, dabei frei wechseln, Knöpfe passen ins Rund", "Watch: add a set with one tap and keep switching pages, buttons fit the round screen"),
            tr("Coach „Warum?“: erklärt, ab wann Wägungen zählen und wann er auswertet", "Coach “Why?”: explains from when weigh-ins count and when it can evaluate"),
            tr("Schneller: Eintippen im Training, Übungssuche, Fortschritt", "Faster: typing during a workout, exercise search, progress"),
        )),
        ReleaseNote("6.0.0", listOf(
            tr("Uhr: Wiederholungen automatisch zählen (Beta), einschalten auf der Uhr", "Watch: count reps automatically (beta), switch it on on the watch"),
        )),
        ReleaseNote("5.15.0", listOf(
            tr("Uhr: Cardio mit Zeit, Distanz, Puls und Kalorien aufzeichnen", "Watch: record cardio with time, distance, heart rate and calories"),
        )),
        ReleaseNote("5.14.0", listOf(
            tr("Zahlen rollen bei Änderungen zum neuen Wert, zum Beispiel Kalorien, Schritte und Gewicht", "Numbers roll to their new value, for example calories, steps and weight"),
        )),
        ReleaseNote("5.13.0", listOf(
            tr("Buttons reagieren sichtbar auf Druck, Dialoge und Menüs öffnen weicher", "Buttons visibly respond to a press, dialogs and menus open more smoothly"),
            tr("Web-App: „Bewegung reduzieren“ wird beachtet", "Web app: respects “Reduce motion”"),
        )),
        ReleaseNote("5.12.0", listOf(
            tr("Uhr: Sätze hinzufügen, Satzart wählen, Gewicht und Wiederholungen eintippen", "Watch: add sets, pick the set type, type weight and reps"),
            tr("Uhr: neue Seite mit Trainingszeit, Puls und Kalorien (nach rechts wischen)", "Watch: new page with workout time, heart rate and calories (swipe right)"),
        )),
        ReleaseNote("5.11.2", listOf(
            tr("Körperfett und Muskelmasse: in der Karte zwischen kg und % umschalten", "Body fat and muscle mass: switch between kg and % in the card"),
            tr("Wechsel zwischen Workout und Ernährung schneller und flüssiger", "Faster, smoother switch between workout and nutrition"),
        )),
        ReleaseNote("5.11.1", listOf(
            tr("Dock: flacher, nur noch Symbole, „Mehr“ hat ein Zahnrad", "Dock: slimmer, icons only, “More” now has a gear"),
        )),
        ReleaseNote("5.11.0", listOf(
            tr("iPhone: Schritte und Gewicht aus Apple Health per Kurzbefehl", "iPhone: steps and weight from Apple Health via shortcut"),
            tr("Dock: flüssiger beim Ziehen", "Dock: smoother while dragging"),
        )),
        ReleaseNote("5.10.0", listOf(
            tr("Cardio als Übungen in Bibliothek, Plan und Training", "Cardio exercises in library, plan and workout"),
            tr("Kalorien eintragen, am Laufband auch die Steigung", "Log calories, and incline on the treadmill"),
        )),
        ReleaseNote("5.9.3", listOf(
            tr("Dock: Auswahl folgt dem Finger und fließt um das Plus", "Dock: the selection follows your finger and flows around the plus"),
            tr("Schnellere Tab-Animation, auch auf Dashboard und Heute", "Faster tab animation, now on Dashboard and Today too"),
        )),
        ReleaseNote("5.9.2", listOf(
            tr("Wischen auf dem Dock wechselt den Tab", "Swipe on the dock to switch tabs"),
            tr("Schwebendes Dock auch in der Ernährung", "Floating dock in nutrition too"),
        )),
        ReleaseNote("5.9.1", listOf(
            tr("Inhalte laufen unter dem Dock durch", "Content scrolls under the dock"),
            tr("Planeditor: beim Ziehen rücken die anderen Übungen zur Seite", "Plan editor: other exercises make room while dragging"),
        )),
        ReleaseNote("5.9.0", listOf(
            tr("Papierkorb: gelöschte Pläne und Trainings 7 Tage wiederherstellen", "Trash: restore deleted plans and workouts for 7 days"),
        )),
        ReleaseNote("5.8.0", listOf(
            tr("Planeditor: Trainingstag duplizieren und Übungen ziehen", "Plan editor: duplicate training days and drag exercises"),
            tr("Training: Reihenfolge vom letzten Mal", "Workout: order from last time"),
            tr("Plangenerator: Periodisierung als Schalter, bis zu 6 Fokusmuskeln", "Plan generator: periodization as a switch, up to 6 focus muscles"),
        )),
        ReleaseNote("5.7.4", listOf(
            tr("Dock als schwebende Insel", "Dock as a floating island"),
            tr("Fortschritt: „Erholung“ ersetzt „Levels“ und „Übungen“", "Progress: “Recovery” replaces “Levels” and “Exercises”"),
            tr("Körperanalyse unter Körperzusammensetzung, Phasen eingeklappt, bewegtes Gewicht im Editor", "Body analysis under body composition, phases collapsed, weight moved in the editor"),
            tr("Pulsverlauf: Werte durch Antippen", "Heart rate chart: tap to read values"),
        )),
        ReleaseNote("5.7.3", listOf(
            tr("Nährwerte nach dem Barcode-Scan anpassen", "Adjust nutrition values after scanning a barcode"),
            tr("Einträge auf einen anderen Tag oder eine andere Mahlzeit kopieren", "Copy entries to another day or meal"),
            tr("Coach „Warum?“: richtiger Anteil protokollierter Tage und klarer Hinweis in der Karenzzeit", "Coach “Why?”: correct share of logged days and a clear note during the settling period"),
        )),
        ReleaseNote("5.7.2", listOf(
            tr("Plangenerator: nur allgemeine Übungen, keine Geräte eines Herstellers", "Plan generator: generic exercises only, no manufacturer machines"),
            tr("3014 Brust-Crossover: Animation jetzt von vorn", "3014 chest crossover: animation now shown from the front"),
        )),
        ReleaseNote("5.7.1", listOf(
            tr("Levels: Die Seite bleibt beim Wischen nicht mehr halb verschoben stehen", "Levels: the page no longer gets stuck halfway while swiping"),
            tr("Deutsche Übungsnamen wie Schulterdrücken oder Bankdrücken zeigen nicht mehr die Kniebeuge-Figur", "German exercise names for presses no longer show the squat figure"),
            tr("Butterfly: starre Griffe, Gewichtsstapel hinter der Person", "Butterfly: fixed handles, weight stack behind the person"),
            tr("3014 Brust-Crossover: Animation an das Gerät angeglichen (Turm vor der Person, Bügel im Bogen nach unten), sekundär zählen die Arme", "3014 chest crossover: animation matches the machine (bars arc downwards); arms now count as secondary"),
            tr("Animation 5012 Bauch: Griffe starr oben am Rückenpolster", "5012 ab animation: handles fixed to the top of the back pad"),
            tr("Gym80-Bauchmaschinen 3008, 3124, 3034 und 4307 entfernt, bereits benutzte bleiben erhalten", "Removed the Gym80 ab machines 3008, 3124, 3034 and 4307; ones you already used are kept"),
            tr("Web-App: Nach jedem Training kannst du freiwillig sichern", "Web app: you can back up after every workout if you like"),
        )),
        ReleaseNote("5.7.0", listOf(
            tr("20 neue Gym80-Übungen mit eigenen Animationen (3024 bis 5012), darunter Twister, Butterfly Reverse, sitzende Beinpresse und Glute Kickback stehend", "20 new Gym80 exercises with their own animations (3024 to 5012), including twister, reverse fly, seated leg press and standing glute kickback"),
            tr("Neue Ansicht von oben für Drehungen und Beinbewegungen, mitarbeitende Muskeln wie Rücken, Brust und Schultern werden eingefärbt", "New top view for rotations and leg movements, assisting muscles such as back, chest and shoulders are highlighted"),
        )),
        ReleaseNote("5.5.0", listOf(
            tr("Körperdaten: neuer Verlauf der Muskelmasse unter Körperfett, umschaltbar zwischen kg und %. Geschätzt aus Magermasse minus Knochenmasse deiner Waage", "Body data: new muscle mass chart below body fat, switchable between kg and %. Estimated from your scale's lean mass minus bone mass"),
        )),
        ReleaseNote("5.4.3", listOf(
            tr("Android: Die Karte Körperzusammensetzung erscheint nicht mehr mit „Erlauben“, wenn schon alles erlaubt ist und nur Werte der Waage fehlen", "Android: the body composition card no longer asks to \"Allow\" when everything is already allowed and only scale values are missing"),
            tr("Trainingskalender: Zurückpfeil oben links wie in den anderen Unterfenstern", "Training calendar: back arrow at the top left like in the other sub-screens"),
        )),
        ReleaseNote("5.4.2", listOf(
            tr("Android: „Erlauben“ bei Körperzusammensetzung und Schritten öffnet die Freigaben in Health Connect, wenn Android die Anfrage nicht mehr zeigt", "Android: \"Allow\" for body composition and steps opens the permissions in Health Connect when Android no longer shows the request"),
        )),
        ReleaseNote("5.4.1", listOf(
            tr("Web-App: friert nicht mehr ein, wenn man markierten Text überschreibt", "Web app: no longer freezes when you type over selected text"),
            tr("Web-App: Anleitungen der Geräte sind auf Englisch auch wirklich englisch", "Web app: machine instructions are now in English when the app is"),
        )),
        ReleaseNote("5.4.0", listOf(
            tr("Android: Mahlzeiten per Foto eintragen. Läuft auf dem Handy und ist ab Werk aus: Einstellungen der Ernährung > Foto-Erkennung", "Android: log meals by photo. Runs on your phone and is off by default: nutrition settings > Photo recognition"),
            tr("Einrichtung: Wiederherstellen aus einem Ordner findet auch von Hand erstellte Sicherungen", "Setup: restoring from a folder also finds backups you created by hand"),
            tr("Wadenheben: neue Animationen für Gym80 3018 und das neue Gerät Hoist RPL-5363, freie Varianten entfernt", "Calf raises: new animations for Gym80 3018 and the new machine Hoist RPL-5363, free variants removed"),
        )),
        ReleaseNote("5.3.0", listOf(
            tr("Tagebuch: Vortag übernehmen, Mahlzeiten als Vorlage speichern, Menge in Gramm oder Portionen", "Diary: copy yesterday, save meals as templates, amount in grams or portions"),
            tr("Training: Die Tastatur bleibt beim Eintragen offen, Sätze lassen sich auf eine andere Übung übertragen", "Workout: the keyboard stays open while logging, sets can be moved to another exercise"),
            tr("Neue Übungen und Geräte: Seitliches Rumpfheben, Dragon Flag, Gym80 3036 und 3041, Hoist RPL-5301A", "New exercises and machines: side crunch, dragon flag, Gym80 3036 and 3041, Hoist RPL-5301A"),
            tr("Web-App: Mitteilung im Training auf dem Sperrbildschirm, Weiter-Leiste, Grafik nach dem Entsperren", "Web app: workout notification on the lock screen, Next bar, display restored after unlocking"),
        )),
        ReleaseNote("5.2.0", listOf(
            tr("Einstellungen: alle Unterseiten im neuen Design mit Karten und kürzeren Texten", "Settings: all pages in the new card design with shorter texts"),
            tr("Schritte: Das Tagesziel stellst du jetzt direkt auf der Schritte-Seite ein", "Steps: set your daily goal right on the steps page"),
        )),
        ReleaseNote("5.1.3", listOf(
            tr("Web-App: Sicherungen, CSV-Dateien, Pläne, Fotos und Videos lassen sich jetzt auch auf dem iPhone auswählen", "Web app: backups, CSV files, plans, photos and videos can now be chosen on the iPhone too"),
            tr("Web-App: Beim Einlesen steht der Stand auf der Seite, Fehler nennen den Grund", "Web app: reading a file shows its status, errors name the reason"),
        )),
        ReleaseNote("5.1.2", listOf(
            tr("Web-App: startet jetzt auch mit iOS 27.2, dort blieb die Seite weiß", "Web app: now also starts on iOS 27.2, where the page stayed white"),
            tr("Web-App: Startfehler zeigen eine Meldung mit „Neu laden“", "Web app: start errors show a message with “Reload”"),
            tr("Web-App: Einrichtung passt auch für Chrome und andere Browser auf dem iPhone", "Web app: setup guide also fits Chrome and other browsers on the iPhone"),
        )),
        ReleaseNote("5.1.1", listOf(
            tr("Ernährung: ohne großen Plus-Knopf in der Leiste. Eintragen über das Plus an der Mahlzeit", "Nutrition: no large plus button in the bar. Add food with the plus on each meal"),
            tr("Mahlzeiten beginnen alle am gleichen linken Rand, der Pfeil steht rechts neben den Kalorien", "All meals start at the same left edge, the arrow sits to the right of the calories"),
        )),
        ReleaseNote("5.1.0", listOf(
            tr("Mehr zeigt in Workout und Ernährung direkt die Einstellungen", "More shows the settings directly, in workout and nutrition"),
            tr("Eigene Lebensmittel löschen (mit Rückgängig), Hersteller eintragen, Liste nach geteilt und nicht geteilt getrennt", "Delete custom foods (with undo), add a brand, list split into shared and not shared"),
            tr("Teilen nur mit geeignetem Barcode und Hersteller, sonst steht der Grund da", "Sharing needs a suitable barcode and a brand, otherwise the reason is shown"),
            tr("Barcode-Scan: rund 3.400 Produkte mehr", "Barcode scan: about 3,400 more products"),
            tr("Web-App: Hinweis, wie du Stickpump als App installierst", "Web app: hint on how to install Stickpump as an app"),
            tr("Update-Anzeige: Änderungen lesbar formatiert, mit antippbaren Links", "Update view: readable changes with tappable links"),
            tr("Schlüssel für Mitwirkende liegt in den verborgenen Entwickleroptionen", "Contributor key moved to the hidden developer options"),
        )),
        ReleaseNote("5.0.0", listOf(
            tr("Android: neue App-ID. Die App liegt neben der alten und startet leer. Sicherung aus der alten App einlesen, die alte erst danach löschen", "Android: new app ID. The app sits next to the old one and starts empty. Restore a backup from the old app, delete the old one only afterwards"),
            tr("iPhone: Stickpump läuft als Web-App unter app.stickpump.de", "iPhone: Stickpump runs as a web app at app.stickpump.de"),
            tr("Heute: Tage per Wischen wechseln, übersichtlichere Mahlzeiten", "Today: swipe between days, clearer meals"),
            tr("Eigene Lebensmittel mit Barcode freiwillig an Open Food Facts senden, auf Wunsch mit Foto", "Voluntarily send your own foods with a barcode to Open Food Facts, with a photo if you like"),
            tr("Android: Update-Suche beim Start (abschaltbar) und sichtbare Echtheitsprüfung vor dem Installieren", "Android: update check on start (can be switched off) and a visible authenticity check before installing"),
            tr("Entwickler unterstützen: freiwilliger Ko-fi-Link, alle Funktionen bleiben kostenlos", "Support the developer: voluntary Ko-fi link, every feature stays free"),
        )),
        ReleaseNote("4.7.2", listOf(
            tr("Englisch: Die Ausführungshinweise der Geräte (Hoist, Hammer Strength, Gym80) gibt es auf Englisch", "English: the how-to steps of the machines (Hoist, Hammer Strength, Gym80) are available in English"),
            tr("iPhone: Die Texte der Berechtigungen für Kamera und Health stehen auf Deutsch und Englisch", "iPhone: the permission texts for camera and Health are available in German and English"),
        )),
        ReleaseNote("4.7.1", listOf(
            tr("Englisch: Alle Texte folgen jetzt der Sprache der App, auch wenn das Handy auf Deutsch steht (Dashboard, Mehr, Training starten, Kalender, laufendes Training, Menüs und Dialoge)", "English: all texts now follow the app language, even when the phone is set to German (dashboard, more, start workout, calendar, running workout, menus and dialogs)"),
            tr("Wochentage in Kürzeln, Benachrichtigungen des Pausentimers und die Uhr-App folgen der App-Sprache; die Uhr übernimmt sie vom Handy", "Weekday abbreviations, rest timer notifications and the watch app follow the app language; the watch takes it from the phone"),
            tr("Varianten wie „Einarmig“ erscheinen auf Englisch, iPhone: Sprachwechsel gilt nach dem Neuöffnen der App", "Variants like “Single-arm” appear in English; iPhone: a language change applies after reopening the app"),
        )),
        ReleaseNote("4.7.0", listOf(
            tr("Die Schritte-Karte öffnet eine eigene Seite mit Woche, Monat und 3 Monaten: Balken antippen zeigt den Tageswert, dazu Durchschnitt, bester Tag, erreichte Ziele und Summe", "The steps card opens its own page with week, month and 3 months: tap a bar for the daily value, plus average, best day, goal days and total"),
            tr("Tagesziel für Schritte einstellbar, im Onboarding und unter Einstellungen > Gesundheit (Stickpump zählt keine Schritte selbst, sie kommen aus dem Gesundheitsdienst)", "Daily step goal is adjustable, in onboarding and under Settings > Health (Stickpump does not count steps itself, they come from the health service)"),
            tr("Behoben: weißer Punkt am Ende des Fortschrittsbalkens bei 0 Schritten", "Fixed: white dot at the end of the progress bar at 0 steps"),
        )),
        ReleaseNote("4.6.1", listOf(
            tr("Englisch: Zahlen mit Tausenderkomma und Dezimalpunkt auch im Kalorienziel und Coach, Fenster zum Gewichtsstapel, Training starten, Körperdaten-Eintrag und Sicherungs-Fehlermeldungen übersetzt", "English: numbers with thousands comma and decimal point also in the calorie target and coach, weight stack dialog, start workout, body data entry and backup error messages translated"),
        )),
        ReleaseNote("4.6.0", listOf(
            tr("Die App gibt es jetzt auch auf Englisch: Sprache im Onboarding und in den Einstellungen wählen, beim ersten Start gilt die Gerätesprache", "The app is now also available in English: choose the language in onboarding and in Settings, on first start the device language applies"),
            tr("Übungsnamen und Anleitungen, Datumsangaben, Zahlen und Patchnotes folgen der gewählten Sprache; Lebensmittelnamen bleiben in ihrer Originalsprache", "Exercise names and instructions, dates, numbers and patch notes follow the chosen language; food names stay in their original language"),
            tr("Die Uhr-App folgt der Sprache der Uhr", "The watch app follows the language of the watch"),
        )),
        ReleaseNote("4.5.0", listOf(
            tr("Nährwerte direkt eintragen: Kalorien und Makros der Portion ohne ein Lebensmittel anzulegen", "Log nutrition values directly: calories and macros of the portion without creating a food"),
            tr("Körperdaten: Messungen mit nur Magermasse, Wasser, Knochen oder Grundumsatz zeigen jetzt ihre Werte", "Body data: measurements with only lean mass, water, bone or basal metabolic rate now show their values"),
            tr("Der Coach zeigt im Gewichtsdiagramm die letzte Messung des Tages wie das Dashboard", "The coach shows the last measurement of the day in the weight chart, like the dashboard"),
            tr("Zahlen mit Dezimalkomma statt Punkt, Übungsnamen in den Levels auf Deutsch, Wochenbeschriftung unter den Säulen nicht mehr abgeschnitten", "Numbers with a decimal comma instead of a point, exercise names in Levels in German, week labels under the bars no longer cut off"),
            tr("Ein Tipp neben ein Fenster schließt bei offener Tastatur zuerst die Tastatur", "A tap outside a dialog closes the keyboard first when it is open"),
        )),
        ReleaseNote("4.4.0", listOf(
            tr("Nährwert-Ampel beim Eintragen von Lebensmitteln, nach dem Scan und in der Suche, immer mit Begründung", "Nutrition traffic light when logging foods, after the scan and in search, always with a reason"),
            tr("\"Alle Nährwerte\" zeigt auch Zucker, gesättigtes Fett, Ballaststoffe und Salz für die gewählte Menge", "\"All nutrition values\" also shows sugar, saturated fat, fiber and salt for the chosen amount"),
            tr("Dashboard: Karte \"Körperzusammensetzung\" mit Fettanteil, geschätzter Muskelmasse und Detailseite (Freigabe der neuen Werte nötig)", "Dashboard: \"Body composition\" card with body fat, estimated muscle mass and a detail page (permission for the new values needed)"),
            tr("Animationen überarbeitet: Kniebeugen zu Kasten und Bank, Kabelrudern, hintere Schulter, Aufrechtrudern", "Animations reworked: squats to box and bench, cable rows, rear delts, upright rows"),
        )),
        ReleaseNote("4.3.0", listOf(
            tr("Dashboard: Schritte-Karte aus Health Connect mit Tagesziel und den letzten 7 Tagen (nur Android)", "Dashboard: steps card from Health Connect with daily goal and the last 7 days (Android only)"),
            tr("Trainingspläne als .stickpump-Datei teilen und nach einer Vorschau importieren", "Share training plans as a .stickpump file and import them after a preview"),
            tr("Eigene Lebensmittel in den Einstellungen auswählen und als Datei exportieren", "Select custom foods in Settings and export them as a file"),
            tr("Uhr: erledigte Sätze ändern, Gewicht in 0,5-kg-Schritten, Flackern behoben, Update direkt auf der Uhr", "Watch: edit completed sets, weight in 0.5 kg steps, flicker fixed, update directly on the watch"),
            tr("Uhr: öffnet sich, wenn du am Handy ein Training startest", "Watch: opens when you start a workout on the phone"),
            tr("Übungsliste nur noch mit Krafttraining, Animationen überarbeitet", "Exercise list now only with strength training, animations reworked"),
            tr("Fenster beim Barcode-Scan quadratisch, kein doppelter Abstand mehr über der Kopfzeile", "Barcode scan window square, no double spacing above the header anymore"),
        )),
        ReleaseNote("4.2.0", listOf(
            tr("Neue Uhr-App für Wear OS: Training starten, Sätze eintragen und beenden, ohne das Handy anzufassen (Anleitung auf GitHub)", "New watch app for Wear OS: start workouts, log sets and finish without touching the phone (guide on GitHub)"),
            tr("Puls und Kalorien von der Uhr stehen danach im Trainingsverlauf", "Heart rate and calories from the watch then appear in the workout history"),
            tr("Eine laufende Pause bleibt erhalten, wenn du den Trainings-Bildschirm verlässt", "A running rest is kept when you leave the workout screen"),
        )),
        ReleaseNote("4.1.0", listOf(
            tr("Stickpump gibt es jetzt auch fürs iPhone, installiert wird über AltStore (Anleitung auf GitHub)", "Stickpump is now also available for iPhone, installed via AltStore (guide on GitHub)"),
            tr("iPhone: Warnung, bevor die Signierung nach 7 Tagen abläuft", "iPhone: warning before signing expires after 7 days"),
            tr("Doppelten Abschnitt \"Automatische Sicherung\" in den Einstellungen entfernt", "Removed duplicate \"Automatic backup\" section in Settings"),
            tr("Android und iPhone teilen sich jetzt denselben Code, deine Daten bleiben erhalten", "Android and iPhone now share the same code, your data is kept"),
        )),
        ReleaseNote("4.0.1", listOf(
            tr("Kalorienziel korrigiert: Alltag und Krafttraining zählen getrennt, das Ziel war vorher deutlich zu hoch", "Calorie target corrected: daily life and strength training are counted separately, the target was clearly too high before"),
            tr("Dein gespeichertes Ziel ändert sich erst, wenn du die Einrichtung der Ernährung einmal neu durchgehst", "Your saved target only changes once you go through the nutrition setup again"),
            tr("Barcode-Scan erkennt Codes waagerecht und senkrecht", "Barcode scan recognizes codes horizontally and vertically"),
            tr("Einstellungen übersichtlicher: Karten mit eigenen Seiten statt einer langen Liste", "Settings clearer: cards with their own pages instead of one long list"),
        )),
        ReleaseNote("4.0.0", listOf(
            tr("Neuer App-Teil Ernährung: Tagebuch mit Kalorien und Makros, Wechsel über den runden Button oben rechts", "New app part Nutrition: diary with calories and macros, switch with the round button at the top right"),
            tr("245.000 Lebensmittel ohne Internet durchsuchen, Barcode scannen oder eigene Lebensmittel anlegen", "Search 245,000 foods offline, scan barcodes or create your own foods"),
            tr("Coach Floribär macht jede Woche einen begründeten Vorschlag, der erst nach deiner Bestätigung gilt", "Coach Floribär makes a reasoned suggestion every week that only applies after your confirmation"),
            tr("Einstellung für den Startbereich, Auswahl der App-Teile im Onboarding", "Setting for the start area, choice of app parts in onboarding"),
            tr("Behoben: ältere Sicherungen lassen sich wieder einspielen", "Fixed: older backups can be restored again"),
        )),
        ReleaseNote("3.2.2", listOf(
            tr("Deutlich kleinere App: Der Download schrumpft von rund 15 auf rund 3,4 MB, ohne Änderungen am Funktionsumfang", "Much smaller app: the download shrinks from about 15 to about 3.4 MB, with no change in features"),
        )),
        ReleaseNote("3.2.1", listOf(
            tr("Gewichtsvergleich im Trainingsabschluss als korrekter deutscher Satz, bewegtes Gewicht mit Komma (2,79 t)", "Weight comparison in the workout summary as a correct German sentence, weight moved with a comma (2.79 t)"),
        )),
        ReleaseNote("3.2.0", listOf(
            tr("In-App-Update: In der Versionsübersicht nach einer neueren Version suchen, die signierte APK aus den GitHub-Releases laden und direkt installieren", "In-app update: look for a newer version in the version overview, download the signed APK from the GitHub releases and install it directly"),
            tr("Trainingsabschluss: Zum bewegten Gesamtgewicht gibt es einen lustigen, wechselnden Vergleich (z. B. 10.000 Döner gehoben)", "Workout summary: the total weight moved comes with a funny, changing comparison (e.g. 10,000 doner kebabs lifted)"),
            tr("Die Suche läuft nur auf Tastendruck; Android prüft die Signatur, Daten bleiben erhalten", "The search only runs on tap; Android checks the signature, data is kept"),
        )),
        ReleaseNote("3.0.0", listOf(
            tr("Lebhaftere App: Kacheln im Dashboard (Trainings, Gewichtstrend) zoomen beim Antippen zum Ziel-Screen und wieder zurück", "Livelier app: dashboard tiles (workouts, weight trend) zoom to the target screen when tapped and back again"),
            tr("Schalter und Filter-Chips mit leichtem Bounce und schnellem Umschalten, Karten geben beim Drücken federnd nach", "Switches and filter chips with a slight bounce and quick toggling, cards give way springily when pressed"),
            tr("Karten mit wechselndem Inhalt öffnen und schließen sich weich statt sprunghaft", "Cards with changing content open and close smoothly instead of abruptly"),
            tr("Stickman-Animationen: Knie und Ellbogen beugen anatomisch richtig", "Stick figure animations: knees and elbows bend anatomically correctly"),
            tr("Alle Animationen folgen der Systemeinstellung \"Animationen entfernen\"", "All animations follow the system setting \"Remove animations\""),
        )),
        ReleaseNote("2.6.0", listOf(
            tr("Onboarding: direkt nach der Begrüßung die letzte Sicherung aus Google Drive oder einem Ordner zurückholen, die übrigen Schritte entfallen", "Onboarding: restore the last backup from Google Drive or a folder right after the welcome, the other steps are skipped"),
            tr("Nach einer Wiederherstellung wird die Erlaubnis für Health Connect neu eingeholt", "After a restore, the permission for Health Connect is requested again"),
            tr("Überspringen gilt nur für den aktuellen Schritt; Mann/Frau muss gewählt werden", "Skip only applies to the current step; male/female must be chosen"),
            tr("Sicherungsschritt im Onboarding bietet Google Drive statt der Android-Sicherung an", "The backup step in onboarding offers Google Drive instead of Android backup"),
        )),
        ReleaseNote("2.5.0", listOf(
            tr("Optional: automatische Sicherung direkt in dein Google Drive (versteckter App-Bereich, nur diese App kann ihn lesen)", "Optional: automatic backup straight to your Google Drive (hidden app area, only this app can read it)"),
            tr("Die Ordner-Sicherung bleibt unverändert; ohne Verbindung sendet die App nichts", "The folder backup stays unchanged; without a connection the app sends nothing"),
        )),
        ReleaseNote("2.4.1", listOf(
            tr("Neuer Abschnitt Version in den Einstellungen mit Versionsübersicht und Patchnotes", "New Version section in Settings with version overview and patch notes"),
            tr("Alpha/Beta-Kennzeichnung: Alpha vor 2.3.0, Beta ab 2.3.0", "Alpha/beta label: alpha before 2.3.0, beta from 2.3.0"),
        )),
        ReleaseNote("2.4.0", listOf(
            tr("Körperanalyse: bewegtes Gewicht je Phase im Vergleich", "Body analysis: weight moved per phase in comparison"),
            tr("Spindnummer beim Trainingsstart eintragen, nach dem Training angezeigt", "Enter the locker number when starting a workout, shown after the workout"),
            tr("Trainingsabschluss mit Überblick und Floribär", "Workout summary with overview and Floribär"),
        )),
        ReleaseNote("2.3.4", listOf(
            tr("Wochentag im Tagesnamen wird erkannt und nicht doppelt angezeigt", "Weekday in the day name is recognized and not shown twice"),
            tr("Karte zeigt \"Heute erledigt\" mit Kurzdaten, danach das nächste Training", "Card shows \"Done today\" with key data, then the next workout"),
        )),
        ReleaseNote("2.3.3", listOf(tr("Geräte (Hersteller) beim Übungstausch als optionaler Zusatz", "Machines (manufacturers) in exercise swap as an optional extra"))),
        ReleaseNote("2.3.2", listOf(tr("Supersatz wechselt nach einem Satz automatisch zur Partnerübung", "Superset switches to the partner exercise automatically after a set"))),
        ReleaseNote("2.3.1", listOf(
            tr("Absturz beim Öffnen einer Übung behoben", "Fixed a crash when opening an exercise"),
            tr("Verlauf als kleine Kachel, gegliedert nach Kalenderwoche und Jahr", "History as a small tile, organized by calendar week and year"),
        )),
        ReleaseNote("2.3.0", listOf(
            tr("Trainingsvorschlag nach Wochentag, Trainingstag frei wählbar", "Workout suggestion by weekday, training day freely selectable"),
            tr("Wochenübersicht Mo bis So, gleiche Übungen verschiedener Geräte zusammengefasst", "Week overview Mon to Sun, same exercises on different machines combined"),
            tr("Onboarding mit Planwahl, Muskelfokus, Mann/Frau und Cloud-Sicherung", "Onboarding with plan choice, muscle focus, male/female and cloud backup"),
            tr("Hantelbank als Ausstattung, Varianten einarmig/beidarmig/abwechselnd/einbeinig", "Bench as equipment, single-arm/both-arm/alternating/single-leg variants"),
            tr("Realistischere Levellogik", "More realistic level logic"),
        )),
        ReleaseNote("2.2.1", listOf(tr("Körperanalyse: Phasen, Gewichtsband, Vergleich von Körperfett und Kraft", "Body analysis: phases, weight band, comparison of body fat and strength"))),
        ReleaseNote("2.2.0", listOf(
            tr("Planerzeugung nach Level, optionale Deload-Woche, Glossar, Onboarding", "Plan generation by level, optional deload week, glossary, onboarding"),
            tr("Rekorde, CSV-Export, Health Connect, Vorlagen, Erholungskarte", "Records, CSV export, Health Connect, templates, recovery card"),
        )),
        ReleaseNote("2.1.0", listOf(tr("Vereinfachte Übungsauswahl, neue Startseite", "Simplified exercise choice, new home screen"))),
        ReleaseNote("2.0.0", listOf(tr("Erstes Major Release \"Stickpump\" mit eigenem Icon", "First major release \"Stickpump\" with its own icon"))),
    )
}
