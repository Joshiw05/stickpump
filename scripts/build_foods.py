#!/usr/bin/env python3
"""Baut app/src/main/assets/foods.db aus BLS 4.0 (CC BY 4.0) und Open Food Facts (ODbL).

Aufruf:
  curl -s https://openfoodfacts-ds.s3.eu-west-3.amazonaws.com/en.openfoodfacts.org.products.csv.gz | gunzip \
    | python3 scripts/build_foods.py --off - --bls BLS_4_0_Daten_2025_DE.xlsx --version 2

--version muss zu FoodDatabase.VERSION passen; bei neuen Daten beide erhöhen, dann ersetzt die App ihre Kopie.
Die BLS-Datei braucht das Paket openpyxl. Quellen und Lizenzen: docs/DATA_SOURCES.md.

IDs: Produkte = Barcode als Zahl, BLS = BLS_BASE + BLS-Code als Zahl zur Basis 36 (siehe FoodEntity).
"""
import argparse
import csv
import html
import math
import os
import re
import sqlite3
import sys

BLS_BASE = 100_000_000_000_000
BLS_ZERO = {"TR", "<LOD", "<LOQ", "<LOD or <LOQ"}
csv.field_size_limit(10**9)


def num(text):
    try:
        v = float(str(text).replace(",", "."))
    except ValueError:
        return None
    return v if math.isfinite(v) else None


def clean(text, limit):
    text = html.unescape(html.unescape(text or ""))
    text = re.sub(r"[\u0000-\u001f\u200b-\u200f\u2028-\u202e\ufeff]", " ", text)
    return re.sub(r"\s+", " ", text).strip()[:limit].strip()


def barcode(text):
    """Gleiche Regeln wie Barcode.normalize in :core, Ergebnis als Zahl."""
    if not re.fullmatch(r"[0-9]{8}|[0-9]{12,14}", text):
        return None
    total = sum(int(c) * (3 if i % 2 == 0 else 1) for i, c in enumerate(reversed(text[:-1])))
    return int(text) if (10 - total % 10) % 10 == int(text[-1]) and int(text) > 0 else None


def pick_name(main, abbreviated, generic, extra):
    """Name eines Produkts. Manche Einträge haben nur einen deutschen oder gar keinen `product_name` in der CSV
    (Beispiel: 4255773600087, nur `product_name_de` gefüllt). Reihenfolge: product_name, Kurzname, generic_name,
    dann der Name aus der Zusatzdatei `--names` (aus dem JSON-Export, siehe scripts/off_missing_names.py)."""
    for candidate in (main, abbreviated, generic, extra):
        name = clean(candidate, 120)
        if len(name) >= 2:
            return name
    return ""


def plausible(kcal, protein, carbs, fat):
    values = (kcal, protein, carbs, fat)
    if any(v is None or v < 0 for v in values) or kcal > 900 or protein + carbs + fat > 102:
        return False
    computed = 4 * protein + 4 * carbs + 9 * fat
    # Zu wenig kcal für die Makros (Spielraum für Ballaststoffe und Süßungsmittel) oder viel zu viel (kJ als kcal; Spielraum für Alkohol).
    return computed <= 2 * kcal + 30 and kcal <= computed + 350


# Wie FoodKind in :core
FOOD, DRINK, PRODUCE, ALCOHOL = range(4)
MAX_PRODUCE_KCAL = 100  # Darüber liegen Trockenfrüchte und Ähnliches, deren Zucker zählt.
MAX_DRINK_KCAL = 100  # Darüber liegen Pulver und Bohnen, die nur als Getränk einsortiert sind.
PRODUCE_TAGS = {"en:fresh-fruits", "en:frozen-fruits", "en:fresh-vegetables", "en:frozen-vegetables"}


def off_kind(tags, kcal):
    if "en:alcoholic-beverages" in tags:
        return ALCOHOL
    if "en:beverages" in tags and not tags & {"en:milks", "en:dairies"} and kcal <= MAX_DRINK_KCAL:
        return DRINK
    return PRODUCE if tags & PRODUCE_TAGS and kcal < MAX_PRODUCE_KCAL else FOOD


def bls_kind(code, name, kcal):
    """Der erste Buchstabe des BLS-Codes ist die Lebensmittelgruppe: F Obst, G Gemüse, N alkoholfreie, P alkoholische Getränke."""
    name = name.lower()
    if code[0] == "P":
        return ALCOHOL
    if code[0] == "N":
        return DRINK if kcal <= MAX_DRINK_KCAL else FOOD
    if code[0] in "FG":
        if re.search(r"saft|nektar(?!ine)|smoothie", name) and kcal <= MAX_DRINK_KCAL:
            return DRINK
        if kcal < MAX_PRODUCE_KCAL and not re.search(r"gezuckert(?<!ungezuckert)|zucker(art|zusatz)|mit zucker", name):
            return PRODUCE
    return FOOD


def details(carbs, fat, sugar, saturated, fiber, salt):
    """Einzelne unmögliche Angaben gelten als unbekannt, der Rest des Eintrags bleibt nutzbar."""
    def ok(v, limit):
        return v if v is not None and 0 <= v <= limit else None

    return ok(sugar, carbs + 1), ok(saturated, fat + 0.5), ok(fiber, 100), ok(salt, 100)


def off_rows(path, names=None):
    names = names or {}
    stream = sys.stdin if path == "-" else open(path, encoding="utf-8", errors="replace")
    reader = csv.reader((line.replace("\0", "") for line in stream), delimiter="\t", quoting=csv.QUOTE_NONE)
    head = {name: i for i, name in enumerate(next(reader))}
    for row in reader:
        get = lambda name: row[head[name]] if head[name] < len(row) else ""
        countries = get("countries_tags").split(",")
        if "en:germany" not in countries:
            continue
        code = barcode(get("code"))
        name = pick_name(get("product_name"), get("abbreviated_product_name"), get("generic_name"), names.get(get("code")))
        values = [num(get(k)) for k in ("energy-kcal_100g", "proteins_100g", "carbohydrates_100g", "fat_100g")]
        if code is None or len(name) < 2 or not plausible(*values):
            continue
        brand = clean(get("brands").split(",")[0], 60)
        portion = num(get("serving_quantity"))
        portion = round(portion) if portion and 1 <= portion <= 1000 else None
        # Beliebtheit zählt weltweit, deshalb Bonus für Produkte nur aus Deutschland und deutsche Barcodes (400 bis 440).
        rank = round(10 * math.log2(1 + (num(get("unique_scans_n")) or 0)))
        rank += 30 if countries == ["en:germany"] else 0
        rank += 30 if 400 <= code // 10**10 <= 440 else 0
        more = details(values[2], values[3], *(num(get(k)) for k in ("sugars_100g", "saturated-fat_100g", "fiber_100g", "salt_100g")))
        yield code, name, brand, values, more, off_kind(set(get("categories_tags").split(",")), values[0]), portion, rank


def bls_rows(path):
    from openpyxl import load_workbook

    rows = load_workbook(path, read_only=True, data_only=True).worksheets[0].iter_rows(values_only=True)
    head = [str(c or "") for c in next(rows)]

    def column(*starts):
        hits = [i for i, h in enumerate(head) if any(h.startswith(s) for s in starts)]
        if not hits:
            sys.exit(f"BLS-Spalte fehlt: {starts}; vorhanden: {head[:20]}")
        return hits[0]

    code_i, name_i = column("BLS Code", "BLS-Code"), column("Lebensmittelbezeichnung")
    value_i = [column("ENERCC"), column("PROT625"), column("CHO "), column("FAT ")]
    more_i = [column("SUGAR "), column("FASAT "), column("FIBT "), column("NACL ")]
    for row in rows:
        code, name = str(row[code_i] or "").strip(), clean(str(row[name_i] or ""), 120)
        if not re.fullmatch(r"[A-Z][0-9A-Z]{6}", code) or not name:
            continue
        # Spuren und Werte unter der Nachweisgrenze zählen als 0.
        values, more = ([0.0 if str(row[i]) in BLS_ZERO else num(row[i]) for i in ix] for ix in (value_i, more_i))
        if any(v is None or v < 0 for v in values):
            continue
        rid = BLS_BASE + int(code, 36)
        # Kurze Namen sind meist das Grundlebensmittel ("Apfel roh"), lange die Zubereitungen; so mischen sie sich mit den Produkten.
        yield rid, name, "", values, details(values[2], values[3], *more), bls_kind(code, name, values[0]), None, max(130 - len(name), 10)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--off", required=True)
    p.add_argument("--bls", required=True)
    p.add_argument("--version", type=int, required=True)
    p.add_argument("--names", help="TSV mit Barcode und Name für Produkte ohne product_name (optional, scripts/off_missing_names.py)")
    p.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "../app/src/main/assets/foods.db"))
    a = p.parse_args()
    names = {}
    if a.names:
        with open(a.names, encoding="utf-8") as f:
            names = dict(line.rstrip("\n").split("\t", 1) for line in f if "\t" in line)
    if os.path.exists(a.out):
        os.remove(a.out)
    db = sqlite3.connect(a.out)
    # Muss exakt dem Schema von FoodDatabase entsprechen (shared/schemas/...FoodDatabase), Room prüft es beim Öffnen.
    db.execute(
        "CREATE TABLE food (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `brand` TEXT NOT NULL, `kcal` INTEGER NOT NULL, "
        "`proteinTenths` INTEGER NOT NULL, `carbsTenths` INTEGER NOT NULL, `fatTenths` INTEGER NOT NULL, "
        "`sugarTenths` INTEGER, `saturatedFatTenths` INTEGER, `fiberTenths` INTEGER, `saltHundredths` INTEGER, `kind` INTEGER NOT NULL, "
        "`portionG` INTEGER, `rank` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    )
    db.execute("CREATE VIRTUAL TABLE `food_fts` USING FTS4(`name` TEXT NOT NULL, `brand` TEXT NOT NULL, tokenize=unicode61, content=`food`)")
    counts = {}
    for label, rows in (("BLS", bls_rows(a.bls)), ("Open Food Facts", off_rows(a.off, names))):
        before = db.execute("SELECT count(*) FROM food").fetchone()[0]
        db.executemany(
            "INSERT OR IGNORE INTO food VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (
                (i, n, b, round(v[0]), *(round(x * 10) for x in v[1:]),
                 *(None if x is None else round(x * f) for x, f in zip(m, (10, 10, 10, 100))), k, po, r)
                for i, n, b, v, m, k, po, r in rows
            ),
        )
        counts[label] = db.execute("SELECT count(*) FROM food").fetchone()[0] - before
        if counts[label] < 5000:
            sys.exit(f"{label}: nur {counts[label]} Lebensmittel gelesen, Abbruch")
    db.execute("INSERT INTO food_fts(food_fts) VALUES('rebuild')")
    db.execute("INSERT INTO food_fts(food_fts) VALUES('optimize')")
    db.execute(f"PRAGMA user_version = {a.version}")
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(counts, f"{os.path.getsize(a.out) / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
