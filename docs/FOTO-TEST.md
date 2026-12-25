# Foto-Test (Mahlzeit per Foto erkennen)

Testwerkzeug, keine ausgelieferte Funktion. Build-Typ `phototest`: `gradle :app:assemblePhototest`.
App-ID `de.stickpump.app.phototest`, läuft neben Stickpump mit eigenen Daten.
Lokales Modell Gemma 4 E2B (Apache-2.0, ca. 2,6 GB) über LiteRT-LM, Download auf dem Handy beim ersten Start.
Das Modell nennt Lebensmittel und geschätzte Gramm als JSON, Nährwerte kämen später aus der eigenen Datenbank.
Gemessen wird Ladezeit und Antwortzeit. Stand: gebaut, auf keinem Gerät gelaufen.
