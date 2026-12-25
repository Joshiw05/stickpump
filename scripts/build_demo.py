#!/usr/bin/env python3
"""Baut aus der fertigen Web-App die Demo für stickpump.de/demo: web/build/demo/ und web/build/Stickpump-Demo-<Version>.zip.

Vorher: scripts/build_pwa.py. Die Demo ist dieselbe App mit Beispieldaten (`DemoData.kt`), ohne Speicher, ohne Offline-Start und mit einer
kleinen Auswahl der Lebensmittel.
"""
import json
import re
import shutil
import sqlite3
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
APP = ROOT / "web/build/pwa"
OUT = ROOT / "web/build/demo"
FOODS = ROOT / "app/src/main/assets/foods.db"
# Alle Einträge des Bundeslebensmittelschlüssels (eigener Nummernkreis) und die gebräuchlichsten Produkte.
DEMO_FOODS = "id BETWEEN 100000000000000 AND 199999999999999 OR rank >= 90"

version = json.loads((APP / "version.json").read_text())["version"]
shutil.rmtree(OUT, ignore_errors=True)
shutil.copytree(APP, OUT, ignore=shutil.ignore_patterns("sw.js", "manifest.webmanifest", "version.json", "zxing", "foods.bin"))

page = (OUT / "index.html").read_text()
for old, new in [
    (r'<html lang="de"', '<html lang="de" data-demo'),
    (r"<title>Stickpump</title>", "<title>Stickpump Demo</title>"),
    (r'<link rel="manifest"[^>]*>\n', ""),
    (r'<meta name="(apple-)?mobile-web-app[^>]*>\n', ""),
]:
    page, count = re.subn(old, new, page)
    assert count, f"{old} fehlt in index.html"
(OUT / "index.html").write_text(page)
shutil.copyfile(ROOT / "web/server/htaccess-demo", OUT / ".htaccess")

with tempfile.TemporaryDirectory() as folder:
    small = Path(folder) / "foods.db"
    shutil.copyfile(FOODS, small)
    db = sqlite3.connect(small)
    db.execute(f"DELETE FROM food WHERE NOT ({DEMO_FOODS})")
    db.commit()
    db.close()
    subprocess.run([sys.executable, ROOT / "scripts/build_foods_web.py", small, OUT / "foods.bin"], check=True)

files = sorted(p for p in OUT.rglob("*") if p.is_file())
target = ROOT / f"web/build/Stickpump-Demo-{version}.zip"
target.unlink(missing_ok=True)
with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
    for file in files:
        archive.write(file, file.relative_to(OUT))
print(f"{target.relative_to(ROOT)}: {target.stat().st_size / 1e6:.1f} MB, {len(files)} Dateien")
