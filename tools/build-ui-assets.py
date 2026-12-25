#!/usr/bin/env python3
"""Bakes the interface font and shapes into one alpha texture, and compiles the video filters.

Usage: tools/build-ui-assets.py <Recursive variable font file>
Needs Pillow and glslc. The results are committed, so this only runs when the look changes.
"""
import gzip
import math
import pathlib
import struct
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "src/main/resources/ui"
WIDTH = 1024
OVERSAMPLING = 2
PADDING = 2
CORNER_RADIUS = 64
GLOW_RADIUS = 64

# name: (size, [Monospace, Casual, Weight]), in the order of the Font enum
STYLES = {
    "LABEL": (13, [1, 0.5, 500]),
    "BODY": (16, [1, 0.5, 400]),
    "STRONG": (19, [0, 0.7, 700]),
    "TITLE": (32, [0, 0.8, 800]),
}
CHARACTERS = [chr(c) for c in range(32, 127)] + [chr(c) for c in range(0xA1, 0x100)] + ["\u2026"]


class Atlas:
    def __init__(self):
        self.image = Image.new("L", (WIDTH, 4096))
        self.x = self.y = self.row = 0

    def add(self, tile):
        width, height = tile.size
        if self.x + width + PADDING > WIDTH:
            self.x, self.y, self.row = 0, self.y + self.row + PADDING, 0
        position = (self.x, self.y)
        self.image.paste(tile, position)
        self.x += width + PADDING
        self.row = max(self.row, height)
        return position

    def cropped(self):
        return self.image.crop((0, 0, WIDTH, self.y + self.row + PADDING))


def disc():
    scale = 8
    size = CORNER_RADIUS * 2
    big = Image.new("L", (size * scale, size * scale))
    ImageDraw.Draw(big).ellipse((0, 0, size * scale - 1, size * scale - 1), fill=255)
    return big.resize((size, size), Image.LANCZOS)


def glow():
    size = GLOW_RADIUS * 2
    tile = Image.new("L", (size, size))
    for y in range(size):
        for x in range(size):
            distance = math.hypot(x + 0.5 - GLOW_RADIUS, y + 0.5 - GLOW_RADIUS) / GLOW_RADIUS
            tile.putpixel((x, y), round(255 * max(0.0, 1 - distance * distance) ** 2.2))
    return tile


def main():
    font_file = sys.argv[1]
    atlas = Atlas()
    shapes = [atlas.add(Image.new("L", (8, 8), 255)), atlas.add(disc()), atlas.add(glow())]
    fonts = bytearray()
    for size, axes in STYLES.values():
        font = ImageFont.truetype(font_file, size * OVERSAMPLING)
        font.set_variation_by_axes(axes)
        ascent, descent = font.getmetrics()
        fonts += struct.pack(">ffi", ascent / OVERSAMPLING, (ascent + descent) / OVERSAMPLING, len(CHARACTERS))
        for character in CHARACTERS:
            left, top, right, bottom = font.getbbox(character)
            tile = Image.new("L", (max(1, right - left), max(1, bottom - top)))
            ImageDraw.Draw(tile).text((-left, -top), character, font=font, fill=255)
            x, y = atlas.add(tile)
            fonts += struct.pack(">iiiiifff", ord(character), x, y, *tile.size,
                                 left / OVERSAMPLING, top / OVERSAMPLING, font.getlength(character) / OVERSAMPLING)
    image = atlas.cropped()
    data = struct.pack(">iii", *image.size, OVERSAMPLING)
    data += b"".join(struct.pack(">ii", *shape) for shape in shapes)
    data += struct.pack(">i", len(STYLES)) + bytes(fonts) + image.tobytes()
    (OUTPUT / "atlas.gz").write_bytes(gzip.compress(data, 9, mtime=0))
    for shader in sorted((ROOT / "tools/shaders").glob("*.frag")):
        subprocess.run(["glslc", "-O", "-o", OUTPUT / "shaders" / f"{shader.stem}.spv", shader], check=True)
    print(f"atlas {image.size}, {(OUTPUT / 'atlas.gz').stat().st_size} bytes")
    if len(sys.argv) > 2:
        image.save(sys.argv[2])


main()
