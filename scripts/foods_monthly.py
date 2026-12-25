#!/usr/bin/env python3
"""Hilfen für das monatliche Datenbank-Update (.github/workflows/foods-update.yml).

  bump                      Version, Build-Nummer und FoodDatabase.VERSION um eins erhöhen, Schema kopieren, gibt die neue App-Version aus
  creator CSV_GZ --user U   Produkte eines Open-Food-Facts-Kontos aus dem CSV-Export (Barcode, Name, Marke, Anlagedatum)
  summary OLD NEW ...       Übersicht für den PR und Texte für CHANGELOG, Neuerungen und DATA_SOURCES

Reine Textarbeit auf dem Repo, kein Netz. Tests: scripts/test_foods_monthly.py
"""
import argparse
import csv
import datetime
import gzip
import json
import os
import re
import shutil
import sqlite3
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
GRADLE = os.path.join(ROOT, "app/build.gradle.kts")
FOOD_DB_KT = os.path.join(ROOT, "shared/src/commonMain/kotlin/de/gymtracker/data/nutrition/FoodDatabase.kt")
SCHEMAS = os.path.join(ROOT, "shared/schemas/de.gymtracker.data.nutrition.FoodDatabase")
CHANGELOG = os.path.join(ROOT, "CHANGELOG.md")
APP_NOTES = os.path.join(ROOT, "core/src/commonMain/kotlin/de/gymtracker/core/release/Changelog.kt")
DATA_SOURCES = os.path.join(ROOT, "docs/DATA_SOURCES.md")
csv.field_size_limit(10**9)


def bump_gradle(text):
    """Patch-Version und Build-Nummer um eins erhöhen. Gibt (neuer Text, neue Version) zurück."""
    m = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)(-[a-z]+)?"', text)
    c = re.search(r"versionCode = (\d+)", text)
    if not m or not c:
        raise ValueError("versionName oder versionCode nicht gefunden")
    version = f"{m[1]}.{m[2]}.{int(m[3]) + 1}"
    text = text.replace(m[0], f'versionName = "{version}{m[4] or ""}"', 1)
    text = text.replace(c[0], f"versionCode = {int(c[1]) + 1}", 1)
    return text, version


def bump_food_db(text):
    m = re.search(r"const val VERSION = (\d+)", text)
    if not m:
        raise ValueError("FoodDatabase.VERSION nicht gefunden")
    n = int(m[1]) + 1
    return text.replace(m[0], f"const val VERSION = {n}", 1), n


def add_changelog(text, version, date, line):
    section = f"## {version} Beta ({date})\n\nNeu:\n- {line}\n\n"
    i = text.index("\n## ") + 1
    return text[:i] + section + text[i:]


def add_app_note(text, version, de, en):
    marker = "val releases: List<ReleaseNote> = listOf(\n"
    note = f'        ReleaseNote("{version}", listOf(\n            tr({json.dumps(de, ensure_ascii=False)}, {json.dumps(en, ensure_ascii=False)}),\n        )),\n'
    i = text.index(marker) + len(marker)
    return text[:i] + note + text[i:]


def update_data_sources(text, count, date):
    """Zahl und Datum in der Zeile zu Open Food Facts."""
    def fix(line):
        line = re.sub(r"[\d.]+ Produkte mit Verkaufsland", f"{count:,} Produkte mit Verkaufsland".replace(",", "."), line, count=1)
        return re.sub(r"Export vom \d{4}-\d{2}-\d{2}", f"Export vom {date}", line, count=1)
    return "\n".join(fix(l) if l.startswith("| Open Food Facts |") else l for l in text.split("\n"))


def creator_rows(lines, user):
    """Produkte, die das Konto `user` angelegt hat, aus dem CSV-Export (Tab-getrennt)."""
    reader = csv.reader((l.replace("\0", "") for l in lines), delimiter="\t", quoting=csv.QUOTE_NONE)
    h = next(reader)
    ix = {k: h.index(k) for k in ("code", "creator", "created_t", "product_name", "brands")}
    for row in reader:
        if len(row) > max(ix.values()) and row[ix["creator"]].lower() == user.lower():
            t = row[ix["created_t"]]
            day = datetime.datetime.fromtimestamp(int(t), datetime.timezone.utc).strftime("%Y-%m-%d") if t.isdigit() else ""
            yield row[ix["code"]], row[ix["product_name"]], row[ix["brands"]], day, int(t) if t.isdigit() else 0


def db_ids(path):
    db = sqlite3.connect(path)
    try:
        return {r[0]: r[1] for r in db.execute("select id, name from food")}
    finally:
        db.close()


def summary(old_db, new_db, stick, version, date, sample=10):
    """Übersicht als Daten (für das Dashboard, docs/foods-updates/<version>.json) und als PR-Text."""
    old, new = db_ids(old_db), db_ids(new_db)
    added = sorted(set(new) - set(old))
    added_set = set(added)
    removed = sorted(set(old) - set(new))
    mb = lambda p: round(os.path.getsize(p) / 1e6, 1)
    rows = []
    for code, name, brand, day, created_t in stick:
        key = int(code) if code.isdigit() else -1
        state = "new" if key in added_set else ("before" if key in old else "filtered")
        rows.append({"barcode": code, "name": name, "brand": brand, "created": day, "createdT": created_t, "state": state})
    data = {
        "version": version, "date": date,
        "entriesBefore": len(old), "entriesAfter": len(new), "added": len(added), "removed": len(removed),
        "sizeBeforeMb": mb(old_db), "sizeAfterMb": mb(new_db),
        "stickpump": rows,
        "sampleAdded": [{"barcode": str(i), "name": new[i]} for i in added[:sample]],
    }
    label = {"new": "neu", "before": "schon vorher", "filtered": "nicht enthalten (Filter)"}
    dots = lambda n: f"{n:,}".replace(",", ".")
    out = [
        f"## Datenbank-Update für Stickpump {version}",
        "",
        f"- Einträge: {dots(len(old))} auf {dots(len(new))} ({dots(len(added))} neu, {dots(len(removed))} entfallen)",
        f"- Größe: {data['sizeBeforeMb']} MB auf {data['sizeAfterMb']} MB",
        "",
        f"### Über Stickpump geteilt ({len(rows)})",
        "",
    ]
    if rows:
        out += ["| Barcode | Name | Marke | Angelegt | in der App-Datenbank |", "|---|---|---|---|---|"]
        out += [f"| {r['barcode']} | {r['name'] or '(ohne Namen)'} | {r['brand']} | {r['created']} | {label[r['state']]} |" for r in rows[:100]]
    else:
        out.append("Noch keine.")
    out += ["", "### Einige neue Einträge", ""]
    out += [f"- {r['name']} ({r['barcode']})" for r in data["sampleAdded"]] or ["Keine."]
    out += ["", "Nach dem Mergen veröffentlicht das Release automatisch die Android-App und hängt das Web-App-ZIP an."]
    return "\n".join(out) + "\n", data


def overview(data, pr_url):
    """Format für das Dashboard (Artifact `db-overview`, Datei overview.json)."""
    new_stick = sum(1 for r in data["stickpump"] if r["state"] == "new")
    return {
        "month": data["date"][:7], "version": data["version"], "prUrl": pr_url,
        "entriesBefore": data["entriesBefore"], "entriesAfter": data["entriesAfter"],
        "sizeMbBefore": data["sizeBeforeMb"], "sizeMbAfter": data["sizeAfterMb"],
        "stickpumpEntries": [{"barcode": r["barcode"], "name": r["name"], "brands": r["brand"], "createdT": r["createdT"], "state": r["state"]} for r in data["stickpump"]],
        "otherNewCount": data["added"] - new_stick,
    }


def main(argv=None):
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("bump")
    c = sub.add_parser("creator")
    c.add_argument("csv_gz")
    c.add_argument("--user", required=True)
    o = sub.add_parser("overview")
    o.add_argument("data_json")
    o.add_argument("--pr-url", default="")
    o.add_argument("--out", required=True)
    s = sub.add_parser("summary")
    s.add_argument("old_db")
    s.add_argument("new_db")
    s.add_argument("--stick", help="Ausgabe von `creator` als JSON")
    s.add_argument("--version", required=True)
    s.add_argument("--date", required=True)
    s.add_argument("--out", required=True, help="PR-Text")
    s.add_argument("--json-out", required=True, help="Übersicht für das Dashboard, z. B. docs/foods-updates/5.3.1.json")
    s.add_argument("--min-ratio", type=float, default=0.9, help="Abbruch, wenn die neue Datenbank kleiner als dieser Anteil der alten ist")
    a = p.parse_args(argv)

    if a.cmd == "bump":
        text, version = bump_gradle(open(GRADLE, encoding="utf-8").read())
        open(GRADLE, "w", encoding="utf-8").write(text)
        text, n = bump_food_db(open(FOOD_DB_KT, encoding="utf-8").read())
        open(FOOD_DB_KT, "w", encoding="utf-8").write(text)
        old = json.load(open(os.path.join(SCHEMAS, f"{n - 1}.json"), encoding="utf-8"))
        old["database"]["version"] = n
        with open(os.path.join(SCHEMAS, f"{n}.json"), "w", encoding="utf-8") as f:
            json.dump(old, f, indent=2, ensure_ascii=False)
            f.write("\n")
        print(version)
    elif a.cmd == "overview":
        with open(a.data_json, encoding="utf-8") as f:
            data = json.load(f)
        with open(a.out, "w", encoding="utf-8") as f:
            json.dump(overview(data, a.pr_url or None), f, indent=2, ensure_ascii=False)
            f.write("\n")
    elif a.cmd == "creator":
        with gzip.open(a.csv_gz, "rt", encoding="utf-8", errors="replace") as f:
            json.dump(list(creator_rows(f, a.user)), sys.stdout, ensure_ascii=False)
    else:
        stick = []
        if a.stick:
            with open(a.stick, encoding="utf-8") as f:
                stick = json.load(f)
        text, data = summary(a.old_db, a.new_db, stick, a.version, a.date)
        n_old, n_new, n_added = data["entriesBefore"], data["entriesAfter"], data["added"]
        n_stick = sum(1 for r in data["stickpump"] if r["state"] == "new")
        if n_new < n_old * a.min_ratio:
            sys.exit(f"Abbruch: {n_new} Einträge, vorher {n_old}. Das sieht nach einem kaputten Export aus.")
        open(a.out, "w", encoding="utf-8").write(text)
        os.makedirs(os.path.dirname(os.path.abspath(a.json_out)), exist_ok=True)
        with open(a.json_out, "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write("\n")
        dots = lambda n: f"{n:,}".replace(",", ".")
        de = f"Lebensmitteldatenbank aktualisiert: {dots(n_new)} Einträge, {dots(n_added)} neu"
        en = f"Food database updated: {n_new:,} entries, {n_added:,} new"
        if n_stick:
            de += f", darunter {n_stick} über Stickpump geteilte"
            en += f", {n_stick} of them shared through Stickpump"
        line = f"**Lebensmitteldatenbank:** Monatliches Update aus Open Food Facts, {dots(n_new)} Einträge ({dots(n_added)} neu). Der Scan findet mehr Produkte."
        for path, fn in ((CHANGELOG, lambda t: add_changelog(t, a.version, a.date, line)),
                         (APP_NOTES, lambda t: add_app_note(t, a.version, de, en)),
                         (DATA_SOURCES, lambda t: update_data_sources(t, n_new - 7137, a.date))):
            t = open(path, encoding="utf-8").read()
            open(path, "w", encoding="utf-8").write(fn(t))


if __name__ == "__main__":
    main()
