# Animationsstil

Stand aus dem Code. GIFs erzeugt das Repo nicht: Alle Animationen zeichnet Compose zur Laufzeit.
Pfade: `core/…/machines` = `core/src/commonMain/kotlin/de/gymtracker/core/machines`,
`ui/…` = `shared/src/commonMain/kotlin/de/gymtracker/ui`.

## Quelldateien

| Datei | Inhalt |
|---|---|
| `core/…/machines/Motion.kt` | Datenmodell (`MotionSpec`), Posen, Zeichenelemente, Tempo einer Wiederholung |
| `core/…/machines/MotionLibrary.kt`, `FreeMotions.kt`, `MachineMotions.kt` | Die einzelnen Bewegungen |
| `core/…/machines/MotionResolver.kt` | Zuordnung Übung zu Bewegung |
| `ui/common/MotionAnimation.kt` | Renderer: Farben, Spur, Schein, Zyklusdauer |
| `ui/common/Floribaer.kt` | Maskottchen |
| `ui/common/StickMotion.kt` | UI-Federn, Switch, Bounce, Kachel-Zoom |
| `ui/nav/NavMotion.kt` | Bildschirmübergänge |
| `ui/nutrition/AppParts.kt` | Wellen-Übergang Workout/Ernährung |
| `ui/theme/Theme.kt` | Farben und Formen |

## Farben

### Strichfigur (`MotionAnimation`)

| Rolle | Farbe |
|---|---|
| Hintergrund | `surfaceVariant` |
| Körper | `onSurface` |
| Ferne Körperseite | `onSurface`, 45 % |
| Arbeitende Gliedmaßen | `appColors.coral` |
| Schein darunter | Koralle 22 %, 2,4 Einheiten breiter |
| Bewegungsspur | Koralle 10 % (Phase −0,05) und 18 % (Phase −0,025) |
| Gerät fest / bewegt | `onSurfaceVariant`, 55 % / 90 % |
| Boden | `outlineVariant` |
| Schatten | Schwarz 22 % |

### Theme-Werte

| Token | Hell | Dunkel |
|---|---|---|
| coral | `#FF8A65` | `#FF8A65` |
| green | `#3DAA6F` | `#4CC38A` |
| violet | `#8B7BD8` | `#9D8DF0` |
| primary | `#111111` | `#FFFFFF` |
| secondary | `#D9593A` | `#FF8A65` |
| surface | `#F5F5F5` | `#1E1E1E` |
| onSurface | `#111111` | `#F2F2F2` |
| surfaceVariant | `#E9E9E9` | `#333333` |
| onSurfaceVariant | `#616161` | `#A6A6A6` |
| outlineVariant | `#E0E0E0` | `#3D3D3D` |

Floribär: Linien `onSurface`, Akzente (Brust, Funkeln) `primary`.
Foto-Wartefigur: Körper `onSurface`, Hantel `secondary`.

## Zeiten und Easing

### Figuren

| Was | Dauer | Easing |
|---|---|---|
| Wiederholung der Strichfigur | 3000 ms, Neustart | Tween linear, Tempo aus `MotionEngine.progress` |
| Floribär | 700 ms je Richtung, hin und zurück | `FastOutSlowInEasing` |
| Foto-Wartefigur | 900 ms je Richtung, hin und zurück | `FastOutSlowInEasing` |

Phasen einer Wiederholung (Anteil von 3000 ms):

| Phase | Anteil | Zeit |
|---|---|---|
| Halten Pose A | 0 bis 0,08 | 240 ms |
| Bewegung A nach B | 0,08 bis 0,44 | 1080 ms |
| Halten Pose B | 0,44 bis 0,54 | 300 ms |
| Rückweg | 0,54 bis 1 | 1380 ms |

Beide Bewegungen: kubisches Ease-in-out (`MotionEngine.easeInOut`).

### Übergänge

| Was | Werte |
|---|---|
| Reiterwechsel (Fade through) | 90 ms aus, dann 190 ms ein, Skalierung ab 0,96 |
| In die Tiefe (Shared axis X) | 280 ms, Versatz Breite/10, Ausblenden 140 ms |
| Dashboard-Kachel | Überblenden 220 ms ein, 300 ms aus |
| Kachel-Zoom | ein 180 ms (60 ms Verzögerung), aus 110 ms, Feder 0,9 / 380 |
| Welle Workout/Ernährung | 700 ms, `FastOutSlowInEasing` |

Ein- und Ausblenden in `NavMotion`: `LinearOutSlowInEasing` ein, `FastOutSlowInEasing` aus
(Ausnahme: Das Einschieben nutzt `FastOutSlowInEasing`).

### Federn und Rückmeldungen

| Was | Dämpfung / Steifigkeit |
|---|---|
| `StickMotion.spring()` (Standard) | 0,6 / `StiffnessMediumLow` |
| `StickMotion.toggleSpring()` | 0,45 / `StiffnessMedium` |
| Haken am Satz (ab 0,7) | 0,35 / 500 |
| Prüfschritt beim Update (ab 0,4) | `MediumBouncy` / `StiffnessMedium` |
| Onboarding-Punkte | 0,7 / Standard |
| Onboarding-Haken (ab 0,6) | 0,5 / Standard |

| Was | Wert |
|---|---|
| Farbwechsel Toggle | 120 ms |
| Grüne Markierung erledigter Satz | 220 ms, 13 % Deckkraft |
| Auswahl-Bounce | Skalierung 0,88 auf 1 |
| Druck-Feedback | Skalierung 0,97 |
| Switch-Knopf beim Drücken | 24 dp auf 28 dp |
| Undo-Leiste | 5 s linear |

## Wiederkehrende Bausteine

### Figur (Koordinaten 100 × 75, y nach unten)

| Maß | Einheiten |
|---|---|
| Kopfradius | 4,6 |
| Rumpf | 22 |
| Oberarm / Unterarm | 11 / 11 |
| Oberschenkel / Unterschenkel | 15 / 15 |
| Fuß | 5 |
| Boden | y = 68 |

Strichbreiten Seitenansicht (nah / fern): Oberschenkel 3,8 / 3,4, Unterschenkel 3,4 / 3,2,
Fuß 3,0 / 2,8, Oberarm 3,2 / 2,9, Unterarm 2,9 / 2,6, Rumpf 6,0, Hand-Punkt 1,7.
Alle Linien mit runden Enden.

- Seitenansicht: Zwei-Gelenk-IK, Beugerichtung anatomisch fest. Vorderansicht: an der Körpermitte gespiegelt.
- Gerät: `LINE`, `PAD` (mindestens 2,6 breit), `DOT`, `LINK` (auch als Kette), mit `Follow` an ein Gelenk gebunden.
- Gewichtsturm: hebt sich um 9 Einheiten.
- In der Hand: `Prop` (Langhantel, SZ, Kurzhantel, Kettlebell, Kabel, Band, Scheibe).
- Varianten: `LimbMode` (beidseitig, einarmig, abwechselnd), `Rock` (Schaukelschlitten).
- Helfer in den Bibliotheken: `p`, `line`, `pad`, `dot`, `link`, `seat`, `seatBench`, `flat`, `box`.

### Floribär (Koordinaten 100 × 100)

Strich 3,2, Kopfradius 10, Ohren 4,2, Augen 1,3. Posen `CHEER`, `THUMB`, `THINK`.
Hüpfen 4 Einheiten beim Jubel, 1 bei den ruhigen Posen. Funkeln nur beim Jubel.

### UI

`StickSwitch`, `StickFilterChip`, `Modifier.selectBounce`, `Modifier.pressScale`, `Modifier.zoomContainer`.

## Regeln und Auffälligkeiten

- Standbild (`animate = false`) zeigt Pose A, so in Listen und inaktiven Kacheln.
- Laut Kommentar in `StickMotion` folgen die Animationen der Systemeinstellung "Animationen entfernen". Nicht am Gerät geprüft, auch nicht für die Web-App.
- Drei Figuren-Stile nebeneinander: `MotionEngine`, Floribär, Foto-Wartefigur (eigene Maße, eigenes Tempo).
- Kachel-Zoom rundet mit 24 dp, `shapes.large` im Theme hat 22 dp.
- `MachineMotions` definiert Arm-Längen (11) lokal neben `MotionEngine.UPPER_ARM`.
