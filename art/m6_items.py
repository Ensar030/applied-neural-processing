"""M6 rework of four item textures (user 2026-12-09: colours good, shapes must follow AE2 closer).
Own pixels, drawn from an isometric slab model like AE2's processors / patterns; AE2 PNGs are only shown on the
review sheet, never written to assets."""
import sys
from PIL import Image, ImageDraw

def hx(s):
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)

# palette of the existing aenpu textures
K0, K1, K2, K3, K4, K5, K6 = map(hx, ['0d0d14', '191b26', '222433', '2c3142', '35424f', '444d57', '58666b'])
R1, R2 = hx('aa212b'), hx('d83c3a')
V0, V1, V2, V3, V4, V5 = map(hx, ['2b1c4d', '46307f', '6c4bbd', '9a74ec', 'c9adff', 'efe4ff'])
CLEAR = (0, 0, 0, 0)


def slab(ox, oy, a, b, t, su=0.8, sv=0.6):
    """slab seen from above-front: top face u in [0,a), v in [0,b); u runs right-down (1, su), v left-down
    (-1, sv) from the top corner (ox, oy); t pixels thick.
    Returns per pixel ('top', u, v) / ('left', u, h) / ('right', v, h)."""
    out = {}
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - ox, y + 0.5 - oy
            for h in range(0, t + 1):
                u = ((dy - h) + sv * dx) / (su + sv)
                v = u - dx
                if 0 <= u < a and 0 <= v < b:
                    if h == 0:
                        out[(x, y)] = ('top', u, v)
                    else:
                        # which visible side: the front-left face (v = b) or the front-right face (u = a)
                        out[(x, y)] = ('left', u, h) if (b - v) <= (a - u) else ('right', v, h)
                    break
    return out


def outline(img, col):
    px = img.load()
    edge = []
    for y in range(16):
        for x in range(16):
            if px[x, y][3] == 0:
                continue
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if not (0 <= nx < 16 and 0 <= ny < 16) or px[nx, ny][3] == 0:
                    edge.append((x, y))
                    break
    return edge


# ---- Neural Processor: dark chip with red neuron dots, violet legs (like gold logic / cyan engineering) -----
def processor():
    img = Image.new('RGBA', (16, 16), CLEAR)
    px = img.load()
    a, b = 5.2, 7.4
    m = slab(9.5, 2.0, a, b, 1, 0.72, 0.62)
    for (x, y), (f, p, q) in m.items():
        if f == 'top':
            u, v = p, q
            c = K2 if u + v < 6 else K3
            if a - u < 1.0 or b - v < 1.0:
                c = K6 if (int(u) + int(v)) % 2 else K5  # lit front rim, like AE2's chips
            elif a - u < 2.0 or b - v < 2.0:
                c = K4
            px[x, y] = c
        elif f == 'left':
            px[x, y] = V2
        else:
            px[x, y] = V3
    # legs: drips under both front faces, every other column, some longer
    feet = {}
    for (x, y), (f, p, q) in m.items():
        if f != 'top' and y < 15 and px[x, y + 1][3] == 0 and x % 2 == 1:
            feet[(x, y + 1)] = V3 if f == 'right' else V2
            if x % 4 == 1 and y + 2 < 16:
                feet[(x, y + 2)] = V4 if f == 'right' else V3
    for k, c in feet.items():
        px[k] = c
    for e in outline(img, K0):
        if m.get(e, ('',))[0] == 'top':
            px[e] = K0
    # neuron dots (red, as AE2's processor lights) joined by dark traces
    for (x, y) in [(9, 3), (7, 4), (11, 4), (5, 5), (9, 5), (13, 5), (7, 6), (11, 6)]:
        if m.get((x, y), ('',))[0] == 'top':
            px[x, y] = R2
    for (x, y) in [(10, 4), (8, 5), (10, 6)]:
        if m.get((x, y), ('',))[0] == 'top':
            px[x, y] = R1
    return img


# ---- Printed Neural Circuit: bright violet plate, same slab, legs ----------------------------------------
def printed():
    img = Image.new('RGBA', (16, 16), CLEAR)
    px = img.load()
    a, b = 5.2, 7.4
    m = slab(9.5, 3.0, a, b, 1, 0.72, 0.62)
    for (x, y), (f, p, q) in m.items():
        if f == 'top':
            u, v = p, q
            c = V3 if (int(u * 2) + int(v)) % 5 == 0 else V4
            if a - u < 1.0 or b - v < 1.0:
                c = V5
            px[x, y] = c
        elif f == 'left':
            px[x, y] = V2
        else:
            px[x, y] = V3
    feet = {}
    for (x, y), (f, p, q) in m.items():
        if f != 'top' and y < 15 and px[x, y + 1][3] == 0 and x % 2 == 0:
            feet[(x, y + 1)] = V2 if f == 'left' else V4
            if x % 4 == 2 and y + 2 < 16:
                feet[(x, y + 2)] = V5 if f == 'right' else V3
    for k, c in feet.items():
        px[k] = c
    for e in outline(img, V1):
        if m.get(e, ('',))[0] == 'top':
            px[e] = V1
    return img


# ---- Patterns: AE2 pattern slab (thick, glass window at the front-left), dark body, violet glass ----------
def pattern(encoded):
    img = Image.new('RGBA', (16, 16), CLEAR)
    px = img.load()
    m = slab(7.5, 2.0, 8.0, 7.2, 2, 0.75, 0.57)
    for (x, y), (f, p, q) in m.items():
        if f == 'top':
            u, v = p, q
            c = K3 if (int(u) + 2 * int(v)) % 5 else K4
            if u < 1.1 or v < 1.1:
                c = K5
            # glass window in the front-left quarter
            if 1.2 <= u < 5.6 and 3.9 <= v < 6.6:
                c = V3 if (u - v) % 3 < 1.4 else V2
                if u < 2.2 or v < 4.8:
                    c = V4  # lit glass edge
                if 1.8 <= u < 2.8 and 4.6 <= v < 5.6:
                    c = V5
            px[x, y] = c
        elif f == 'left':
            px[x, y] = K2 if q == 1 else K1
        else:
            px[x, y] = K1 if q == 1 else K0
    for e in outline(img, K0):
        px[e] = K0 if m.get(e, ('',))[0] != 'top' else K1
    if not encoded:
        # empty slots on the right, like AE2's blank pattern
        for (x, y) in [(11, 6), (12, 7), (10, 8), (12, 9)]:
            if m.get((x, y), ('',))[0] == 'top':
                px[x, y] = K1
    if encoded:
        # neuron mark on the right half, like AE2's purple processing mark
        for (x, y), c in {(11, 6): V4, (12, 7): V3, (10, 7): V3, (11, 8): V5, (12, 9): V3, (13, 8): V4, (10, 9): V2}.items():
            if m.get((x, y), ('',))[0] == 'top':
                px[x, y] = c
    return img


def build():
    return {'neural_processor': processor(), 'printed_neural_circuit': printed(),
            'blank_neural_pattern': pattern(False), 'neural_pattern': pattern(True)}


def sheet(out, ae2dir, cur):
    imgs = build()
    pairs = [('neural_processor', ['logic_processor', 'engineering_processor']),
             ('printed_neural_circuit', ['printed_logic_processor', 'printed_engineering_processor']),
             ('blank_neural_pattern', ['blank_pattern']), ('neural_pattern', ['processing_pattern', 'crafting_pattern'])]
    S = 8
    W = 16 * S + 24
    sh = Image.new('RGB', (W * 4 + 20, len(pairs) * (16 * S + 34) + 40), (139, 139, 139))
    d = ImageDraw.Draw(sh)
    d.text((12, 8), 'old (aenpu)', fill=(0, 0, 0)); d.text((12 + W, 8), 'NEW draft', fill=(0, 0, 0))
    d.text((12 + 2 * W, 8), 'AE2 reference', fill=(0, 0, 0))
    for i, (name, refs) in enumerate(pairs):
        y = 26 + i * (16 * S + 34)
        cols = [(Image.open(f'{cur}/{name}.png').convert('RGBA').crop((0, 0, 16, 16)), name),
                (imgs[name], name + ' (new)')] + [(Image.open(f'{ae2dir}/{r}.png').convert('RGBA'), r) for r in refs]
        for j, (im, lab) in enumerate(cols):
            x = 12 + j * W
            big = im.resize((16 * S, 16 * S), Image.NEAREST)
            sh.paste(big, (x, y + 14), big)
            d.text((x, y), lab[:22], fill=(0, 0, 0))
            if j == 1:  # 1:1 and 2x next to the new one
                pass
    # in-inventory size row
    y = sh.size[1] - 14
    sh.save(out)


if __name__ == '__main__':
    if sys.argv[1] == 'sheet':
        sheet(sys.argv[2], sys.argv[3], sys.argv[4])
    else:
        for n, im in build().items():
            im.save(f'{sys.argv[2]}/{n}.png')
