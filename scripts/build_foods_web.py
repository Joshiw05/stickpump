#!/usr/bin/env python3
"""Baut die Lebensmitteldatenbank der Web-App aus app/src/main/assets/foods.db.

SQLite im Browser kennt FTS4 nicht, deshalb bekommt die Kopie einen FTS5-Index. Die Tabelle muss genau so heißen und aussehen,
wie Room 3 sie aus `FoodDatabase` erwartet (siehe web/build.gradle.kts, Task `sharedForWeb`). Das Ergebnis ist gzip-komprimiert und heißt .bin,
damit kein Server es unterwegs auspackt.

Aufruf: build_foods_web.py <foods.db> <foods.bin>
"""
import gzip
import os
import shutil
import sqlite3
import sys
import tempfile

source, target = sys.argv[1:]
with tempfile.TemporaryDirectory() as folder:
    copy = os.path.join(folder, "foods.db")
    shutil.copyfile(source, copy)
    db = sqlite3.connect(copy)
    db.execute("PRAGMA journal_mode = DELETE")
    db.execute("DROP TABLE food_fts")
    db.execute("CREATE VIRTUAL TABLE `food_fts` USING FTS5(`name`, `brand`, tokenize=`unicode61`, content=`food`)")
    db.execute("INSERT INTO food_fts(food_fts) VALUES('rebuild')")
    db.execute("INSERT INTO food_fts(food_fts) VALUES('optimize')")
    db.commit()
    db.execute("VACUUM")
    assert db.execute("SELECT count(*) FROM food_fts WHERE food_fts MATCH 'haferflocken'").fetchone()[0] > 0
    db.close()
    with open(copy, "rb") as raw, open(target, "wb") as out, gzip.GzipFile(filename="", fileobj=out, mode="wb", mtime=0) as packed:
        shutil.copyfileobj(raw, packed)
print(f"{target}: {os.path.getsize(target) / 1e6:.1f} MB")
