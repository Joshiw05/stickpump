# App Store: Angaben für App Store Connect

Stand 24.12.2026. Alles hier ist Entwurf zum Einfügen. Nichts ist eingereicht. Preis: einmalig 6,99 €, kein Abo, keine In-App-Käufe.

## Stammdaten
| Feld | Wert |
|---|---|
| Name | Stickpump (30 Zeichen max., Name muss frei sein, sonst "Stickpump: Gym Tracker") |
| Bundle-ID | `de.stickpump.app` (nach dem ersten Upload nicht mehr änderbar) |
| SKU | `stickpump-ios` |
| Primäre Sprache | Deutsch, zusätzlich Englisch |
| Kategorie | Gesundheit und Fitness, sekundär: Ernährung (Food & Drink) entfällt, nur Fitness |
| Preis | 6,99 € (Deutschland), übrige Länder automatisch nach Apples Stufen |
| Support-URL | https://stickpump.de/support.html |
| Datenschutz-URL | https://stickpump.de/datenschutz.html |
| Marketing-URL | https://stickpump.de |
| Urheberrecht | 2026 und dein Name |
| Mindest-iOS | 16.0 (steht in `iosApp/project.yml`) |
| Geräte | nur iPhone |

## Deutsch
**Untertitel (30):** Krafttraining und Ernährung
**Werbetext (170):** Trainingsplan, Sätze, Fortschritt und Kalorien an einem Ort. Alles bleibt auf deinem iPhone, ohne Konto und ohne Abo.
**Stichwörter (100):** Krafttraining,Gym,Workout,Trainingsplan,Hypertrophie,Kalorien,Makros,Barcode,Fitness,RIR,Muskelaufbau

**Beschreibung:**
Stickpump ist dein Trainingstagebuch für Kraft und Muskelaufbau, mit Ernährungstagebuch. Einmal bezahlen, keine Werbung, kein Abo, kein Konto. Deine Daten bleiben auf dem iPhone.

Training
- Plan-Generator und eigener Plan-Builder, mit Gym-Profilen und Geräten
- Sätze mit Gewicht, Wiederholungen und RIR, Aufwärmsätze, Drop-Sets, Supersätze
- Progressionsvorschlag mit Begründung aus den letzten Einheiten
- Pausen-Timer mit Mitteilung, Hantelscheiben-Rechner, Übungstausch
- Übungsdatenbank mit Strichfiguren-Animationen

Auswertung
- Wochenvolumen je Muskelgruppe, Stärke-Level auf der Körperkarte, Verlauf und Historie
- Körpergewicht, Körperfett und Schritte aus Apple Health, beendete Trainings zurück nach Apple Health

Ernährung
- Kalorien und Makros, mitgelieferte Lebensmitteldatenbank mit Barcode-Scan, auch offline
- Kalorienziel für Abnehmen, Halten oder Aufbauen, Coach Floribär mit begründetem Vorschlag, den du bestätigst

Datenschutz
Kein Konto, kein Server, kein Tracking. Sicherungen legst du selbst in einem Ordner deiner Wahl ab. Stickpump ersetzt keine ärztliche oder ernährungsmedizinische Beratung.

## English
**Subtitle (30):** Strength training and nutrition
**Promotional text (170):** Plan, log sets, track progress and calories in one place. Everything stays on your iPhone, no account and no subscription.
**Keywords (100):** strength training,gym,workout,workout planner,hypertrophy,calories,macros,barcode,fitness,RIR,muscle

**Description:**
Stickpump is your training log for strength and muscle building, with a food diary. Pay once, no ads, no subscription, no account. Your data stays on your iPhone.

Training
- Plan generator and your own plan builder, with gym profiles and machines
- Sets with weight, reps and RIR, warm-ups, drop sets, supersets
- Progression suggestion with a reason, based on your last sessions
- Rest timer with notification, plate calculator, exercise swap
- Exercise database with stick-figure animations

Progress
- Weekly volume per muscle group, strength levels on a body map, history
- Body weight, body fat and steps from Apple Health, finished workouts written back to Apple Health

Nutrition
- Calories and macros, bundled food database with barcode scan, works offline
- Calorie target for losing, maintaining or gaining weight, coach Floribär with a reasoned suggestion that you confirm

Privacy
No account, no server, no tracking. You choose where backups go. Stickpump does not replace medical or nutrition advice.

**Hinweis:** Keine Herstellernamen von Geräten (Gym80, Hammer Strength, Hoist) in Texten, Screenshots oder Stichwörtern verwenden. Sie sind Marken Dritter und Stichwörter mit fremden Marken lehnt Apple ab (Regel 2.3.7).

## App-Datenschutz (Privacy Nutrition Label)
Auswahl: **Daten werden nicht erfasst.** Begründung: Stickpump hat keinen Server und sendet nichts an den Entwickler oder Dritte. Gesundheitsdaten aus Apple Health bleiben im Gerät und zählen nach Apples Definition nicht als "erfasst". Kein Tracking, keine Drittanbieter-SDKs. Die Datei `iosApp/Sources/PrivacyInfo.xcprivacy` sagt dasselbe.
Optionale Verbindung ins Netz: nur die Update-Suche, im Store-Build nicht vorhanden (siehe unten).

## Altersfreigabe (Fragebogen)
Alles "Nein"/"Keine", außer:
- Gesundheits- oder Wellnessthemen: **Ja** (Fitness und Ernährungstagebuch). Medizinische Hinweise: Nein.
- Kein Glücksspiel, keine nutzergenerierten Inhalte, kein Chat, keine Werbung, kein uneingeschränkter Webzugang.
Erwartet 4+ bis 9+. Das Ergebnis zeigt App Store Connect nach dem Ausfüllen an. Antworte wahrheitsgemäß, es zählt Apples Fragebogen.

## HealthKit
Nutzung: Lesen von Gewicht, Körperfett, Magermasse, Schritte. Schreiben von Trainings (Krafttraining), nur wenn der Nutzer es einschaltet. Zweck: Levels, Verlauf, Körperzusammensetzung, Kalorienziel, Schritte-Karte. Kein Werbezweck, keine Weitergabe, kein iCloud (Regel 5.1.3). Texte stehen in `project.yml` (`NSHealthShareUsageDescription`, `NSHealthUpdateUsageDescription`), die Datenschutzerklärung nennt es.

## Hinweise für die App-Prüfung (Review Notes, Englisch)
> Stickpump is an offline-first strength training and nutrition log. No account, login or server exists, so no demo account is needed. Everything works on first launch; choose the training or nutrition part during onboarding.
> HealthKit: The app reads body weight, body fat, lean body mass and step count to show progress and compute a calorie target, and writes finished workouts as strength training only if the user enables it in Settings. Health data never leaves the device and is not used for advertising.
> Camera: used only to scan food barcodes, images are not stored. The food database (BLS 4.0, CC BY 4.0, and Open Food Facts, ODbL) ships inside the app, so scanning works offline.
> The app has no in-app purchases, no ads, no tracking and no third-party SDKs. The app does not download or execute code. The in-app update check from the GitHub build is not present in this build.

## Händlerstatus (DSA) und Kontaktdaten
Ohne Gewerbe, aber mit festem Preis gilt Joshua nach Apples Sicht in der EU als **Trader**. Dann stehen auf der Produktseite in der EU: Anschrift (oder Postfach), Telefonnummer und E-Mail. Quelle: [Apple, DSA-Trader-Anforderungen](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements). Für Einzelpersonen geht ein **Postfach**, dann muss ein Nachweis (z. B. Rechnung) zeigen, dass es Joshua gehört. Die Anschrift ist für die Anzeige gedacht und ändert nicht die Adresse der Mitgliedschaft. "Kein Trader" anzukreuzen passt bei einer verkauften App nicht und ist Sache der rechtlichen Prüfung.
