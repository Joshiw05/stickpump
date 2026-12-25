import io, json, sys, threading, unittest, urllib.error, urllib.request, zipfile
from http.server import ThreadingHTTPServer
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent.parent))
import server

SHA = "a" * 40


class FakeGH:
    def __init__(self, ci="success", title="Stickpump 5.3.1: Monatliches Datenbank-Update", author="github-actions[bot]"):
        self.dispatched, self.ci, self.title, self.author = [], ci, title, author

    def get(self, path):
        if path.startswith("pulls"):
            return [{"number": 83, "title": self.title, "html_url": "https://github.com/x/y/pull/83",
                     "head": {"ref": "foods-update/2026-12-5.3.1", "sha": SHA}, "user": {"login": self.author}}]
        if "check-runs" in path:
            return {"check_runs": [{"status": "completed", "conclusion": self.ci}]}
        if "artifacts" in path:
            return {"artifacts": [{"expired": False, "archive_download_url": "https://x", "created_at": "2026-12-25T00:00:00Z"}]}
        return {"workflow_runs": []}

    def call(self, method, path, body=None, raw=False):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            z.writestr("overview.json", json.dumps({"version": "5.3.1", "stickpumpEntries": []}))
        return buf.getvalue()

    def dispatch(self, wf, inputs=None):
        self.dispatched.append((wf, inputs))


class Base(unittest.TestCase):
    def start(self, gh):
        self.gh = gh
        h = server.make_handler(gh, server.Sessions("correct-horse-battery"))
        self.srv = ThreadingHTTPServer(("127.0.0.1", 0), h)
        threading.Thread(target=self.srv.serve_forever, daemon=True).start()
        self.base = f"http://127.0.0.1:{self.srv.server_port}"
        self.addCleanup(lambda: (self.srv.shutdown(), self.srv.server_close()))

    def req(self, path, body=None, cookie=None, headers=None):
        h = {"Content-Type": "application/json", **(headers or {})}
        if cookie:
            h["Cookie"] = cookie
        r = urllib.request.Request(self.base + path, data=None if body is None else json.dumps(body).encode(), headers=h)
        try:
            with urllib.request.urlopen(r) as x:
                return x.status, json.loads(x.read() or b"{}"), x.headers
        except urllib.error.HTTPError as e:
            return e.code, json.loads(e.read() or b"{}"), e.headers

    def login(self):
        _, _, h = self.req("/api/login", {"password": "correct-horse-battery"})
        return h["Set-Cookie"].split(";")[0]


class ServerTest(Base):
    def test_needs_login(self):
        self.start(FakeGH())
        self.assertEqual(self.req("/api/state")[0], 401)
        self.assertEqual(self.req("/api/update", {})[0], 401)
        self.assertEqual(self.req("/api/login", {"password": "falsch"})[0], 401)

    def test_state_and_approve(self):
        self.start(FakeGH())
        c = self.login()
        code, st, _ = self.req("/api/state", cookie=c)
        self.assertEqual((code, st["pr"]["ci"], st["overview"]["version"]), (200, "passed", "5.3.1"))
        self.assertEqual(self.req("/api/approve", {"pr": 83, "sha": SHA}, c)[0], 200)
        self.assertEqual(self.gh.dispatched, [("foods-approve.yml", {"pr": "83", "sha": SHA})])

    def test_approve_refused(self):
        for gh, body in [(FakeGH(ci="failure"), {"pr": 83, "sha": SHA}), (FakeGH(), {"pr": 83, "sha": "b" * 40}),
                         (FakeGH(author="mallory"), {"pr": 83, "sha": SHA}), (FakeGH(title="Stickpump 5.3.1: Anderes"), {"pr": 83, "sha": SHA})]:
            self.start(gh)
            self.assertEqual(self.req("/api/approve", body, self.login())[0], 409)
            self.assertEqual(gh.dispatched, [])

    def test_foreign_origin_and_content_type(self):
        self.start(FakeGH())
        c = self.login()
        self.assertEqual(self.req("/api/update", {}, c, {"Origin": "https://evil.example"})[0], 403)
        r = urllib.request.Request(self.base + "/api/update", data=b"{}", headers={"Cookie": c, "Content-Type": "text/plain"})
        with self.assertRaises(urllib.error.HTTPError) as e:
            urllib.request.urlopen(r)
        self.assertEqual(e.exception.code, 415)

    def test_update_and_release(self):
        self.start(FakeGH())
        c = self.login()
        self.req("/api/update", {"dryRun": True}, c)
        self.req("/api/release", {}, c)
        self.assertEqual(self.gh.dispatched, [("foods-update.yml", {"dry_run": "true"}), ("release.yml", None)])

    def test_login_throttle(self):
        self.start(FakeGH())
        self.req("/api/login", {"password": "x"})
        self.assertEqual(self.req("/api/login", {"password": "correct-horse-battery"})[0], 401)


class LogTest(unittest.TestCase):
    def test_shared_log_names_and_missing_setup(self):
        seen = []

        class R(io.BytesIO):
            def __enter__(self): return self
            def __exit__(self, *a): pass

        def opener(req, timeout=0):
            seen.append((req.full_url, req.get_header("Authorization")))
            if "openfoodfacts" in req.full_url:
                return R(json.dumps({"product": {"product_name": "Skyr", "brands": "Ehrmann"}}).encode())
            return R(json.dumps({"entries": [{"t": 1, "result": "created", "barcode": "4006381333931"},
                                             {"t": 2, "result": "rejected", "barcode": "123"}]}).encode())
        self.assertIsNone(server.shared_log(None, None, {}))
        out = server.shared_log("https://x/log", "key", {}, opener)
        self.assertEqual(out[0]["name"], "Skyr")
        self.assertEqual(out[1]["name"], "")
        self.assertEqual(seen[0], ("https://x/log", "Bearer key"))
        self.assertEqual(len(seen), 2)  # abgelehnte Einträge werden nicht nachgeschlagen


if __name__ == "__main__":
    unittest.main()
