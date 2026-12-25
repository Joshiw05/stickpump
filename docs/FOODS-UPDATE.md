# Monatliches Datenbank-Update

Die Lebensmitteldatenbank (`app/src/main/assets/foods.db`) liegt offline in der App. Damit sie aktuell bleibt, baut der Workflow `.github/workflows/foods-update.yml` sie jeden Monat neu und öffnet einen PR.

**Ablauf**
1. Am 1. jedes Monats (04:00 UTC) oder von Hand (Actions > Datenbank-Update > Run workflow, auch per API). Option `dry_run` baut und prüft nur, ohne PR.
2. Er lädt den CSV-Export von Open Food Facts, den BLS 4.0 und aus dem JSON-Export die deutschen Namen für Produkte ohne `product_name`.
3. `scripts/build_foods.py` baut die Datenbank. `scripts/foods_monthly.py` erhöht Version und Build-Nummer (Patch), `FoodDatabase.VERSION` samt Schema, und schreibt CHANGELOG, die Neuerungen in der App und `docs/DATA_SOURCES.md`. Bricht ab, wenn die neue Datenbank unter 90 % der alten liegt.
4. PR „Stickpump X.Y.Z: Monatliches Datenbank-Update“ mit Übersicht (Größe, neue Einträge, Produkte des Kontos `stickpump`). Die Prüfungen werden per `workflow_dispatch` gestartet, weil PRs des Workflow-Tokens sie nicht von selbst auslösen.
5. Nach dem Mergen veröffentlicht `release.yml` die Android-App und hängt das Web-App-ZIP an. Das ZIP lädt Joshua auf `app.stickpump.de`.

**Für das Dashboard:** Artifact `db-overview` mit `overview.json` (month, version, prUrl, entriesBefore, entriesAfter, sizeMbBefore, sizeMbAfter, stickpumpEntries mit barcode, name, brands, createdT und state, otherNewCount). Dieselben Daten liegen im PR unter `docs/foods-updates/<version>.json`.

**Einmalig nötig:** In den Repo-Einstellungen unter Actions > General „Allow GitHub Actions to create and approve pull requests“ einschalten.

**Grenzen:** Der Export von Open Food Facts hinkt etwa einen Tag hinterher, ein eben geteiltes Produkt erscheint erst im nächsten Lauf. Liegt vor dem Mergen eine andere Version auf main, muss die Versionsnummer im PR angepasst werden.
