# Stickpump-Dashboard (nur für Joshua)

Kleines Werkzeug für den Proxmox. Es zeigt, welche Lebensmittel über das Stickpump-Konto bei Open Food Facts geteilt wurden und ob sie schon in der App-Datenbank stecken, und startet per Knopf das Datenbank-Update, die Freigabe und das Release. Die App bleibt offline und kennt das Dashboard nicht.

## Ablauf

1. **Update-Lauf starten:** startet den Workflow `Datenbank-Update` (`.github/workflows/foods-update.yml`). Er baut `foods.db` und öffnet einen PR. Das Dashboard liest dessen Übersicht (Artifact `db-overview`).
2. **Prüfen:** Zahlen, neue Stickpump-Einträge und Stand der Prüfungen (CI) stehen im Dashboard, der PR ist verlinkt.
3. **Freigeben und releasen:** startet `Datenbank-Freigabe` (`foods-approve.yml`). Der Workflow mergt nur, wenn PR, Branch, Autor und Dateien stimmen, der Kopf-Commit genau der angezeigte ist und alle Prüfungen bestanden sind. Danach startet er das Release (Android-APK und Web-App-ZIP).

Das Dashboard prüft vor der Freigabe zusätzlich selbst, ob die CI bestanden ist, und der Workflow prüft es noch einmal.

## Einrichtung auf dem Proxmox

1. Eine LXC oder VM mit Docker. Ordner `dashboard/` hinein kopieren (oder das Repo klonen).
2. **GitHub-Token** (nur für dieses Repository, „Fine-grained personal access token“, kurze Laufzeit, z. B. 1 Jahr) mit genau diesen Rechten: `Actions: Read and write`, `Checks: Read`, `Pull requests: Read`, `Contents: Read`, `Metadata: Read`. Kein Recht zum Mergen oder Schreiben von Code. Das Token nie in den Chat oder ins Repo schreiben.
3. `.env.example` nach `.env` kopieren, Token und ein langes Passwort eintragen (`openssl rand -base64 24`).
4. `docker compose up -d --build`, dann `http://<proxmox>:8080`.
5. **Zugang:** nur im Heimnetz oder über VPN (z. B. Tailscale) erreichbar machen, nicht ins Internet stellen. Hinter einem HTTPS-Proxy `COOKIE_SECURE=1` setzen.
6. **GitHub-Einstellung:** Unter Settings > Actions > General muss „Read and write permissions“ für Workflows gelten, und falls `main` geschützt ist, muss der Workflow-Token mergen dürfen (sonst scheitert die Freigabe mit einer Fehlermeldung im Lauf).

## Tests

`python3 -I dashboard/tests/test_server.py` (nur Standardbibliothek, ohne Netz).

## Grenzen

- Das Protokoll des Vermittlers (Zeit, Ergebnis, Barcode; abgelehnte Versuche stehen dort nicht) liest das Dashboard über eine Nur-Lese-Adresse am Vermittler (`LOG_URL`, `LOG_KEY`), nicht per SFTP. Ohne diese beiden Variablen zeigt das Dashboard nur die Übersicht des letzten Update-Laufs. Die Adresse baut der Lebensmittel-Thread am Vermittler, sie ist noch nicht live. Namen schlägt das Dashboard bei Open Food Facts nach (öffentlich, ohne Login).
- Das Dashboard lief nie gegen das echte GitHub. Der Freigabe-Workflow lief noch nie, der erste Lauf sollte mit einem echten Update-PR beobachtet werden.
