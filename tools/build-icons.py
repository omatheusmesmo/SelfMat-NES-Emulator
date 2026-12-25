#!/usr/bin/env python3
"""build-icons.py : draws the icons of the web page and the installers, in site, from the S of the logo. Needs Pillow.

Each dot of the letter takes whole pixels at every size, so that it is still sharp in the tab of a browser.
"""
from pathlib import Path

from PIL import Image, ImageDraw

SITE = Path(__file__).resolve().parents[1] / 'site'
LETTER = [
    '.11111.',
    '111.111',
    '111....',
    '.22222.',
    '....222',
    '333.333',
    '.33333.',
]
COLORS = {'1': '#e4c490', '2': '#ec6a64', '3': '#b062ec'}
GROUND = '#15111d'
DOTS = len(LETTER)
CORNER = .18
SMOOTH = 8
# How many pixels each dot takes. The small icons have almost no margin.
SMALL = {16: 2, 24: 3, 32: 4, 48: 6}


def draw(size):
    dot = SMALL.get(size, size * 5 // 8 // DOTS)
    corners = Image.new('L', (size * SMOOTH, size * SMOOTH))
    ImageDraw.Draw(corners).rounded_rectangle((0, 0, *corners.size), corners.width * CORNER, fill=255)
    icon = Image.new('RGBA', (size, size), GROUND)
    pencil, margin = ImageDraw.Draw(icon), (size - DOTS * dot) // 2
    for row, dots in enumerate(LETTER):
        for column, color in enumerate(dots):
            if color in COLORS:
                x, y = margin + column * dot, margin + row * dot
                pencil.rectangle((x, y, x + dot - 1, y + dot - 1), fill=COLORS[color])
    icon.putalpha(corners.resize(icon.size, Image.Resampling.BOX))
    return icon


def favicon():
    dots = ''.join(f'<path fill="{ink}" d="' + ''.join(
        f'M{column} {row}h1v1h-1z' for row, line in enumerate(LETTER) for column, color in enumerate(line) if color == mark
    ) + '"/>' for mark, ink in COLORS.items())
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="-.5 -.5 8 8" shape-rendering="crispEdges">'
            f'<rect x="-.5" y="-.5" width="8" height="8" rx="1.4" fill="{GROUND}" shape-rendering="auto"/>{dots}</svg>\n')


def main():
    (SITE / 'favicon.svg').write_text(favicon())
    draw(192).save(SITE / 'icon.png', optimize=True)
    windows = [draw(size) for size in (256, 64, 48, 32, 24, 16)]
    windows[0].save(SITE / 'icon.ico', sizes=[icon.size for icon in windows], append_images=windows[1:])
    draw(1024).save(SITE / 'icon.icns', append_images=[draw(size) for size in (32, 64, 128, 256, 512)])


if __name__ == '__main__':
    main()
