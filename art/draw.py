"""Pixel-art source for aenpu textures. Every texture is hand-authored here as a 16x16 character map.
Run: python art/draw.py <out_dir>  -> writes PNGs (+ animation strips)."""
import sys, os
from PIL import Image

PAL = {
    '.': None,
    # dark chip body (AE2 processor family)
    'a': '#0d0d14', 'c': '#191b26', 'd': '#222433', 'g': '#2c3142', 'f': '#35424f', 'k': '#444d57', 'l': '#58666b',
    # red contacts
    'r': '#aa212b', 'e': '#d83c3a',
    # neural violet ramp (dark -> glow)
    '1': '#2b1c4d', '2': '#46307f', '3': '#6c4bbd', '4': '#9a74ec', '5': '#c9adff', '6': '#efe4ff',
    # light metal / paper (presses, patterns)
    'A': '#4d4d67', 'B': '#413f54', 'C': '#adb0c4', 'D': '#cbccd4', 'E': '#dedfe3', 'F': '#f2f2f2', 'G': '#9a9fb4', 'H': '#878fa5', 'I': '#696d88',
    # fluix accent
    'p': '#d878da', 'q': '#915dcd',
    'W': '#ffffff', 'x': '#7fe8ff',
}

def img(rows):
    assert len(rows) == 16, len(rows)
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row, len(row))
        for x, ch in enumerate(row):
            c = PAL[ch]
            if c:
                im.putpixel((x, y), tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,))
    return im

NEURAL_PROCESSOR = [
    "................",
    ".......a........",
    "......acaa......",
    "....aacgdca.....",
    "...acdgedgdaa...",
    ".aacdrdgdrgdgaa.",
    "acdgedgdgdegdfka",
    "accdgdrrrggdfkca",
    ".a3ccdgggggfcaa.",
    "..4a3cdgggfcc4..",
    "....4accdcc4a6..",
    "......3aca6.....",
    "......4.5.......",
    "........6.......",
    "................",
    "................",
]

PRINTED_NEURAL_CIRCUIT = [
    "................",
    ".......2........",
    "......252.......",
    ".....255422.....",
    "...224565542....",
    "..245556565422..",
    ".24565556556542.",
    ".234556665565542",
    "..23345555554432",
    "...423455544332.",
    "...5.433444324..",
    ".....5243434.5..",
    ".......52325....",
    ".........4......",
    "................",
    "................",
]

NEURAL_PRESS = [
    "................",
    "...AAAAAAAAAA...",
    "..AFFFFFFFFFEB..",
    "..AFEEEEEEEEDB..",
    "..AFEDDBBDDEDB..",
    "..AEDDBEEBDEDB..",
    "..AEDBEDDEBDDB..",
    "..AEBEDDDDEBDB..",
    "..AEBBBBBBBBDB..",
    "..AEEEEEEEEEDB..",
    "..ADDDDDDDDDCB..",
    "..ADCCCCCCCCHB..",
    "..AHHHHHHHHHIB..",
    "..BIIIIIIIIIIB..",
    "...BBBBBBBBBB...",
    "................",
]

NEURAL_CRYSTAL = [
    "................",
    "........1.......",
    ".......141......",
    ".......1541.....",
    "......15431.....",
    "..1...14p31..1..",
    ".151..15432.141.",
    ".1451.1443214531",
    "..14311p43214p31",
    "..143214432143 1",
    "...14321432143..",
    "....1432p321431.",
    "....143322132 1.",
    ".....122222221..",
    "......1111111...",
    "................",
]

def fix(rows):
    return [r.replace(' ', '1') for r in rows]

def sparkle_frames(base_rows, spots):
    """Charged variant: base brightened + one moving sparkle per frame."""
    frames = []
    for (sx, sy) in spots:
        up = str.maketrans({'2': '3', '3': '4', '4': '5', '5': '6'})
        rows = [list(r.translate(up)) for r in base_rows]
        for dx, dy, ch in ((0, 0, 'W'), (1, 0, '6'), (-1, 0, '6'), (0, 1, '6'), (0, -1, '6')):
            x, y = sx + dx, sy + dy
            if 0 <= x < 16 and 0 <= y < 16 and rows[y][x] not in '.1':
                rows[y][x] = ch
        frames.append([''.join(r) for r in rows])
    return frames

def strip(frames):
    out = Image.new('RGBA', (16, 16 * len(frames)), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        out.paste(img(f), (0, 16 * i))
    return out

def build():
    crystal = fix(NEURAL_CRYSTAL)
    charged = sparkle_frames(crystal, [(8, 3), (14, 7), (5, 9), (2, 8), (11, 11), (8, 6), (6, 12), (13, 9)])
    return {
        'neural_processor': img(NEURAL_PROCESSOR),
        'printed_neural_circuit': img(PRINTED_NEURAL_CIRCUIT),
        'neural_processor_press': img(NEURAL_PRESS),
        'neural_crystal': img(crystal),
        'charged_neural_crystal': strip(charged),
    }




# ---- patterns: lozenge sheet (1 px thick), violet inlay left, node-graph glyph right ----------
def _poly(pts):
    from PIL import ImageDraw
    m = Image.new('L', (16, 16), 0)
    ImageDraw.Draw(m).polygon(pts, fill=1)
    return {(x, y) for y in range(16) for x in range(16) if m.getpixel((x, y))}

def pattern(variant, glyph):
    """variant 'light' = AE2 paper look, 'dark' = processor-dark sheet. glyph: node graph or blank."""
    face = _poly([(1, 7), (8, 2), (15, 7), (8, 12)])
    if variant == 'light':
        base, lit, shade, side, out1, out2 = 'D', 'E', 'C', 'H', 'A', 'B'
    else:
        base, lit, shade, side, out1, out2 = 'd', 'g', 'c', '1', 'a', 'a'
    g = [['.'] * 16 for _ in range(16)]
    for x, y in face:
        g[y][x] = base
    # light from top-left: upper-left edge lit, lower-right shaded
    for x, y in face:
        if (x - 1, y) not in face or (x, y - 1) not in face:
            g[y][x] = lit
        if (x + 1, y) not in face or (x, y + 1) not in face:
            g[y][x] = shade
    bottom = {}
    for x, y in face:
        bottom[x] = max(bottom.get(x, -1), y)
    for x, by in bottom.items():
        g[by + 1][x] = side
    occ = {(x, y) for y in range(16) for x in range(16) if g[y][x] != '.'}
    for y in range(16):
        for x in range(16):
            if g[y][x] == '.' and any((x + dx, y + dy) in occ for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                g[y][x] = out1 if y <= 7 else out2
    # violet crystal inlay (left)
    inlay = {(4, 6): '4', (5, 6): '5', (3, 7): '3', (4, 7): '6', (5, 7): '4', (6, 7): '3', (4, 8): '3', (5, 8): '2'}
    for (x, y), c in inlay.items():
        g[y][x] = c if glyph else {'6': '4', '5': '3', '4': '3', '3': '2', '2': '2'}[c]
    if glyph:
        # three nodes (glow) linked by violet traces: top (10,5), bottom-left (8,8), bottom-right (12,8)
        for (x, y) in ((9, 6), (11, 6), (8, 7), (12, 7), (9, 8), (10, 8), (11, 8)):
            g[y][x] = '3'
        for (x, y) in ((10, 5), (8, 8), (12, 8)):
            g[y][x] = '6'
        for (x, y) in ((10, 4),):
            g[y][x] = '4'
    return img([''.join(r) for r in g])

def build_patterns():
    return {
        'neural_pattern__light': pattern('light', True),
        'blank_neural_pattern__light': pattern('light', False),
        'neural_pattern__dark': pattern('dark', True),
        'blank_neural_pattern__dark': pattern('dark', False),
    }


# Final assets. Neural patterns use the approved dark variant (2026-12-08).
FINAL = {
    'neural_crystal': 'neural_crystal',
    'charged_neural_crystal': 'charged_neural_crystal',
    'neural_processor_press': 'neural_processor_press',
    'printed_neural_circuit': 'printed_neural_circuit',
    'neural_processor': 'neural_processor',
    'neural_pattern__dark': 'neural_pattern',
    'blank_neural_pattern__dark': 'blank_neural_pattern',
}
CHARGED_MCMETA = '{\n  "animation": { "frametime": 3, "interpolate": false }\n}\n'

def all_images():
    out = build()
    out.update(build_patterns())
    return out

if __name__ == '__main__':
    images = all_images()
    if sys.argv[1] == '--export':
        target = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'aenpu', 'textures', 'item')
        os.makedirs(target, exist_ok=True)
        for src, dst in FINAL.items():
            images[src].save(os.path.join(target, dst + '.png'))
        with open(os.path.join(target, 'charged_neural_crystal.png.mcmeta'), 'w', encoding='utf-8') as f:
            f.write(CHARGED_MCMETA)
    else:
        os.makedirs(sys.argv[1], exist_ok=True)
        for name, im in images.items():
            im.save(os.path.join(sys.argv[1], name + '.png'))
