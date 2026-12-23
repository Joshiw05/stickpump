"""Schreibt die AltStore-Quelle altstore.json aus den GitHub-Releases von Joshiw05/stickpump-ios (JSON von `gh api repos/Joshiw05/stickpump-ios/releases` auf stdin).

Die Datei bleibt im Hauptrepo, damit die einmal hinzugefügte Quelle in AltStore weiter gilt. Nur die Downloads liegen im iOS-Repo.

Rechte und Begründungen kommen aus dem iOS-Projekt, denn AltStore verweigert die Installation, wenn sie nicht zur IPA passen.
Format: https://faq.altstore.io/developers/make-a-source
"""
import json, plistlib, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REPO = "https://github.com/Joshiw05/stickpump-ios"
RAW = "https://raw.githubusercontent.com/Joshiw05/stickpump/main"
ICON = f"{RAW}/iosApp/Sources/Assets.xcassets/AppIcon.appiconset/icon-1024.png"


def build(releases):
    project = (ROOT / "iosApp/project.yml").read_text(encoding="utf-8")
    versions = []
    for r in releases:
        ipa = next((a for a in r["assets"] if a["name"].endswith(".ipa")), None)
        if r["draft"] or ipa is None:
            continue
        versions.append({
            "version": r["tag_name"].removeprefix("v"),
            "buildVersion": re.search(r'CURRENT_PROJECT_VERSION: "(.+)"', project)[1],
            "date": r["published_at"],
            "localizedDescription": (r["body"] or "").split("\n---")[0].removeprefix("### Änderungen").strip(),
            "downloadURL": ipa["browser_download_url"],
            "size": ipa["size"],
            "minOSVersion": re.search(r'iOS: "(.+)"', project)[1],
        })
    # AltStore nimmt den ersten Eintrag als neueste Version.
    versions.sort(key=lambda v: [int(n) for n in v["version"].split(".")], reverse=True)
    return {
        "name": "Stickpump",
        "subtitle": "Krafttraining und Ernährung, offline",
        "iconURL": ICON,
        "website": REPO,
        "apps": [{
            "name": "Stickpump",
            "bundleIdentifier": "de.gymtracker",
            "developerName": "Stickpump",
            "subtitle": "Krafttraining und Ernährung, offline",
            "localizedDescription": "Privates Tagebuch für Krafttraining und Ernährung. Alles bleibt auf deinem Gerät, ohne Konto.",
            "iconURL": ICON,
            "category": "lifestyle",
            "screenshots": [f"{RAW}/docs/screenshots/{n}.jpg" for n in ("dashboard", "workout", "nutrition-today")],
            "versions": versions,
            "appPermissions": {
                "entitlements": list(plistlib.loads((ROOT / "iosApp/Stickpump.entitlements").read_bytes())),
                "privacy": dict(re.findall(r"^ +(NS\w+UsageDescription): (.+)$", project, re.M)),
            },
        }],
        "news": [],
    }


if __name__ == "__main__":
    source = build(json.load(sys.stdin))
    if source["apps"][0]["versions"]:
        (ROOT / "altstore.json").write_text(json.dumps(source, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
