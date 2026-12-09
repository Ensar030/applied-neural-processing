"""M5 textures: Neural Cortex block (3 variants + pulse animation) and Synapse Bus front (2 variants).
Hand-authored 16x16 character maps in AE2 1.21 style. Writes drafts to art/review/m5_tex/ and the contact
sheet art/review/m5_texturen.png (AE2 originals are only read for the comparison, never copied into assets).

Run: python art/m5_textures.py [--export <variant_cortex> <variant_bus>]
"""
import sys
import zipfile
from io import BytesIO
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'art' / 'review'
DRAFTS = OUT / 'm5_tex'
AE2_JAR = ROOT / 'libs' / 'appliedenergistics2-19.2.20.jar'

PAL = {
    '.': None,
    # AE2 machine casing
    'W': '#f2f2f2', 'w': '#e8e8ea', 'o': '#413f54', 'O': '#4d4d67', 'L': '#878fa5', 'M': '#696d88', 'K': '#404040',
    'k': '#2e2d3d',
    # neural violet ramp (dark -> glow), same as the processor textures
    '1': '#2b1c4d', '2': '#46307f', '3': '#6c4bbd', '4': '#9a74ec', '5': '#c9adff', '6': '#efe4ff',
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


# ---- Neural Cortex -------------------------------------------------------------------------------
# AE2 machine casing (like interface / crafting accelerator): light rim, dark inset line, side notches.
def casing(inner):
    assert len(inner) == 10 and all(len(r) == 10 for r in inner)
    top = ["WWWWWwWwWwwwwWWW",
           "WoooOLOOOOLOoooW",
           "WoWWWMWWwwMwWWoW"]
    bot = ["WoWWwMwWWwMwWWoW",
           "WoooOLOOOoLooooW",
           "WWWwwLwWwWLWWWWW"]
    mid = []
    for i, r in enumerate(inner):
        y = i + 3
        if y in (5, 10):     # AE2 side notches
            mid.append("LLM" + r + "MLL")
        else:
            left = "Wo" if i % 3 else "wO"
            right = "oW" if i % 2 else "Ow"
            mid.append(left + "W" + r + "W" + right)
    return top + mid + bot


CORTEX = {
    # A: neural net, four nodes wired to a bright core on a dark violet panel
    'A': ["2222222222",
          "2411111142",
          "2131111312",
          "2113113112",
          "2111661112",
          "2111661112",
          "2113113112",
          "2131111312",
          "2411111142",
          "2222222222"],
    # B: glowing core in concentric rings (closest to the AE2 accelerator layout, in neural violet)
    'B': ["2222222222",
          "2333333332",
          "2344444432",
          "2345555432",
          "2345665432",
          "2345665432",
          "2345555432",
          "2344444432",
          "2333333332",
          "2222222222"],
    # C: synapse hub, dark slate panel (like the controller) with violet traces leaving on all four sides
    'C': ["MMMM33MMMM",
          "Mkkk33kkkM",
          "Mkkk44kkkM",
          "Mkk4554kkM",
          "3345665433",
          "3345665433",
          "Mkk4554kkM",
          "Mkkk44kkkM",
          "Mkkk33kkkM",
          "MMMM33MMMM"],
}

# pulse: brightness offset per frame, applied to the violet ramp (digits) of the inner panel
PULSE = [0, 0, 1, 1, 0, -1, -1, 0]


def shift(rows, d, keep_dark_bg=True):
    out = []
    for r in rows:
        s = ''
        for ch in r:
            if ch.isdigit() and not (keep_dark_bg and ch in '12'):
                s += str(max(3, min(6, int(ch) + d)))
            else:
                s += ch
        out.append(s)
    return out


def cortex_frames(v):
    return [img(casing(shift(CORTEX[v], d))) for d in PULSE]


# ---- Synapse Bus front ---------------------------------------------------------------------------
# Same layout as an AE2 bus front: 10x10 plate at 3..12 with a dark outline, the model shows 4..12.
def bus(inner):
    assert len(inner) == 6 and all(len(r) == 6 for r in inner)
    rows = ["." * 16] * 3
    rows.append("...KKKKKKKKKK...")
    rows.append("...KWWWwWwWWK...")
    for i, r in enumerate(inner):
        rows.append("...KW" + r + ("W" if i % 2 else "w") + "K...")
    rows.append("...KwwWWwWWWK...")
    rows.append("...KKKKKKKKKK...")
    rows += ["." * 16] * 3
    return rows


BUS = {
    # A: bright violet plate with a light core (reads like the AE2 import/export bus, violet instead of blue)
    'A': ["344443",
          "456654",
          "465564",
          "465564",
          "456654",
          "344443"],
    # B: dark synapse with a glowing dot
    'B': ["222222",
          "213312",
          "235532",
          "235532",
          "213312",
          "222222"],
}


# ---- AE2 references (read only) ------------------------------------------------------------------
def ae2(path):
    with zipfile.ZipFile(AE2_JAR) as z:
        im = Image.open(BytesIO(z.read('assets/ae2/textures/' + path + '.png'))).convert('RGBA')
    return im.crop((0, 0, 16, 16))


# ---- previews ------------------------------------------------------------------------------------
def iso_cube(tex, s=6):
    """simple isometric block: top + two sides, shaded like Minecraft's item/block lighting"""
    t = tex.resize((16 * s, 16 * s), Image.NEAREST)
    n = 16 * s
    W, H = 2 * n, 2 * n
    out = Image.new('RGBA', (W, H), (0, 0, 0, 0))

    def shade(im, f):
        px = im.copy()
        r, g, b, a = px.split()
        r, g, b = (c.point(lambda v: int(v * f)) for c in (r, g, b))
        return Image.merge('RGBA', (r, g, b, a))

    # top: rhombus
    top = t.rotate(-45, expand=True, resample=Image.NEAREST)
    top = top.resize((W, top.height // 2), Image.NEAREST)
    out.alpha_composite(top, (0, 0))
    h2 = top.height // 2
    # left face: shear down
    left = shade(t, 0.8).transform((n, n + n // 2), Image.AFFINE, (1, 0, 0, -0.5, 1, 0), Image.NEAREST)
    out.alpha_composite(left, (0, h2))
    right = shade(t, 0.62).transform((n, n + n // 2), Image.AFFINE, (1, 0, 0, 0.5, 1, -n // 2), Image.NEAREST)
    out.alpha_composite(right, (n, h2))
    return out


def label(d, x, y, s, font, c=(230, 230, 230, 255)):
    d.text((x, y), s, fill=c, font=font)


def tile(tex, s, bg=(139, 139, 139, 255)):
    b = Image.new('RGBA', (16 * s, 16 * s), bg)
    b.alpha_composite(tex.resize((16 * s, 16 * s), Image.NEAREST))
    return b


def sheet():
    try:
        font = ImageFont.truetype('arial.ttf', 15)
        big = ImageFont.truetype('arialbd.ttf', 20)
    except OSError:
        font = big = ImageFont.load_default()
    S = 10
    cell = 16 * S
    pad = 22
    W = 1500
    H = 1650
    sh = Image.new('RGBA', (W, H), (40, 40, 46, 255))
    d = ImageDraw.Draw(sh)

    y = pad
    label(d, pad, y, 'Neural Cortex (Block, alle Seiten gleich) - Entwuerfe A / B / C', big)
    y += 34
    x = pad
    for v in 'ABC':
        f0 = cortex_frames(v)[0]
        sh.alpha_composite(tile(f0, S), (x, y + 20))
        label(d, x, y, 'Entwurf ' + v, font)
        x += cell + pad
    x += 20
    for name, path in (('AE2 Interface', 'block/interface'), ('AE2 Crafting Accelerator', 'block/crafting/accelerator'),
                       ('AE2 Controller', 'block/controller')):
        sh.alpha_composite(tile(ae2(path), S), (x, y + 20))
        label(d, x, y, name, font, (190, 190, 200, 255))
        x += cell + pad
    y += cell + 20 + pad

    # pulse strips
    label(d, pad, y, 'Puls-Animation (8 Bilder, je 4 Ticks): die violetten Teile werden heller und wieder dunkler', font)
    y += 22
    for v in 'ABC':
        frames = cortex_frames(v)
        label(d, pad, y + 30, v, big)
        for i, f in enumerate(frames):
            sh.alpha_composite(tile(f, 5), (pad + 30 + i * (80 + 8), y))
        y += 80 + 10
    y += pad

    # in-world look: iso cubes on grass-ish background, next to AE2 blocks
    label(d, pad, y, 'Als Block (vereinfachte 3D-Ansicht), daneben AE2-Bloecke', font)
    y += 24
    bgbox = Image.new('RGBA', (W - 2 * pad, 230), (106, 152, 74, 255))
    bx = 20
    for tex, name in [(cortex_frames('A')[0], 'A'), (cortex_frames('B')[0], 'B'), (cortex_frames('C')[0], 'C'),
                      (ae2('block/interface'), 'AE2 Interface'), (ae2('block/crafting/accelerator'), 'AE2 Accelerator'),
                      (ae2('block/controller'), 'AE2 Controller')]:
        cube = iso_cube(tex, 6)
        bgbox.alpha_composite(cube, (bx, 8))
        ImageDraw.Draw(bgbox).text((bx + 60, 205), name, fill=(255, 255, 255, 255), font=font)
        bx += cube.width + 30
    sh.alpha_composite(bgbox, (pad, y))
    y += 230 + pad

    # 1:1 / 2:1
    label(d, pad, y, 'Originalgroesse 1x / 2x / 3x (Inventar-Grau und dunkel)', font)
    y += 22
    x = pad
    for v in 'ABC':
        f0 = cortex_frames(v)[0]
        for sc, bg in ((1, (139, 139, 139, 255)), (2, (139, 139, 139, 255)), (3, (30, 30, 36, 255))):
            sh.alpha_composite(tile(f0, sc, bg), (x, y))
            x += 16 * sc + 8
        x += 30
    y += 48 + pad + 10

    # bus
    label(d, pad, y, 'Synapse Bus (Front, Seiten bleiben die AE2-Bus-Seiten) - Entwuerfe A / B', big)
    y += 34
    x = pad
    for v in 'AB':
        t = img(bus(BUS[v]))
        sh.alpha_composite(tile(t, S), (x, y + 20))
        label(d, x, y, 'Entwurf ' + v, font)
        x += cell + pad
    x += 20
    for name, path in (('AE2 Import Bus', 'part/import_bus'), ('AE2 Export Bus', 'part/export_bus'),
                       ('AE2 Bus-Seiten', 'part/import_bus_sides')):
        sh.alpha_composite(tile(ae2(path), S), (x, y + 20))
        label(d, x, y, name, font, (190, 190, 200, 255))
        x += cell + pad
    y += cell + 20 + pad

    # bus at real size next to the AE2 ones (what the model shows: 4..12)
    label(d, pad, y, 'Sichtbare Front im Modell (Ausschnitt 4..12), 1x / 2x / 4x, neben Import/Export Bus', font)
    y += 22
    x = pad
    for t in [img(bus(BUS['A'])), img(bus(BUS['B'])), ae2('part/import_bus'), ae2('part/export_bus')]:
        c = t.crop((4, 4, 12, 12))
        for sc in (1, 2, 4):
            b = Image.new('RGBA', (8 * sc + 8, 8 * sc + 8), (139, 139, 139, 255))
            b.alpha_composite(c.resize((8 * sc, 8 * sc), Image.NEAREST), (4, 4))
            sh.alpha_composite(b, (x, y))
            x += 8 * sc + 16
        x += 26
    y += 50

    sh = sh.crop((0, 0, W, y + pad))
    sh.save(OUT / 'm5_texturen.png')
    print('sheet', sh.size)


def drafts():
    DRAFTS.mkdir(parents=True, exist_ok=True)
    for v in CORTEX:
        frames = cortex_frames(v)
        strip = Image.new('RGBA', (16, 16 * len(frames)))
        for i, f in enumerate(frames):
            strip.paste(f, (0, 16 * i))
        strip.save(DRAFTS / f'neural_cortex_{v}.png')
    for v in BUS:
        img(bus(BUS[v])).save(DRAFTS / f'synapse_bus_{v}.png')


MCMETA = '{\n  "animation": { "frametime": 4, "interpolate": true }\n}\n'


def export(cv, bv):
    """write the approved variants into the mod assets"""
    tex = ROOT / 'src' / 'main' / 'resources' / 'assets' / 'aenpu' / 'textures'
    (tex / 'block').mkdir(parents=True, exist_ok=True)
    (tex / 'part').mkdir(parents=True, exist_ok=True)
    frames = cortex_frames(cv)
    strip = Image.new('RGBA', (16, 16 * len(frames)))
    for i, f in enumerate(frames):
        strip.paste(f, (0, 16 * i))
    strip.save(tex / 'block' / 'neural_cortex.png')
    (tex / 'block' / 'neural_cortex.png.mcmeta').write_text(MCMETA)
    img(bus(BUS[bv])).save(tex / 'part' / 'synapse_bus.png')
    print('exported', cv, bv)


if __name__ == '__main__':
    if len(sys.argv) == 4 and sys.argv[1] == '--export':
        export(sys.argv[2], sys.argv[3])
    else:
        drafts()
        sheet()
