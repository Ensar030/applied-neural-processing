"""M7 mockup: how JEI shows what is inside an encoded Neural Pattern (R on the pattern).

    python art/m7_jei_mockup.py   -> art/review/m7_jei_neural_pattern.png

A: one JEI recipe per sub-step (JEI stacks several per page and pages through them)
B: one overview page per pattern: what goes in, what comes out, steps as a compact grid
C: no JEI page, AE2-style tooltip with Shift
Drawn at 1x GUI pixels, preview scale 3. Icons and font come from the game jars (preview only).
"""
from PIL import Image
import gui_mockup as gm
from gui_mockup import hx, fill, frame, ae, mc, own

gm.FONT = gm.Font()
F = gm.FONT

# JEI / vanilla recipe screen colours
BG, DARK, LIGHT, SLOT, TXT, GREY = map(hx, ['#c6c6c6', '#373737', '#ffffff', '#8b8b8b', '#404040', '#7f7f7f'])
TIP_BG, TIP_EDGE1, TIP_EDGE2 = hx('#100010'), hx('#5000ff'), hx('#28007f')

def _crop(p, box):
    import zipfile
    im = Image.open(zipfile.ZipFile(gm.AE2).open(f'assets/ae2/textures/{p}.png')).convert('RGBA')
    return im.crop(box).resize((16, 16), Image.NEAREST)


ICON = {
    'certus': ae('item/certus_quartz_crystal'), 'charged': ae('item/certus_quartz_crystal_charged'),
    'gold': mc('item/gold_ingot'), 'p_logic': ae('item/printed_logic_processor'),
    'silicon': ae('item/silicon'), 'p_silicon': ae('item/printed_silicon'),
    'redstone': mc('item/redstone'), 'logic': ae('item/logic_processor'),
    'sand': mc('block/sand'), 'glass': mc('block/glass'),
    'raw_iron': mc('item/raw_iron'), 'iron': mc('item/iron_ingot'),
    'furnace': mc('block/furnace_front'), 'inscriber': gm.jar_png(gm.AE2, 'assets/ae2/textures/block/inscriber.png') and None,
    'charger': None,
    'table': mc('block/crafting_table_front'), 'pattern': own('neural_pattern'),
}
# (inputs, output, machine, machine name)
STEPS = [
    ([('certus', 1)], ('charged', 1), 'charger', 'Charger'),
    ([('gold', 1)], ('p_logic', 1), 'inscriber', 'Inscriber'),
    ([('silicon', 1)], ('p_silicon', 1), 'inscriber', 'Inscriber'),
    ([('p_logic', 1), ('redstone', 1), ('p_silicon', 1)], ('logic', 2), 'inscriber', 'Inscriber'),
    ([('raw_iron', 1)], ('iron', 1), 'furnace', 'Smelting'),
    ([('sand', 1)], ('glass', 1), 'furnace', 'Smelting'),
]


def slot(im, x, y):
    fill(im, x, y, 18, 18, SLOT)
    fill(im, x, y, 17, 1, DARK); fill(im, x, y, 1, 17, DARK)
    fill(im, x + 1, y + 17, 17, 1, LIGHT); fill(im, x + 17, y + 1, 1, 17, LIGHT)


def item(im, x, y, key, n=1):
    im.alpha_composite(ICON[key], (x, y))
    if n > 1:
        s = str(n)
        F.draw(im, x + 17 - F.width(s), y + 9, s, LIGHT, shadow=True)


def arrow(im, x, y, c=GREY):
    fill(im, x, y + 3, 13, 2, c)
    for i in range(4):
        fill(im, x + 10 + i, y + i, 1, 8 - 2 * i, c)


def window(w, h, title, page):
    """JEI recipe screen: panel, category tab and page line"""
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    fill(im, 0, 0, w, h, BG)
    frame(im, 0, 0, w, h, DARK)
    fill(im, 1, 1, w - 2, 1, LIGHT); fill(im, 1, 1, 1, h - 2, LIGHT)
    # tab with the category icon
    fill(im, 6, 6, 24, 24, hx('#a0a0a0')); frame(im, 6, 6, 24, 24, DARK)
    im.alpha_composite(ICON['pattern'], (10, 10))
    F.draw(im, 36, 8, title, TXT)
    F.draw(im, 36, 19, page, GREY)
    F.draw(im, w - 22, 13, '< >', TXT)
    fill(im, 6, 34, w - 12, 1, GREY)
    return im


def step_entry(im, x, y, idx, step, total):
    ins, out, mach, name = step
    F.draw(im, x, y, f'Step {idx}/{total}  -  {name}', GREY)
    sx, sy = x, y + 11
    for i, (k, n) in enumerate(ins):
        slot(im, sx + i * 18, sy)
        item(im, sx + i * 18 + 1, sy + 1, k, n)
    ax = x + 3 * 18 + 6
    arrow(im, ax, sy + 5)
    ox = ax + 24
    slot(im, ox, sy)
    item(im, ox + 1, sy + 1, *out)
    mx = ox + 26
    slot(im, mx, sy)
    im.alpha_composite(ICON[mach], (mx + 1, sy + 1))


def variant_a():
    w, h = 178, 182
    im = window(w, h, 'Neural Pattern', 'Steps 1-4 of 6')
    for i, s in enumerate(STEPS[:4]):
        y = 40 + i * 35
        step_entry(im, 8, y, i + 1, s, len(STEPS))
        if i < 3:
            fill(im, 8, y + 33, w - 16, 1, hx('#b0b0b0'))
    return im


def variant_b():
    w, h = 178, 182
    im = window(w, h, 'Neural Pattern', '6 steps')
    F.draw(im, 8, 40, 'Needs', TXT)
    needs = [('certus', 1), ('gold', 1), ('silicon', 1), ('redstone', 1), ('raw_iron', 1), ('sand', 1)]
    for i, (k, n) in enumerate(needs):
        slot(im, 8 + i * 18, 50)
        item(im, 9 + i * 18, 51, k, n)
    F.draw(im, 8, 74, 'Makes', TXT)
    makes = [('logic', 2), ('iron', 1), ('glass', 1)]
    for i, (k, n) in enumerate(makes):
        slot(im, 8 + i * 18, 84)
        item(im, 9 + i * 18, 85, k, n)
    F.draw(im, 8, 108, 'Steps', TXT)
    for i, s in enumerate(STEPS):
        cx, cy = 8 + (i % 4) * 41, 118 + (i // 4) * 28
        slot(im, cx, cy)
        item(im, cx + 1, cy + 1, *s[1])
        im.alpha_composite(ICON[s[2]], (cx + 20, cy + 1))
    F.draw(im, 8, 172, 'Hover a step for its inputs', GREY)
    return im


NAMES = {'certus': 'Certus Quartz Crystal', 'charged': 'Charged Certus Quartz', 'gold': 'Gold Ingot',
         'p_logic': 'Printed Logic Circuit', 'silicon': 'Silicon', 'p_silicon': 'Printed Silicon',
         'redstone': 'Redstone', 'logic': 'Logic Processor', 'raw_iron': 'Raw Iron', 'iron': 'Iron Ingot',
         'sand': 'Sand', 'glass': 'Glass'}


def variant_c():
    def nm(k, n):
        return f'{n}x {NAMES[k]}' if n > 1 else NAMES[k]
    lines = [('Neural Pattern', LIGHT), ('6 steps', hx('#aaaaaa'))]
    for ins, out, mach, name in STEPS:
        lines.append((f'{name}: ' + ' + '.join(nm(*i) for i in ins) + ' -> ' + nm(*out), hx('#aaaaaa')))
    w = max(F.width(t) for t, _ in lines) + 8
    h = len(lines) * 10 + 8
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    fill(im, 1, 0, w - 2, h, TIP_BG); fill(im, 0, 1, w, h - 2, TIP_BG)
    frame(im, 1, 1, w - 2, h - 2, TIP_EDGE1)
    fill(im, 2, h - 2, w - 4, 1, TIP_EDGE2)
    for i, (t, c) in enumerate(lines):
        F.draw(im, 4, 4 + i * 10 + (2 if i > 0 else 0), t, c, shadow=True)
    return im


def main():
    a, b, c = variant_a(), variant_b(), variant_c()
    pad, lab = 10, 14
    W = a.width + b.width + pad * 3
    H = max(a.height, b.height) + lab + pad * 2 + c.height + lab + pad
    sheet = Image.new('RGBA', (max(W, c.width + pad * 2), H), hx('#2b2b33'))
    F.draw(sheet, pad, 4, 'A  one JEI entry per step', LIGHT)
    F.draw(sheet, pad * 2 + a.width, 4, 'B  overview page', LIGHT)
    sheet.alpha_composite(a, (pad, lab))
    sheet.alpha_composite(b, (pad * 2 + a.width, lab))
    cy = lab + max(a.height, b.height) + pad
    F.draw(sheet, pad, cy, 'C  tooltip with Shift (no JEI page)', LIGHT)
    sheet.alpha_composite(c, (pad, cy + lab))
    out = gm.OUT_DIR / 'm7_jei_neural_pattern.png'
    sheet.resize((sheet.width * 3, sheet.height * 3), Image.NEAREST).save(out)
    print(out)



ICON['inscriber'] = _crop('block/inscriber', (16, 0, 32, 16))
ICON['charger'] = _crop('block/charger', (0, 0, 16, 16))


if __name__ == '__main__':
    main()
