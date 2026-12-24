#!/usr/bin/env python3
"""Erzeugt ResourceTexts.kt aus den beiden strings.xml von :shared (Deutsch = values, Englisch = values-en).

Hintergrund: Compose-Ressourcen wählen die Sprache über die Standard-Locale des Prozesses. Android setzt sie bei
Konfigurationsänderungen zurück, darum blieben Texte aus strings.xml deutsch, obwohl die App auf Englisch stand.
Die App liest ihre Texte deshalb aus dieser Tabelle und folgt AppLocale, wie bei tr(). Nach jeder Änderung an
strings.xml ausführen: python3 scripts/gen_resource_texts.py (ResourceTextsTest prüft, dass die Tabelle passt).
"""
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(__file__).resolve().parent.parent
res = root / "shared/src/commonMain/composeResources"
out = root / "shared/src/commonMain/kotlin/de/gymtracker/ui/common/ResourceTexts.kt"


def load(path):
    return {e.get("name"): (e.text or "") for e in ET.parse(path).getroot().iter("string")}


def lit(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("$", "\\$").replace("\n", "\\n") + '"'


de = load(res / "values/strings.xml")
en = load(res / "values-en/strings.xml")
missing = sorted(set(de) ^ set(en))
if missing:
    raise SystemExit(f"Nicht in beiden Sprachen: {missing}")
lines = [
    "package de.gymtracker.ui.common",
    "",
    "// Erzeugt von scripts/gen_resource_texts.py aus den strings.xml. Nicht von Hand ändern.",
    "object ResourceTexts {",
    "    /** Name des Eintrags -> (Deutsch, Englisch). */",
    "    val table: Map<String, Pair<String, String>> = mapOf(",
]
for k in sorted(de):
    lines.append(f"        {lit(k)} to ({lit(de[k])} to {lit(en[k])}),")
lines += ["    )", "}", ""]
out.write_text("\n".join(lines), encoding="utf-8")
print(f"{len(de)} Texte")
