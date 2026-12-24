#!/usr/bin/env python3
"""Prüft die Namenswahl von build_foods.py. Aufruf: python3 scripts/test_build_foods.py"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import build_foods as bf


class PickNameTest(unittest.TestCase):
    def test_product_name_wins(self):
        self.assertEqual(bf.pick_name("Skyr", "Sk", "Isländischer Skyr", "Skyr de"), "Skyr")

    def test_falls_back_in_order(self):
        self.assertEqual(bf.pick_name("", "Kurz", "Lang", "Extra"), "Kurz")
        self.assertEqual(bf.pick_name("", "", "Generisch", "Extra"), "Generisch")
        self.assertEqual(bf.pick_name("", "", "", "Whey Protein Konzentrat, Milchschokolade"), "Whey Protein Konzentrat, Milchschokolade")

    def test_no_name_stays_empty(self):
        self.assertEqual(bf.pick_name("", " ", "x", None), "")

    def test_short_or_dirty_names_are_cleaned(self):
        self.assertEqual(bf.pick_name("a", "", "", "  Milch\u200b  Schokolade "), "Milch Schokolade")

    def test_off_rows_uses_extra_names(self):
        head = "code\tproduct_name\tabbreviated_product_name\tgeneric_name\tcountries_tags\tenergy-kcal_100g\tproteins_100g\tcarbohydrates_100g\tfat_100g\tbrands\tserving_quantity\tunique_scans_n\tcategories_tags\tsugars_100g\tsaturated-fat_100g\tfiber_100g\tsalt_100g"
        row = "4255773600087\t\t\t\ten:germany\t371\t74\t6.6\t6.2\tR\u00fchls Bestes\t30\t0\t\t5.9\t3.9\t\t0.3"
        import io, tempfile
        with tempfile.NamedTemporaryFile("w", suffix=".tsv", delete=False, encoding="utf-8") as f:
            f.write(head + "\n" + row + "\n")
        try:
            self.assertEqual(list(bf.off_rows(f.name)), [])
            rows = list(bf.off_rows(f.name, {"4255773600087": "Whey Protein Konzentrat, Milchschokolade"}))
            self.assertEqual(len(rows), 1)
            self.assertEqual(rows[0][0], 4255773600087)
            self.assertEqual(rows[0][1], "Whey Protein Konzentrat, Milchschokolade")
        finally:
            os.unlink(f.name)


if __name__ == "__main__":
    unittest.main()
