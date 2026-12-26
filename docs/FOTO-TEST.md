# Foto-Erkennung (Mahlzeit per Foto eintragen)

Freiwillige Funktion der Ernährung, nur Android. Ab Werk aus, das Modell lädt erst auf Wunsch und ist jederzeit löschbar. Ohne sie ist alles wie vorher.
In der Web-App fehlt sie, weil das Modell im Browser des iPhones nicht läuft (`PlatformUi.mealPhotos` ist dort null).

## Aufbau
- `:core`, `nutrition/photo`: `PhotoPrompt`, `FoodMatch`, `HintRules`. Reine Logik, Tests in `FoodMatchTest`.
- `:shared`: `MealPhotoReader` (Schnittstelle), `MealPhotoViewModel`, `MealPhotoScreen`, `MealPhotoSettingsScreen`, `MealPhotoStore` (Schalter und gemerkte Auswahl).
- `:app`, `data/photo`: `AndroidMealPhotoReader` (LiteRT-LM, Kamera, Galerie), `ModelDownloadService`, `ModelFiles` (feste Fassung des Modells mit Größe und SHA-256).
- `app/src/main/assets/food_alias.tsv`: Alltagsnamen zu Datenbank-IDs. `MealPhotoViewModelTest` schlägt an, wenn ein Datenbank-Update eine dieser IDs entfernt.
- Die nativen Bibliotheken liegen nur für `arm64-v8a` in der APK, auf anderen Geräten erscheint die Funktion nicht.

Zum Ausprobieren neben der normalen App: `gradle :app:assemblePhototest` baut „Stickpump Test“ (App-ID `de.stickpump.app.phototest`, eigene Daten, verkleinert wie ein Release).

## Ablauf
1. Foto wählen, freiwilliger Hinweis (Gericht, Größe, Gewicht), dann auswerten.
2. Gemma 4 E4B (Apache-2.0, ca. 3,7 GB, LiteRT-LM, CPU) nennt Lebensmittel und Gramm (`PhotoPrompt.kt`). Es liefert keine Nährwerte.
3. `FoodMatch.kt` ordnet die Namen über `food_alias.tsv` den BLS-Einträgen zu. Pizzen zeigen auf typische Handelsprodukte, weil die BLS-Rezepte deutlich weniger Kohlenhydrate und mehr Fett haben (Salami: 16 g und 16 g je 100 g, Median von 168 Produkten: 28 g und 9 g). Die Nährwerte kommen aus der Stickpump-Datenbank.
   Es zählt das Gericht, nie der Belag („Sucuk Pizza“ ist eine Pizza). Gibt es nur einen ähnlichen Eintrag, zeigt die App „Ersatz für …“.
4. Der Nutzer korrigiert Lebensmittel und Menge. Ausgetauschte Lebensmittel merkt sich die App je Name, nur auf dem Handy.
   Gemerktes ist in der Liste gekennzeichnet und dort löschbar. Ein Belag wird nie für ein Gericht gemerkt („Sucuk“ für „Sucuk Pizza“).

`HintRules.kt` setzt eindeutige Angaben aus dem Hinweis selbst um, weil das Modell sie oft übergeht: „3 Klöße“ (Anzahl mal Stückgewicht), „200 g Reis“, „ohne Soße“ und kleine unsichtbare Zutaten wie Honig.
Steht Soße neben einem Gericht, dessen Eintrag sie schon enthält, zählt sie nur einmal (`withoutDoubleSauce`). Wörter mit einem Tippfehler werden ab 7 Buchstaben korrigiert.

Bei „Pizza, 30 cm“ rechnet die App den Durchmesser in Gramm um (Faustwert 0,6 g je cm²), weil das Modell das nicht kann.
Der Download läuft als Vordergrunddienst weiter, wenn das Display sperrt, und setzt nach einem Abbruch fort.

## Messung
Echte Handyfotos aus dem January Food Benchmark (überwiegend US-Essen) und gewogene Kantinenteller aus Flavoria. Bewertung blind durch Claude.
Gerechnet auf einem Linux-Rechner mit 4 Kernen, nicht auf einem Handy.

Prüfsatz, 40 Handyfotos und 20 Kantinenteller, nur einmal am Ende gemessen:

| | alter Prompt (zwei Schritte) | jetziger Prompt |
|---|---|---|
| Handyfotos: Zutaten erkannt | 52 % | 65 % |
| Handyfotos: genannte Zutaten falsch | 27 % | 36 % |
| Handyfotos: F1 | 0,61 | 0,65 |
| Kantine: Zutaten erkannt | 67 % | 74 % |
| Kantine: Mengenfehler je Zutat (Median) | 41 % | 38 % |
| Kantine: Mengenfehler ganzer Teller (Median) | 30 % | 22 % |

Optimierungssatz (16 Handyfotos, 8 Kantinenteller), verglichen mit dem jetzigen Prompt (68 % erkannt, 32 % falsch, 14 s je Foto):

| Variante | erkannt | falsch | s je Foto | Urteil |
|---|---|---|---|---|
| Gerichtname als Hinweis | 72 % | 29 % | 13 | hilft |
| zusätzliche Bildausschnitte | 68 % | 30 % | 23 | kein Gewinn |
| strengerer Prompt | 62 % | 40 % | 14 | schlechter |
| englischer Zwischenschritt | 62 % | 29 % | 15 | nicht besser |
| 1120 statt 280 Bild-Token (llama.cpp) | 73 % | 29 % | 67 | kleiner Gewinn, zu langsam |
| Qwen3.5-4B (llama.cpp) | 70 % | 31 % | 53 | kaum besser, zu langsam |
| LFM3-VL-2B | 57 % | 49 % | 17 | schlechter |
| Modell mit Nachdenken | – | – | über 100 | nach einem Foto ohne Antwort abgebrochen |

Unterschiede von wenigen Punkten liegen bei 16 Fotos im Bereich des Zufalls.
Speculative Decoding (MTP) lieferte auf 6 von 6 Fotos dieselbe Antwort und war etwas schneller. Stürzt es auf einem Gerät ab, schaltet die App es dauerhaft aus.

## Zwischenspeicher (2,5 GB)
Die Laufzeit schreibt beim ersten Scan die umgeordneten Gewichte nach `cacheDir/photo_model` (Hauptmodell 2.210 MB, Bildteil 225 MB, Beschleunigung 45 MB). Gemessen auf dem Linux-Rechner mit demselben Foto, die Antwort war immer gleich:

| | Öffnen | erstes Foto | zweites Foto | Arbeitsspeicher (nicht auslagerbar) |
|---|---|---|---|---|
| erster Lauf, Zwischenspeicher entsteht | 69 s | 61 s | 8 s | 1,2 GB |
| Zwischenspeicher vorhanden | 1 s | 11 s | 8 s | 1,2 GB |
| ohne (`:nocache`) | 10 s | 15 s | 8 s | 8,7 GB |

Abschalten geht also nicht: 8,7 GB beendet Android auf fast jedem Handy. Löschen nach jedem Scan hieße, jedes Mal 2,5 GB neu zu schreiben. Der Ordner bleibt, wird mit „Modell löschen“ entfernt und darf von Android bei Platzmangel geleert werden.

## Offen
- Läuft auf dem Xiaomi 14T, auch in der verkleinerten Fassung innerhalb von Stickpump (26.12.2026, Rückmeldung von Joshua). 19 s für eine Pizza mit Hinweis. Weitere Fotos und Geräte sind ungeprüft.
- Deutsche Gerichte sind in den Testfotos kaum vertreten. Eigene gewogene Teller wären der aussagekräftigste Test.
- Größter denkbarer Sprung: eigenes Nachtraining des Modells (LoRA, braucht GPU und Trainingsdaten).
