#!/usr/bin/env python3
"""Zieht aus dem JSON-Export von Open Food Facts die Namen deutscher Produkte, deren `product_name` leer ist.

Die CSV enthält nur `product_name`. Bei manchen Produkten steht der Name nur in `product_name_de` (oder in einer anderen Sprache).
Ergebnis: TSV aus Barcode und Name für `build_foods.py --names`. Quelle und Lizenz wie die übrigen Open-Food-Facts-Daten (ODbL/DbCL).

Aufruf:
  curl -sL https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/openfoodfacts-products.jsonl.gz | gunzip | python3 scripts/off_missing_names.py names.tsv
"""
import sys, json, re
out = open(sys.argv[1], "w", encoding="utf-8")
n = kept = 0
for line in sys.stdin.buffer:
    if b'"en:germany"' not in line:
        continue
    try:
        o = json.loads(line)
    except ValueError:
        continue
    if "en:germany" not in (o.get("countries_tags") or []):
        continue
    n += 1
    if (o.get("product_name") or "").strip():
        continue
    name = ""
    for k in ("product_name_de", "generic_name_de", "generic_name"):
        v = (o.get(k) or "").strip()
        if v: name = v; break
    if not name:
        for k, v in o.items():
            if (k.startswith("product_name_") or k.startswith("generic_name_")) and isinstance(v, str) and v.strip():
                name = v.strip(); break
    if name:
        kept += 1
        out.write(str(o.get("code","")) + "\t" + re.sub(r"\s+", " ", name) + "\n")
out.close()
print("german", n, "names", kept)
