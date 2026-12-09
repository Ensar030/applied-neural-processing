"""Neural Planning Terminal face: three 1-bit light layers (bright/medium/dark) like every AE2 terminal,
tinted by the cable colour in game. Glyph: AE2 terminal layout; left a 3x3 recipe tree, right the pattern rows it produces.

    python art/terminal_sheet.py            -> art/review/m4_terminal_textur.png (contact sheet, not in assets)
    python art/terminal_sheet.py --export   -> writes assets/aenpu/textures/part/neural_planning_terminal_*.png
"""
import io
import sys
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
AE2 = ROOT / 'libs/appliedenergistics2-19.2.20.jar'
OUT = ROOT / 'art/review/m4_terminal_textur.png'
ASSETS = ROOT / 'src/main/resources/assets/aenpu/textures/part'
LIGHT = (242, 242, 242, 255)  # same light value as AE2's layers; the colour comes from the tint

# '#' = lit pixel. Layers never overlap (they are coplanar in the model).
BRIGHT = [  # rows top/bottom, left: 3x3 recipe tree, right: the patterns it makes
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....######.....",
    "................",
    "......#..##.....",
    ".....###........",
    ".....#.#.##.....",
    "................",
    ".....######.....",
    "................",
    "................",
    "................",
    "................",
]
MEDIUM = [  # outer screen frame, shared look with all AE2 terminals
    "................",
    "................",
    "................",
    "...##########...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...#........#...",
    "...##########...",
    "................",
    "................",
    "................",
]
# screen background: everything inside the medium frame that the glyph leaves unlit (like AE2's terminals)
DARK = ["".join('#' if 4 <= x <= 11 and 4 <= y <= 11 and BRIGHT[y][x] != '#' else '.' for x in range(16))
        for y in range(16)]

# AE2 AEColor.TRANSPARENT (fluix cable): dark / medium / white variant
TINT = {'dark': (0x1B, 0x23, 0x44), 'medium': (0x89, 0x5C, 0xA8), 'bright': (0xD7, 0xBB, 0xEC)}
TINT_PURPLE = {'dark': (0x5A, 0x1F, 0x8C), 'medium': (0x8E, 0x3C, 0xD8), 'bright': (0xD6, 0xA5, 0xFF)}


def layer(rows):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, r in enumerate(rows):
        assert len(r) == 16, (y, r)
        for x, ch in enumerate(r):
            if ch == '#':
                im.putpixel((x, y), LIGHT)
    return im


def check_disjoint():
    for y in range(16):
        for x in range(16):
            lit = sum(rows[y][x] == '#' for rows in (BRIGHT, MEDIUM, DARK))
            assert lit <= 1, f'layers overlap at {x},{y}'


def ae2(path):
    with zipfile.ZipFile(AE2) as z:
        return Image.open(io.BytesIO(z.read(path))).convert('RGBA')


def tinted(im, rgb):
    out = Image.new('RGBA', im.size, (0, 0, 0, 0))
    px, po = im.load(), out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if a:
                po[x, y] = (r * rgb[0] // 255, g * rgb[1] // 255, b * rgb[2] // 255, a)
    return out


def face(layers, tint):
    """Terminal front as the game shows it: monitor front + tinted light layers."""
    base = ae2('assets/ae2/textures/part/monitor_front.png').copy()
    for name in ('dark', 'medium', 'bright'):
        base.alpha_composite(tinted(layers[name], tint[name]))
    return base


def main():
    check_disjoint()
    ours = {'bright': layer(BRIGHT), 'medium': layer(MEDIUM), 'dark': layer(DARK)}
    if '--export' in sys.argv:
        ASSETS.mkdir(parents=True, exist_ok=True)
        for k, im in ours.items():
            im.save(ASSETS / f'neural_planning_terminal_{k}.png')
        print('exported to', ASSETS)
        return
    refs = [('Terminal', 'terminal'), ('Crafting T.', 'crafting_terminal'),
            ('Pattern Enc. T.', 'pattern_encoding_terminal'), ('Pattern Access T.', 'pattern_access_terminal')]
    cols = [(n, {k: ae2(f'assets/ae2/textures/part/{p}_{k}.png') for k in ('bright', 'medium', 'dark')})
            for n, p in refs]
    cols.append(('Neural Planning T. (neu)', ours))
    S = 8  # 16px -> 128px
    cw, pad = 16 * S + 24, 16
    W = pad + len(cols) * cw
    H = 40 + 2 * (16 * S + 30) + 16 * 4 + 60
    sheet = Image.new('RGBA', (W, H), (0x26, 0x25, 0x32, 255))
    d = ImageDraw.Draw(sheet)
    d.text((pad, 10), 'Neural Planning Terminal - Front (oben: Fluix-Kabel, unten: lila Kabel) neben AE2', fill=(222, 223, 227))
    for i, (name, lay) in enumerate(cols):
        x = pad + i * cw
        hl = i == len(cols) - 1
        d.text((x, 28), name, fill=(201, 173, 255) if hl else (180, 183, 201))
        for j, tint in enumerate((TINT, TINT_PURPLE)):
            y = 42 + j * (16 * S + 30)
            sheet.alpha_composite(face(lay, tint).resize((16 * S, 16 * S), Image.NEAREST), (x, y))
            if hl:
                d.rectangle([x - 3, y - 3, x + 16 * S + 2, y + 16 * S + 2], outline=(201, 173, 255))
        # the three raw layers small, as AE2 ships them
        ly = 42 + 2 * (16 * S + 30)
        for k, nm in enumerate(('bright', 'medium', 'dark')):
            bg = Image.new('RGBA', (16 * 2, 16 * 2), (0x13, 0x12, 0x1a, 255))
            bg.alpha_composite(lay[nm].resize((32, 32), Image.NEAREST))
            sheet.alpha_composite(bg, (x + k * 38, ly))
            d.text((x + k * 38, ly + 34), nm, fill=(135, 143, 165))
        # in-game size (1x and 2x)
        f = face(lay, TINT)
        sheet.alpha_composite(f, (x, ly + 52))
        sheet.alpha_composite(f.resize((32, 32), Image.NEAREST), (x + 24, ly + 52))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(OUT)
    print('wrote', OUT)


if __name__ == '__main__':
    main()
