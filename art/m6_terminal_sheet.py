"""Neural Encoding Terminal face: three 1-bit light layers like every AE2 terminal (see terminal_sheet.py).
Three glyph proposals; the Planning Terminal's face for comparison.

    python art/m6_terminal_sheet.py              -> art/review/m6_terminal_textur.png
    python art/m6_terminal_sheet.py --export A   -> assets/aenpu/textures/part/neural_encoding_terminal_*.png
"""
import sys
from PIL import Image, ImageDraw
import terminal_sheet as ts

FRAME = ts.MEDIUM


def glyph(inner):
    """8x8 glyph (screen area x/y 4..11) -> 16 rows"""
    rows = ['.' * 16] * 16
    out = []
    for y in range(16):
        if 4 <= y <= 11:
            out.append('....' + inner[y - 4] + '....')
        else:
            out.append(rows[y])
    return out


def family(mid):
    """same build as the Planning Terminal: bars top and bottom, 3 rows of glyph between"""
    return glyph(["........", ".######.", "........", mid[0], mid[1], mid[2], "........", ".######."])


VARIANTS = {
    # A: tree on the left, one solid pattern on the right (Planning T. shows two separate pattern rows)
    'A': family(["..#..##.", ".###.##.", ".#.#.##."]),
    # B: three branches merge into one pattern
    'B': family([".#.#.#..", "..###...", "...#...."]),
    # C: neural node (diamond) in the middle
    'C': family(["...##...", "..####..", "...##..."]),
}


def layers(bright):
    dark = ["".join('#' if 4 <= x <= 11 and 4 <= y <= 11 and bright[y][x] != '#' else '.' for x in range(16))
            for y in range(16)]
    return {'bright': ts.layer(bright), 'medium': ts.layer(FRAME), 'dark': ts.layer(dark)}


def main():
    if '--export' in sys.argv:
        v = sys.argv[sys.argv.index('--export') + 1]
        for k, im in layers(VARIANTS[v]).items():
            im.save(ts.ASSETS / f'neural_encoding_terminal_{k}.png')
        print('exported', v)
        return
    cols = [('Pattern Enc. T. (AE2)', {k: ts.ae2(f'assets/ae2/textures/part/pattern_encoding_terminal_{k}.png')
                                        for k in ('bright', 'medium', 'dark')}),
            ('Neural Planning T.', layers(ts.BRIGHT))]
    cols += [(f'Encoding {v}', layers(b)) for v, b in VARIANTS.items()]
    S, pad = 8, 16
    cw = 16 * S + 24
    W, H = pad + len(cols) * cw, 42 + 2 * (16 * S + 30) + 90
    sheet = Image.new('RGBA', (W, H), (0x26, 0x25, 0x32, 255))
    d = ImageDraw.Draw(sheet)
    d.text((pad, 10), 'Neural Encoding Terminal - Front: 3 Vorschlaege (A/B/C) neben AE2 und unserem Planning Terminal',
           fill=(222, 223, 227))
    for i, (name, lay) in enumerate(cols):
        x = pad + i * cw
        hl = i >= 2
        d.text((x, 28), name, fill=(201, 173, 255) if hl else (180, 183, 201))
        for j, tint in enumerate((ts.TINT, ts.TINT_PURPLE)):
            y = 42 + j * (16 * S + 30)
            sheet.alpha_composite(ts.face(lay, tint).resize((16 * S, 16 * S), Image.NEAREST), (x, y))
            if hl:
                d.rectangle([x - 3, y - 3, x + 16 * S + 2, y + 16 * S + 2], outline=(201, 173, 255))
        ly = 42 + 2 * (16 * S + 30)
        f = ts.face(lay, ts.TINT)
        sheet.alpha_composite(f, (x, ly))
        sheet.alpha_composite(f.resize((32, 32), Image.NEAREST), (x + 24, ly))
        sheet.alpha_composite(f.resize((64, 64), Image.NEAREST), (x + 64, ly))
        d.text((x, ly + 70), 'Spielgroesse 1x / 2x / 4x', fill=(135, 143, 165))
    out = ts.ROOT / 'art/review/m6_terminal_textur.png'
    sheet.save(out)
    print('wrote', out)


if __name__ == '__main__':
    main()
