#!/usr/bin/env python3
"""Wandelt die SVG-Pfade aus HichamELBSI/react-native-body-highlighter (MIT) in assets/bodymap.json um.

Aufruf: convert_bodymap.py <pfad zu react-native-body-highlighter> <ausgabe.json>
Es werden nur die Pfaddaten übernommen (männliche Figur, Vorder- und Rückseite). Lizenz: assets/bodymap_LICENSE.txt.
"""
import json
import re
import sys
from pathlib import Path

VIEWBOX = {"front": "0 0 724 1448", "back": "724 0 724 1448"}  # aus components/SvgMaleWrapper.tsx


def parse(ts: str):
    parts = []
    # Jeder Block beginnt mit slug: "name"; bis zum nächsten slug gehören alle Pfadstrings dazu.
    chunks = re.split(r'slug:\s*"', ts)[1:]
    for chunk in chunks:
        slug, rest = chunk.split('"', 1)
        paths = re.findall(r'"(M[^"]+)"', rest)
        if paths:
            parts.append({"slug": slug, "paths": paths})
    return parts


def main(repo: str, out: str):
    assets = Path(repo) / "assets"
    data = {
        "source": "HichamELBSI/react-native-body-highlighter (MIT)",
        "front": {"viewBox": VIEWBOX["front"], "parts": parse((assets / "bodyFront.ts").read_text())},
        "back": {"viewBox": VIEWBOX["back"], "parts": parse((assets / "bodyBack.ts").read_text())},
    }
    Path(out).write_text(json.dumps(data, separators=(",", ":")))
    for side in ("front", "back"):
        print(side, [(p["slug"], len(p["paths"])) for p in data[side]["parts"]])


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
