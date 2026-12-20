#!/usr/bin/env python3
"""Wandelt die SVG-Pfade aus HichamELBSI/react-native-body-highlighter (MIT) in assets/bodymap.json um.

Aufruf: convert_bodymap.py <pfad zu react-native-body-highlighter> <ausgabe.json>
Es werden nur die Pfaddaten übernommen (männliche und weibliche Figur, Vorder- und Rückseite).
Ausgabe: <ausgabe.json> (Mann) und daneben bodymap_female.json (Frau). Lizenz: assets/bodymap_LICENSE.txt.
Die Rückseite des Mannes enthält eine eigene Kopf-Fläche unter den Haaren, die wie ein Kiefer wirkt; sie wird weggelassen.
"""
import json
import re
import sys
from pathlib import Path

VIEWBOX = {"front": "0 0 724 1448", "back": "724 0 724 1448"}  # aus components/SvgMaleWrapper.tsx
VIEWBOX_FEMALE = {"front": "-50 -40 734 1538", "back": "756 0 774 1448"}  # aus components/SvgFemaleWrapper.tsx


def parse(ts: str):
    parts = []
    # Jeder Block beginnt mit slug: "name"; bis zum nächsten slug gehören alle Pfadstrings dazu.
    chunks = re.split(r'slug:\s*"', ts)[1:]
    for chunk in chunks:
        slug, rest = chunk.split('"', 1)
        paths = re.findall(r'"([Mm] ?[-0-9.][^"]+)"', rest)
        if paths:
            parts.append({"slug": slug, "paths": paths})
    return parts


def main(repo: str, out: str):
    assets = Path(repo) / "assets"
    data = {
        "source": "HichamELBSI/react-native-body-highlighter (MIT)",
        "front": {"viewBox": VIEWBOX["front"], "parts": parse((assets / "bodyFront.ts").read_text())},
        "back": {"viewBox": VIEWBOX["back"], "parts": [p for p in parse((assets / "bodyBack.ts").read_text()) if p["slug"] != "head"]},
    }
    female = {
        "source": "HichamELBSI/react-native-body-highlighter (MIT)",
        "front": {"viewBox": VIEWBOX_FEMALE["front"], "parts": parse((assets / "bodyFemaleFront.ts").read_text())},
        "back": {"viewBox": VIEWBOX_FEMALE["back"], "parts": parse((assets / "bodyFemaleBack.ts").read_text())},
    }
    Path(out).write_text(json.dumps(data, separators=(",", ":")))
    Path(out).with_name("bodymap_female.json").write_text(json.dumps(female, separators=(",", ":")))
    for d in (data, female):
        for side in ("front", "back"):
            print(side, [(p["slug"], len(p["paths"])) for p in d[side]["parts"]])


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
