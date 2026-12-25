"""Stickpump-Dashboard: zeigt den Stand der Essensdatenbank und startet Update, Freigabe und Release.

Nur Standardbibliothek. Läuft allein auf dem Proxmox (siehe README.md). Zugang zu GitHub: ein Token mit wenigen Rechten
(Variable GITHUB_TOKEN), Zugang zum Dashboard: ein Passwort (Variable DASHBOARD_PASSWORD).
"""
import hashlib
import hmac
import io
import json
import os
import re
import secrets
import time
import urllib.error
import urllib.request
import zipfile
from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

STATIC = Path(__file__).parent / "static"
UPDATE_WORKFLOW = "foods-update.yml"
APPROVE_WORKFLOW = "foods-approve.yml"
RELEASE_WORKFLOW = "release.yml"
PR_TITLE = re.compile(r"^Stickpump \d+\.\d+\.\d+: Monatliches Datenbank-Update$")
SESSION_SECONDS = 12 * 3600


class GitHub:
    """Dünner GitHub-REST-Client. Alle Aufrufe gehen an api.github.com und an das eine Repository."""

    def __init__(self, token, repo, opener=None):
        self.token, self.repo = token, repo
        self.open = opener or urllib.request.urlopen

    def call(self, method, path, body=None, raw=False):
        url = path if path.startswith("https://") else f"https://api.github.com/repos/{self.repo}/{path}"
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method=method, headers={
            "Authorization": f"Bearer {self.token}", "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28", "User-Agent": "stickpump-dashboard"})
        with self.open(req, timeout=30) as r:
            payload = r.read()
        if raw:
            return payload
        return json.loads(payload) if payload else {}

    def get(self, path):
        return self.call("GET", path)

    def dispatch(self, workflow, inputs=None):
        body = {"ref": "main"}
        if inputs:
            body["inputs"] = inputs
        self.call("POST", f"actions/workflows/{workflow}/dispatches", body)


def update_pr(gh):
    """Offener Update-PR (neuester) oder None, mit Kopf-Commit und Stand der Prüfungen."""
    for pr in gh.get("pulls?state=open&per_page=30"):
        if PR_TITLE.match(pr["title"]) and pr["head"]["ref"].startswith("foods-update/") \
                and pr["user"]["login"] == "github-actions[bot]":
            sha = pr["head"]["sha"]
            runs = gh.get(f"commits/{sha}/check-runs?per_page=100")["check_runs"]
            if not runs:
                ci = "none"
            elif any(r["status"] != "completed" for r in runs):
                ci = "running"
            elif all(r["conclusion"] in ("success", "skipped", "neutral") for r in runs):
                ci = "passed"
            else:
                ci = "failed"
            return {"number": pr["number"], "title": pr["title"], "url": pr["html_url"], "sha": sha, "ci": ci}
    return None


def latest_overview(gh):
    """overview.json aus dem neuesten Artifact "db-overview" (oder None)."""
    arts = gh.get("actions/artifacts?name=db-overview&per_page=1")["artifacts"]
    if not arts or arts[0].get("expired"):
        return None
    blob = gh.call("GET", arts[0]["archive_download_url"], raw=True)
    with zipfile.ZipFile(io.BytesIO(blob)) as z:
        data = json.loads(z.read("overview.json"))
    data["_createdAt"] = arts[0]["created_at"]
    return data


def runs_of(gh, workflow, n=5):
    out = gh.get(f"actions/workflows/{workflow}/runs?per_page={n}")["workflow_runs"]
    return [{"id": r["id"], "status": r["status"], "conclusion": r["conclusion"], "createdAt": r["created_at"],
             "url": r["html_url"], "title": r.get("display_title", "")} for r in out]


def build_state(gh):
    return {"pr": update_pr(gh), "overview": latest_overview(gh), "updateRuns": runs_of(gh, UPDATE_WORKFLOW),
            "approveRuns": runs_of(gh, APPROVE_WORKFLOW, 3), "releaseRuns": runs_of(gh, RELEASE_WORKFLOW, 3)}


class Sessions:
    """Anmeldung mit Passwort; Sitzungen liegen nur im Speicher. Fehlversuche bremsen."""

    def __init__(self, password):
        self.password, self.tokens, self.fails = password, {}, {}

    def login(self, given, ip):
        now = time.time()
        n, until = self.fails.get(ip, (0, 0))
        if now < until:
            return None
        if hmac.compare_digest(hashlib.sha256(given.encode()).digest(), hashlib.sha256(self.password.encode()).digest()):
            self.fails.pop(ip, None)
            t = secrets.token_urlsafe(32)
            self.tokens[t] = now + SESSION_SECONDS
            return t
        n += 1
        self.fails[ip] = (n, now + min(2 ** n, 900))
        return None

    def valid(self, token):
        exp = self.tokens.get(token or "")
        if exp and exp > time.time():
            return True
        self.tokens.pop(token or "", None)
        return False


def make_handler(gh, sessions, secure_cookie=False):
    class Handler(BaseHTTPRequestHandler):
        server_version = "stickpump-dashboard"

        def log_message(self, *a):
            pass

        def send(self, code, body, ctype="application/json", headers=None):
            raw = body if isinstance(body, bytes) else json.dumps(body).encode()
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'")
            self.send_header("X-Frame-Options", "DENY")
            for k, v in (headers or {}).items():
                self.send_header(k, v)
            self.end_headers()
            self.wfile.write(raw)

        def authed(self):
            c = SimpleCookie(self.headers.get("Cookie", ""))
            return "sid" in c and sessions.valid(c["sid"].value)

        def body(self):
            n = int(self.headers.get("Content-Length") or 0)
            if n > 4096:
                return {}
            try:
                return json.loads(self.rfile.read(n) or b"{}")
            except ValueError:
                return {}

        def do_GET(self):
            path = self.path.split("?")[0]
            if path in ("/", "/index.html"):
                return self.send(200, (STATIC / "index.html").read_bytes(), "text/html; charset=utf-8")
            if path == "/app.js":
                return self.send(200, (STATIC / "app.js").read_bytes(), "text/javascript; charset=utf-8")
            if path == "/api/state":
                if not self.authed():
                    return self.send(401, {"error": "login"})
                try:
                    return self.send(200, build_state(gh))
                except (urllib.error.URLError, KeyError, ValueError) as e:
                    return self.send(502, {"error": f"GitHub: {e}"})
            self.send(404, {"error": "not found"})

        def do_POST(self):
            path = self.path.split("?")[0]
            # Schutz vor fremden Seiten: nur JSON, nur gleiche Herkunft.
            if self.headers.get("Content-Type", "").split(";")[0] != "application/json":
                return self.send(415, {"error": "json"})
            origin = self.headers.get("Origin")
            if origin and origin.split("://", 1)[-1] != self.headers.get("Host"):
                return self.send(403, {"error": "origin"})
            b = self.body()
            if path == "/api/login":
                ip = self.headers.get("X-Forwarded-For", self.client_address[0]).split(",")[0].strip()
                t = sessions.login(str(b.get("password", "")), ip)
                if not t:
                    return self.send(401, {"error": "Passwort falsch"})
                flags = "; Secure" if secure_cookie else ""
                return self.send(200, {"ok": True}, headers={
                    "Set-Cookie": f"sid={t}; HttpOnly; SameSite=Strict; Path=/; Max-Age={SESSION_SECONDS}{flags}"})
            if not self.authed():
                return self.send(401, {"error": "login"})
            try:
                if path == "/api/update":
                    gh.dispatch(UPDATE_WORKFLOW, {"dry_run": "true" if b.get("dryRun") else "false"})
                elif path == "/api/approve":
                    pr = update_pr(gh)
                    # Nur der PR und Commit, den das Dashboard zuletzt angezeigt hat, und nur bei grüner Prüfung.
                    if not pr or pr["number"] != b.get("pr") or pr["sha"] != b.get("sha"):
                        return self.send(409, {"error": "PR hat sich geändert, bitte neu laden"})
                    if pr["ci"] != "passed":
                        return self.send(409, {"error": "Prüfungen nicht bestanden oder nicht fertig"})
                    gh.dispatch(APPROVE_WORKFLOW, {"pr": str(pr["number"]), "sha": pr["sha"]})
                elif path == "/api/release":
                    gh.dispatch(RELEASE_WORKFLOW)
                else:
                    return self.send(404, {"error": "not found"})
            except urllib.error.HTTPError as e:
                return self.send(502, {"error": f"GitHub antwortet {e.code}"})
            except urllib.error.URLError as e:
                return self.send(502, {"error": f"GitHub nicht erreichbar: {e.reason}"})
            self.send(200, {"ok": True})

    return Handler


def main():
    token, repo, pw = (os.environ.get(k) for k in ("GITHUB_TOKEN", "GITHUB_REPO", "DASHBOARD_PASSWORD"))
    repo = repo or "Joshiw05/stickpump"
    if not token or not pw or len(pw) < 12:
        raise SystemExit("GITHUB_TOKEN und DASHBOARD_PASSWORD (mindestens 12 Zeichen) müssen gesetzt sein.")
    handler = make_handler(GitHub(token, repo), Sessions(pw), os.environ.get("COOKIE_SECURE") == "1")
    ThreadingHTTPServer(("0.0.0.0", int(os.environ.get("PORT", "8080"))), handler).serve_forever()


if __name__ == "__main__":
    main()
