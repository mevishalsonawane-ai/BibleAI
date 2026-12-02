import gzip
import json
import sqlite3
import tempfile
import unittest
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
                dbfile.write_bytes(gzip.decompress((assets / (ed["id"] + ".gz")).read_bytes()))
                db = sqlite3.connect(dbfile)
                try:
                    self.assertEqual(db.execute("select count(distinct book),count(*) from verse").fetchone(),
                                     (73 if ed["canon"] == "Catholic" else 66, ed["rows"] - len(ed["omissions"])))
                    for book, chapter, verse in [('PSA',23,'1'),('PHP',4,'13'),('LUK',1,'37'),('GEN',1,'1')]:
                        self.assertTrue(db.execute("select text from verse where book=? and chapter=? and label=?",
                                                   (book, chapter, verse)).fetchone()[0].strip())
                finally:
                    db.close()


if __name__ == "__main__":
    unittest.main()
