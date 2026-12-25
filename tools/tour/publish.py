#!/usr/bin/env python3
"""publish.py : puts the last recording in the web page, with the times of its chapters."""
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RECORDING, SITE = ROOT / 'target/tour', ROOT / 'site'
PLACES = {'tour.mp4': SITE, 'tour.vtt': SITE, 'tour.webp': SITE / 'img'}


def main():
    missing = [name for name in PLACES if not (RECORDING / name).exists()]
    if missing:
        raise SystemExit(f'The recording is not complete: {RECORDING} has no {", ".join(missing)}')
    times = [line.split(' ')[0] for line in (RECORDING / 'chapters.txt').read_text().splitlines()]
    page = SITE / 'index.html'
    before, chapters, after = re.split(r'(const CHAPTERS = \[\n.*?\n\];)', page.read_text(), flags=re.DOTALL)
    count = len(re.findall(r'^  \[', chapters, re.MULTILINE))
    if count != len(times):
        raise SystemExit(f'The tour has {len(times)} chapters and the page has {count}: change CHAPTERS in {page} first')
    remaining = iter(times)
    chapters = re.sub(r'^  \[[\d.]+', lambda _: '  [' + next(remaining), chapters, flags=re.MULTILINE)
    page.write_text(before + chapters + after)
    for name, place in PLACES.items():
        shutil.copy(RECORDING / name, place)


if __name__ == '__main__':
    main()
