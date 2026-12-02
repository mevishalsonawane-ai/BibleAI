import gzip
import json
import sqlite3
import tempfile
import unittest
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path
from import_scripture import ROOT, verified, verses

EDITION = {"rows": 1, "books": {"GEN": ["Genesis", 1]}, "omissions": []}


def parse(xml_rows, **changes):
    source = ("<verseFile>" + xml_rows + "</verseFile>").encode()
    return list(verses(source, EDITION | changes))


class ImportTests(unittest.TestCase):
    def test_preserves_unicode_and_bridge(self):
        self.assertEqual(parse('<v b="GEN" c="1" v="1-2"> आरंभ </v>'),
                         [("GEN", 1, "1-2", " आरंभ ")])

    def test_duplicate(self):
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            parse('<v b="GEN" c="1" v="1">text</v>' * 2, rows=2)

    def test_missing_chapter(self):
        with self.assertRaisesRegex(ValueError, "coverage"):
            parse('<v b="GEN" c="1" v="1">text</v>', books={"GEN": ["Genesis", 2]})

    def test_empty_or_malformed_reference(self):
        for label, text in [("1", " "), ("0", "text"), ("a", "text")]:
            with self.subTest(label=label), self.assertRaises(ValueError):
                parse(f'<v b="GEN" c="1" v="{label}">{text}</v>')

    def test_pointer_and_corruption(self):
        for payload in [b"version https://git-lfs.github.com/spec/v1", b"corrupt"]:
            with self.assertRaises(ValueError):
                verified(payload, "0" * 64)

    def test_only_pinned_omissions(self):
        self.assertEqual(parse('<v b="GEN" c="1" v="1"/>', omissions=["GEN 1:1"]), [])

    def test_bundled_databases(self):
        assets = ROOT / "app/build/generated/scriptureAssets/scripture"
        catalog = json.loads((assets / "catalog.json").read_text())
        self.assertEqual(len({ed["tag"] for ed in catalog}), 8)
        self.assertEqual(len(catalog), 9)
        for ed in catalog:
            with self.subTest(edition=ed["id"]), tempfile.TemporaryDirectory() as tmp:
                dbfile = Path(tmp) / "bible.db"
                dbfile.write_bytes(gzip.decompress((assets / (ed["id"] + ".pack")).read_bytes()))
                db = sqlite3.connect(dbfile)
                try:
                    self.assertEqual(db.execute("select count(distinct book),count(*) from verse").fetchone(),
                                     (73 if ed["canon"] == "Catholic" else 66, ed["rows"] - len(ed["omissions"])))
                    for book, chapter, verse in [('PSA',23,'1'),('PHP',4,'13'),('LUK',1,'37'),('GEN',1,'1')]:
                        self.assertTrue(db.execute("select text from verse where book=? and chapter=? and label=?",
                                                   (book, chapter, verse)).fetchone()[0].strip())
                finally:
                    db.close()

    def test_reading_plan_and_related_references_in_each_edition(self):
        import re
        source = ROOT / "app/src/main/java/org/bibleai"
        chapters = re.findall(r'"([1-3A-Z][A-Z]{2}) (\d+)"', (source / "ReadingPlans.kt").read_text())
        refs = [(book, int(chapter), 1) for book, chapter in chapters]
        refs.extend(("MRK", chapter, 1) for chapter in range(1, 17))
        refs.extend((book, int(chapter), int(verse)) for book, chapter, verse in
                    re.findall(r'"([1-3A-Z][A-Z]{2}) (\d+):(\d+)"', (source / "RelatedReadings.kt").read_text()))
        self.assertGreater(len(set(refs)), 40)
        assets = ROOT / "app/build/generated/scriptureAssets/scripture"
        for edition in json.loads((assets / "catalog.json").read_text()):
            with tempfile.TemporaryDirectory() as tmp:
                path = Path(tmp) / "scripture.db"
                path.write_bytes(gzip.decompress((assets / (edition["id"] + ".pack")).read_bytes()))
                db = sqlite3.connect(path)
                try:
                    for book, chapter, verse in refs:
                        labels = db.execute("select label from verse where book=? and chapter=?", (book, chapter))
                        self.assertTrue(any(int(label.split("-")[0]) <= verse <= int(label.split("-")[-1])
                                            for (label,) in labels), (edition["id"], book, chapter, verse))
                finally:
                    db.close()

    def test_apk_contains_readable_edition_packs_and_notices(self):
        path = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
        with zipfile.ZipFile(path) as apk:
            catalog = json.loads(apk.read("assets/scripture/catalog.json"))
            for ed in catalog:
                eid = ed["id"]
                with self.subTest(edition=eid), tempfile.TemporaryDirectory() as tmp:
                    dbfile = Path(tmp) / "scripture.db"
                    dbfile.write_bytes(gzip.decompress(apk.read(f"assets/scripture/{eid}.pack")))
                    with zipfile.ZipFile(ROOT / f"build/scripture-cache/{eid}.zip") as archive:
                        self.assertEqual(apk.read(f"assets/scripture/{eid}.htm"), archive.read(f"{eid}_about.htm"))
                        xml = ET.fromstring(archive.read(f"{eid}_vpl.xml"))
                        expected = [(v.get("b"), int(v.get("c")), v.get("v"), v.text)
                                    for v in xml if (v.text or "").strip()]
                    db = sqlite3.connect(dbfile)
                    try:
                        self.assertEqual(db.execute("SELECT * FROM verse ORDER BY rowid").fetchall(), expected)
                    finally:
                        db.close()

    def test_apk_contains_pinned_fonts_and_licenses(self):
        manifest = json.loads((ROOT / "scripture/fonts.json").read_text())
        path = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
        with zipfile.ZipFile(path) as apk:
            names = {Path(name).name: name for name in apk.namelist() if name.startswith("res/")}
            for font, entry in manifest.items():
                with self.subTest(font=font):
                    self.assertTrue(verified(apk.read(names[f"noto_{font}.ttf"]), entry["fontSha256"]))
                    self.assertTrue(verified(apk.read(f"assets/font-licenses/noto_{font}.txt"), entry["licenseSha256"]))


if __name__ == "__main__":
    unittest.main()
