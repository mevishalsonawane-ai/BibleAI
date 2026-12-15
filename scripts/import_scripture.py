"""Build offline scripture assets from checksum-locked eBible.org VPL archives."""
import argparse
import gzip
import hashlib
import json
import re
import shutil
import sqlite3
import tempfile
import time
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# eBible.org rejects the default Python-urllib agent with HTTP 403.
HEADERS = {"User-Agent": "DivineHarmonyBuild/1.0 (+https://github.com/mevishalsonawane-ai/BibleAI)",
           "Accept": "application/zip,*/*"}


def download(url, out, attempts=4):
    for attempt in range(1, attempts + 1):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=HEADERS), timeout=120) as response:
                shutil.copyfileobj(response, out)
            return
        except Exception as error:  # network hiccups on CI runners
            if attempt == attempts:
                raise RuntimeError(f"Could not download {url}: {error}. Prepopulate build/scripture-cache to build offline.") from error
            out.seek(0); out.truncate()
            time.sleep(5 * attempt)


def verified(data, digest):
    if data.startswith(b"version https://git-lfs") or hashlib.sha256(data).hexdigest() != digest:
        raise ValueError("Source payload failed checksum verification")
    return data


def verses(xml, edition):
    root = ET.fromstring(xml)
    if root.tag != "verseFile" or len(root) != edition["rows"]:
        raise ValueError("Invalid edition or verse count")
    chapters = {}
    seen = set()
    omissions = set(edition["omissions"])
    for row in root:
        book, chapter, label = (row.attrib[k] for k in ("b", "c", "v"))
        if row.tag != "v" or len(row) or book not in edition["books"] or not re.fullmatch(r"[1-9]\d*", chapter):
            raise ValueError(f"Invalid verse {row.attrib}")
        if not re.fullmatch(r"[1-9]\d*(?:-[1-9]\d*)?", label):
            raise ValueError(f"Invalid verse label {label}")
        ref = f"{book} {chapter}:{label}"
        if ref in seen:
            raise ValueError(f"Duplicate reference {ref}")
        seen.add(ref)
        chapters.setdefault(book, set()).add(int(chapter))
        if not (row.text or "").strip():
            if ref not in omissions:
                raise ValueError(f"Unexpected empty verse {ref}")
            omissions.remove(ref)
            continue
        yield book, int(chapter), label, row.text
    if omissions or any(chapters.get(b) != set(range(1, count + 1)) for b, (_, count) in edition["books"].items()):
        raise ValueError("Chapter coverage or source omissions changed")


def build(edition, cache, dest):
    eid = edition["id"]
    archive = cache / (eid + ".zip")
    if not archive.exists():
        with tempfile.NamedTemporaryFile(dir=cache, delete=False) as temp:
            try:
                download(edition["source"], temp)
                temp.flush()
                with zipfile.ZipFile(temp.name) as z:
                    verified(z.read(eid + "_vpl.xml"), edition["xmlSha256"])
                Path(temp.name).replace(archive)
            finally:
                Path(temp.name).unlink(missing_ok=True)
    with zipfile.ZipFile(archive) as z:
        xml = verified(z.read(eid + "_vpl.xml"), edition["xmlSha256"])
        notice = verified(z.read(eid + "_about.htm"), edition["noticeSha256"])
    with tempfile.TemporaryDirectory(dir=dest) as tmp:
        path = Path(tmp) / "scripture.db"
        db = sqlite3.connect(path)
        try:
            db.executescript("""
                PRAGMA user_version=1;
                CREATE TABLE verse(book TEXT NOT NULL, chapter INTEGER NOT NULL,
                    label TEXT NOT NULL, text TEXT NOT NULL, UNIQUE(book,chapter,label));
            """)
            db.executemany("INSERT INTO verse VALUES (?,?,?,?)", verses(xml, edition))
            db.commit()
            if db.execute("PRAGMA integrity_check").fetchone() != ("ok",):
                raise ValueError("Database integrity check failed")
        finally:
            db.close()
        zipped = Path(tmp) / "data.gz"
        with path.open("rb") as src, zipped.open("wb") as out, gzip.GzipFile(filename="", fileobj=out, mode="wb", mtime=0, compresslevel=6) as gz:
            shutil.copyfileobj(src, gz)
        zipped.replace(dest / (eid + ".pack"))
    (dest / (eid + ".htm")).write_bytes(notice)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    args.cache.mkdir(parents=True, exist_ok=True)
    args.output.mkdir(parents=True, exist_ok=True)
    editions = json.loads((ROOT / "scripture/editions.json").read_text())
    for edition in editions:
        build(edition, args.cache, args.output)
    (args.output / "catalog.json").write_text(json.dumps(editions, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
