#!/usr/bin/env python3
"""Tests für foods_monthly.py. Aufruf: python3 -I scripts/test_foods_monthly.py"""
import os
import sqlite3
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import foods_monthly as fm  # noqa: E402


def make_db(path, rows):
    with sqlite3.connect(path) as db:
        db.execute("create table food (id integer primary key, name text)")
        db.executemany("insert into food values (?, ?)", rows)


class Tests(unittest.TestCase):
    def test_bump_gradle(self):
        text, v = fm.bump_gradle('versionCode = 48\n versionName = "5.3.0-beta"')
        self.assertEqual(v, "5.3.1")
        self.assertIn("versionCode = 49", text)
        self.assertIn('versionName = "5.3.1-beta"', text)

    def test_bump_food_db(self):
        text, n = fm.bump_food_db("const val VERSION = 3\n")
        self.assertEqual((text, n), ("const val VERSION = 4\n", 4))

    def test_changelog_goes_above_newest_version(self):
        text = fm.add_changelog("# Changelog\n\nText\n\n## 5.3.0 Beta (x)\n\nalt\n", "5.3.1", "2026-12-25", "**Neu:** x")
        self.assertLess(text.index("## 5.3.1"), text.index("## 5.3.0"))
        self.assertIn("- **Neu:** x", text)

    def test_app_note_is_first_release(self):
        text = fm.add_app_note("x\n    val releases: List<ReleaseNote> = listOf(\n        ReleaseNote(\"5.3.0\", listOf()),\n", "5.3.1", "Datenbank", "Database")
        self.assertLess(text.index('"5.3.1"'), text.index('"5.3.0"'))
        self.assertIn('tr("Datenbank", "Database")', text)

    def test_data_sources_line(self):
        text = fm.update_data_sources("| Open Food Facts | 241.732 Produkte mit Verkaufsland Deutschland, Export vom 2026-12-24 |\n| BLS | 7.137 |", 250000, "2027-01-01")
        self.assertIn("250.000 Produkte mit Verkaufsland Deutschland, Export vom 2027-01-01", text)
        self.assertIn("| BLS | 7.137 |", text)

    def test_creator_rows(self):
        head = "code\tcreator\tcreated_t\tproduct_name\tbrands"
        rows = fm.creator_rows([head, "4006381333931\tStickpump\t1798156800\tSkyr\tEhrmann", "4337182012344\tfoo\t1\tX\tY"], "stickpump")
        self.assertEqual(list(rows), [("4006381333931", "Skyr", "Ehrmann", "2026-12-25", 1798156800)])

    def test_summary(self):
        with tempfile.TemporaryDirectory() as d:
            old, new = os.path.join(d, "o.db"), os.path.join(d, "n.db")
            make_db(old, [(1, "a"), (2, "b")])
            make_db(new, [(1, "a"), (3, "c"), (4, "d")])
            stick = [("3", "c", "M", "2026-12-25", 5), ("1", "a", "", "2026-12-01", 4), ("9", "z", "", "2026-12-02", 3), ("x", "w", "", "", 0)]
            md, data = fm.summary(old, new, stick, "5.3.1", "2026-12-25")
        self.assertEqual((data["entriesBefore"], data["entriesAfter"], data["added"], data["removed"]), (2, 3, 2, 1))
        self.assertEqual([r["state"] for r in data["stickpump"]], ["new", "before", "filtered", "filtered"])
        self.assertIn("2 neu, 1 entfallen", md)
        o = fm.overview(data, "https://example/pr/1")
        self.assertEqual((o["month"], o["otherNewCount"], o["prUrl"]), ("2026-12", 1, "https://example/pr/1"))
        self.assertEqual(o["stickpumpEntries"][0], {"barcode": "3", "name": "c", "brands": "M", "createdT": 5, "state": "new"})

    def test_broken_export_aborts(self):
        with tempfile.TemporaryDirectory() as d:
            old, new, stick = (os.path.join(d, n) for n in ("o.db", "n.db", "s.json"))
            make_db(old, [(i, "x") for i in range(100)])
            make_db(new, [(i, "x") for i in range(10)])
            open(stick, "w").write("[]")
            with self.assertRaises(SystemExit):
                fm.main(["summary", old, new, "--stick", stick, "--version", "5.3.1", "--date", "2026-12-25",
                         "--out", os.path.join(d, "o.md"), "--json-out", os.path.join(d, "o.json")])


if __name__ == "__main__":
    unittest.main()
