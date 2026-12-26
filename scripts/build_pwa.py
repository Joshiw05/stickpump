#!/usr/bin/env python3
"""Stellt die Web-App zusammen: web/build/pwa/ und web/build/Stickpump-PWA-<Version>.zip.

Vorher: gradle -p web wasmJsBrowserDistribution
Das ZIP enthält die Dateien direkt für das Startverzeichnis von app.stickpump.de.

Aufruf: build_pwa.py [Ordner der fertigen Web-Dateien]
"""
import hashlib
import json
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "web/build/dist/wasmJs/productionExecutable"
OUT = ROOT / "web/build/pwa"
NPM = ROOT / "web/build/wasm/node_modules"
ASSETS = ROOT / "app/src/main/assets"
SKIP = {".map", ".txt"}

version = re.search(r'versionName = "(.+?)"', (ROOT / "app/build.gradle.kts").read_text())[1]
names = re.search(r"WEB_ASSETS = listOf\((.+?)\)", (ROOT / "web/src/wasmJsMain/kotlin/de/gymtracker/data/WebStorage.kt").read_text(), re.S)[1]

shutil.rmtree(OUT, ignore_errors=True)
shutil.copytree(SOURCE, OUT, ignore=lambda _, files: [f for f in files if Path(f).suffix in SKIP or f == "META-INF"])


def copy(source: Path, target: str):
    (OUT / target).parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(source, OUT / target)


names = re.findall(r'"(.+?)"', names)
# Der gemeinsame Code übergeht fehlende Übersetzungen still, deshalb fällt eine vergessene Datei nur hier auf.
missing = {f.name for f in ASSETS.glob("*.json")} - set(names)
if missing:
    sys.exit(f"In WEB_ASSETS fehlen: {', '.join(sorted(missing))}")
for name in names:
    copy(ASSETS / name, f"data/{name}")
for icon in (ROOT / "web/icons").iterdir():
    copy(icon, f"icons/{icon.name}")

for font in (ROOT / "web/fonts").glob("*.ttf"):
    copy(font, f"fonts/{font.name}")

sqlite = NPM / "@sqlite.org/sqlite-wasm/dist"
for file in [sqlite / "index.mjs", sqlite / "sqlite3.wasm", sqlite / "sqlite3-worker1-promiser.mjs", *sqlite.glob("sqlite3-bundler-friendly-*.mjs")]:
    copy(file, f"sqlite/{file.name}")
copy(NPM / "zxing-wasm/dist/es/reader/index.js", "vendor/zxing/es/reader/index.js")
copy(NPM / "zxing-wasm/dist/es/share.js", "vendor/zxing/es/share.js")
copy(NPM / "zxing-wasm/dist/reader/zxing_reader.wasm", "vendor/zxing/zxing_reader.wasm")
copy(NPM / "fflate/esm/browser.js", "vendor/fflate.js")
packages = {"fflate": "LICENSE", "zxing-wasm": "LICENSE", "@noble/curves": "LICENSE", "@noble/hashes": "LICENSE", "@js-joda/core": "LICENSE", "@sqlite.org/sqlite-wasm": "LICENSE.md"}
(OUT / "lizenzen.txt").write_text("\n\n".join(f"=== {name} ===\n\n{(NPM / name / file).read_text()}" for name, file in packages.items())
                                   + "".join(f"\n\n=== {f.stem} ===\n\n{f.read_text()}" for f in sorted((ROOT / "web/fonts").glob("*.txt"))))

# Der Umbau der Lebensmittel dauert, deshalb nur bei neuen Daten.
foods = ROOT / "web/build/foods.bin"
script = ROOT / "scripts/build_foods_web.py"
if not foods.exists() or foods.stat().st_mtime < max((ASSETS / "foods.db").stat().st_mtime, script.stat().st_mtime):
    subprocess.run([sys.executable, script, ASSETS / "foods.db", foods], check=True)
copy(foods, "foods.bin")

# `wasm-fix.js` erkennt Skia an diesem Namen. Heißt es nach einem Update anders, bliebe die App unter iOS 27.2 wieder weiß.
assert '"./skiko.mjs"' in (OUT / "stickpump.js").read_text(), "wasm-fix.js an den neuen Namen von Skia anpassen"

# `wasm-fix.js` ist eine Umgehung für WebKit-Bug 329421 (iOS 27.2). Steigt Compose, soll jemand prüfen, ob sie noch nötig ist.
# Nach der Prüfung (Umgehung entfernt oder bewusst behalten) die Version hier nachziehen.
WASM_FIX_CHECKED_COMPOSE = "1.13.0"
compose = re.search(r'version\("composeMultiplatform", "([^"]+)"\)', (ROOT / "web/settings.gradle.kts").read_text())
if compose and compose.group(1) != WASM_FIX_CHECKED_COMPOSE:
    print(f"WARNUNG: Compose ist {compose.group(1)}, `wasm-fix.js` wurde mit {WASM_FIX_CHECKED_COMPOSE} geprüft. "
          "Prüfen, ob der WebKit-Fehler 329421 umgangen werden muss, sonst die Datei entfernen. Danach WASM_FIX_CHECKED_COMPOSE anpassen.")

(OUT / "version.json").write_text(json.dumps({"version": version}))
copy(ROOT / "web/server/htaccess", ".htaccess")

# Alles außer den Lebensmitteln (liegen in der Datenbank) und dem Service Worker selbst gehört zum Offline-Start.
files = sorted(p.relative_to(OUT).as_posix() for p in OUT.rglob("*") if p.is_file())
offline = [f for f in files if f not in {"foods.bin", "version.json", "sw.js", "lizenzen.txt", ".htaccess", "index.html"}]
digest = hashlib.sha256()
for file in [*offline, "index.html"]:
    digest.update(file.encode() + b"\0" + (OUT / file).read_bytes())
worker = (OUT / "sw.js").read_text()
worker = worker.replace("__VERSION__", f"{version}-{digest.hexdigest()[:10]}").replace("/*__FILES__*/", ", ".join(json.dumps(f) for f in ["./", *offline]))
assert "__" not in worker
(OUT / "sw.js").write_text(worker)

target = ROOT / f"web/build/Stickpump-PWA-{version}.zip"
target.unlink(missing_ok=True)
with zipfile.ZipFile(target, "w", zipfile.ZIP_DEFLATED) as archive:
    for file in files:
        archive.write(OUT / file, file)
print(f"{target.relative_to(ROOT)}: {target.stat().st_size / 1e6:.1f} MB, {len(files)} Dateien, offline {sum((OUT / f).stat().st_size for f in offline) / 1e6:.1f} MB")
