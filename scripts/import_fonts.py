"""Fetch pinned OFL fonts and package the license with each original font."""
import argparse
import concurrent.futures
import hashlib
import json
from pathlib import Path
from urllib.parse import quote
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
SOURCE = "https://raw.githubusercontent.com/google/fonts/659809eda7ec80537c26fcc286990c183a71dab0/"


def install(path, output, expected):
    if output.is_file() and hashlib.sha256(output.read_bytes()).hexdigest() == expected:
        return
    with urlopen(Request(SOURCE + quote(path), headers={"User-Agent": "DivineHarmonyBuild/1.0"}), timeout=60) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != expected:
        raise ValueError(f"Unexpected font or license checksum for {path}")
    output.write_bytes(data)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    fonts = args.output / "res/font"
    licenses = args.output / "assets/font-licenses"
    fonts.mkdir(parents=True, exist_ok=True)
    licenses.mkdir(parents=True, exist_ok=True)
    manifest = json.loads((ROOT / "scripture/fonts.json").read_text(encoding="utf-8"))
    with concurrent.futures.ThreadPoolExecutor(max_workers=7) as workers:
        jobs = []
        for name, entry in manifest.items():
            jobs.append(workers.submit(install, entry["path"] + entry["file"],
                                       fonts / f"noto_{name}.ttf", entry["fontSha256"]))
            jobs.append(workers.submit(install, entry["path"] + "OFL.txt",
                                       licenses / f"noto_{name}.txt", entry["licenseSha256"]))
        for job in jobs:
            job.result()


if __name__ == "__main__":
    main()
