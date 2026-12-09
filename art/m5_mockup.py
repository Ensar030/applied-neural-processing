"""M5 GUI mockups: Neural Cortex and Synapse Bus, drawn at 1x GUI pixels on top of the real AE2 GUI pieces.

The Java screens will be AEBaseScreen + style JSON: AE2's backgrounds, slots, toolbar and upgrade panel come
from AE2 at runtime; only the list widgets are drawn by us. The preview reads AE2/vanilla textures from the jars.

    python art/m5_mockup.py   -> art/review/m5_*.png
"""
import io
import zipfile
from PIL import Image

import gui_mockup as gm
from gui_mockup import (fill, frame, hx, ae, mc, own, tint, glyph, badge, up, OUTL, HI, BODY, INSET, SH, LIP,
                        DEEP, TEXT, MUTED, V1, V3, V4, V5, WHITE)

OUT = gm.OUT_DIR
GREEN, YELLOW, RED = hx('#3f9d4f'), hx('#d9a62b'), hx('#ce2401')
_z = zipfile.ZipFile(gm.AE2)


def gui(name):
    return Image.open(io.BytesIO(_z.read(f'assets/ae2/textures/guis/{name}.png'))).convert('RGBA')


STATES = gui('states')


def state_icon(col, row):
    return STATES.crop((col * 16, row * 16, col * 16 + 16, row * 16 + 16))


def card(overlay):
    im = ae('item/advanced_card').copy()
    im.alpha_composite(ae(f'item/{overlay}'))
    return im


def fluid(name, c):
    return tint(mc(f'block/{name}_still'), c)


def T(im, x, y, s, c=TEXT):
    gm.FONT.draw(im, x, y, s, c)


# ---------------------------------------------------------------- AE2-style widgets
def tool_button(im, x, y, icon, on=False):
    """AE2 toolbar button: 16x16 icon on a raised 18x18 button."""
    fill(im, x, y, 18, 18, OUTL)
    fill(im, x + 1, y + 1, 16, 16, BODY if not on else V4)
    fill(im, x + 1, y + 1, 16, 1, HI)
    fill(im, x + 1, y + 1, 1, 16, HI)
    fill(im, x + 1, y + 16, 16, 1, LIP)
    dark = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    px, src = dark.load(), icon.load()
    for yy in range(16):
        for xx in range(16):
            r, g, b, a = src[xx, yy]
            if a:  # AE2 draws its white state icons dark on the light button
                px[xx, yy] = OUTL if r > 200 else LIP
    im.alpha_composite(dark, (x + 1, y + 1))


def tab_button(im, x, y, icon):
    """AE2 'tab' button that sticks out of the window top (priority on the pattern provider)."""
    fill(im, x, y, 20, 20, OUTL)
    fill(im, x + 1, y + 1, 18, 19, HI)
    fill(im, x + 2, y + 2, 16, 18, BODY)
    tool_icon = icon
    tool_button  # noqa: keep linters calm
    dark = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for yy in range(16):
        for xx in range(16):
            r, g, b, a = tool_icon.getpixel((xx, yy))
            if a:
                dark.putpixel((xx, yy), OUTL if r > 200 else LIP)
    im.alpha_composite(dark, (x + 2, y + 2))


def checkbox(im, x, y, state):
    """9x9 AE2-coloured checkbox: 'on', 'off' or 'some' (part of the group selected)."""
    fill(im, x, y, 9, 9, OUTL)
    fill(im, x + 1, y + 1, 7, 7, HI if state == 'off' else V3)
    if state == 'on':
        for dx, dy in ((1, 4), (2, 5), (3, 6), (4, 5), (5, 4), (6, 3), (7, 2)):
            fill(im, x + dx, y + dy - 1, 1, 2, WHITE)
    elif state == 'some':
        fill(im, x + 2, y + 4, 5, 1, WHITE)


def scrollbar(im, x, y, h, pos=0.0, frac=0.4):
    fill(im, x, y, 6, h, OUTL)
    fill(im, x + 1, y + 1, 4, h - 2, SH)
    th = max(8, int((h - 2) * frac))
    ty = y + 1 + int((h - 2 - th) * pos)
    fill(im, x + 1, ty, 4, th, HI)
    fill(im, x + 1, ty + th - 1, 4, 1, LIP)
    fill(im, x + 4, ty, 1, th, LIP)


def dot(im, x, y, c):
    fill(im, x, y, 5, 5, OUTL)
    fill(im, x + 1, y + 1, 3, 3, c)


def inset(im, x, y, w, h):
    """list area: AE2 slot-coloured well with a white rim (like the storage bus config area)."""
    frame(im, x, y, w, h, HI)
    fill(im, x + 1, y + 1, w - 2, h - 2, INSET)


def small_button(im, x, y, w, label):
    gm.button(im, x, y, w, 12, label)


def tooltip(im, x, y, lines):
    w = max(gm.FONT.width(s) for s, _ in lines) + 8
    h = len(lines) * 10 + 6
    fill(im, x, y, w, h, hx('#100010'))
    frame(im, x + 1, y + 1, w - 2, h - 2, V1)
    fill(im, x + 1, y + 1, w - 2, 1, V3)
    for i, (s, c) in enumerate(lines):
        gm.FONT.draw(im, x + 4, y + 4 + i * 10, s, c, shadow=True)


def inventory_from(im, src, sy, dy, label_y):
    """paste AE2's player inventory block (label row + 4 slot rows) from an AE2 background"""
    im.alpha_composite(src.crop((0, sy, 176, src.height)), (0, dy))
    T(im, 8, label_y, 'Inventory')


# ---------------------------------------------------------------- data
def items():
    return {
        'silicon': ae('item/printed_silicon'), 'logic': ae('item/printed_logic_processor'),
        'calc': ae('item/printed_calculation_processor'), 'eng': ae('item/printed_engineering_processor'),
        'circuit': own('printed_neural_circuit'), 'npu': own('neural_processor'),
        'charged': own('charged_neural_crystal'), 'si': ae('item/silicon'),
        'lp': ae('item/logic_processor'), 'cp': ae('item/calculation_processor'), 'ep': ae('item/engineering_processor'),
        'lava': fluid('lava', (255, 255, 255)), 'glass': mc('block/glass'), 'fluix': ae('item/fluix_crystal'),
        'np': own('neural_pattern'), 'cable': ae('item/fluix_dust'),
    }


# ---------------------------------------------------------------- Neural Cortex
def cortex_screen(popup=True):
    I = items()
    pp = gui('pattern_provider').crop((0, 0, 176, 216))
    W, H = 176, 274
    im = Image.new('RGBA', (W + 40, H + 30), (0, 0, 0, 0))
    win = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    win.alpha_composite(pp.crop((0, 0, 176, 66)), (0, 0))          # title + pattern row
    fill(win, 0, 66, 176, 110, BODY)
    fill(win, 0, 66, 1, 110, OUTL); fill(win, 1, 66, 1, 110, HI)
    fill(win, 175, 66, 1, 110, OUTL)
    win.alpha_composite(pp.crop((0, 116, 176, 216)), (0, 174))     # inventory block
    T(win, 8, 6, 'Neural Cortex')
    T(win, 8, 34, 'Neural Patterns')
    for i, k in enumerate(['np', 'np', 'np']):
        win.alpha_composite(I[k], (9 + i * 18, 46))
    T(win, 8, 70, 'Sub-patterns')
    s = '14, 1 without bus'
    T(win, 168 - gm.FONT.width(s), 70, s, MUTED)
    inset(win, 7, 80, 162, 92)
    rows = [  # icon, name, machine, status
        ('silicon', 'Printed Silicon', 'Inscriber', 'ready', '2 buses'),
        ('circuit', 'Printed Neural Circuit', 'Inscriber', 'busy', 'busy 1/2'),
        ('charged', 'Charged Neural Crystal', 'Charger', 'none', 'no bus'),
        ('si', 'Silicon', 'Furnace', 'ready', '1 bus'),
        ('npu', 'Neural Processor', 'Inscriber', 'ready', '2 buses'),
    ]
    col = {'ready': GREEN, 'busy': YELLOW, 'none': RED}
    for i, (k, name, machine, st, label) in enumerate(rows):
        y = 81 + i * 18
        if i == 2:
            fill(win, 8, y, 154, 18, hx('#e7c7c3'))
        win.alpha_composite(I[k], (9, y + 1))
        T(win, 28, y + 1, gm.FONT.fit(name, 130))
        T(win, 28, y + 10, machine, MUTED)
        lx = 160 - gm.FONT.width(label)
        dot(win, lx - 7, y + 11, col[st])
        T(win, lx, y + 10, label, RED if st == 'none' else TEXT)
    scrollbar(win, 162, 81, 90, 0.0, 0.36)
    im.alpha_composite(win, (20, 5))
    tab_button(im, 152 + 20, 0, state_icon(3, 1))                   # priority (wrench), AE2 position
    if popup:
        tooltip(im, 64, 5 + 81 + 18 + 12, [
            ('Printed Neural Circuit', WHITE),
            ('Inscriber, 2 Synapse Buses', hx('#aaaaaa')),
            ('  12, -60, 4  north   busy', YELLOW),
            ('  14, -60, 4  north   ready', GREEN),
            ('Click a bus to highlight it', hx('#7f7f7f')),
        ])
    return im


# ---------------------------------------------------------------- Synapse Bus
def bus_screen(show_tooltip=True):
    I = items()
    sb = gui('storagebus').crop((0, 0, 176, 253))
    W, H = 176, 253
    TB = 22
    im = Image.new('RGBA', (TB + W + 36, H + 10), (0, 0, 0, 0))
    win = sb.copy()
    fill(win, 2, 26, 172, 134, BODY)                                # remove the config grid, keep the rim
    T(win, 8, 6, 'Synapse Bus')
    T(win, 8, 17, 'Machine: Inscriber', MUTED)
    gm.text_field(win, 8, 28, 120, '')
    fill(win, 11, 30, 2, 8, OUTL)
    T(win, 11, 30, 'Search...', hx('#878fa5'))
    s = '25'
    T(win, 168 - gm.FONT.width(s), 30, s, MUTED)
    inset(win, 7, 42, 162, 100)
    LW, LH = 154, 98
    lst = Image.new('RGBA', (LW, LH), (0, 0, 0, 0))

    y = 0
    def cortex_row(label):
        nonlocal y
        fill(lst, 0, y, LW, 11, SH)
        T(lst, 2, y + 2, label, WHITE)
        y += 11

    def type_row(kind, label, state, subscribed, expanded):
        nonlocal y
        checkbox(lst, 2, y + 2, state)
        lst.alpha_composite(badge(kind), (14, y + 2))
        T(lst, 25, y + 2, label)
        arrow = gm.glyph(["ddddd", ".ddd.", "..d.."] if expanded else ["d..", "dd.", "ddd", "dd.", "d.."], {'d': OUTL})
        lst.alpha_composite(arrow, (LW - 8, y + 4))
        px = LW - 40  # subscribe toggle: new patterns of this type are taken automatically
        fill(lst, px, y + 1, 26, 10, OUTL)
        fill(lst, px + 1, y + 2, 24, 8, V3 if subscribed else HI)
        gm.FONT.draw(lst, px + 3, y + 2, 'auto', WHITE if subscribed else MUTED)
        y += 13

    def pattern_row(k, name, state):
        nonlocal y
        checkbox(lst, 12, y + 4, state)
        lst.alpha_composite(I[k], (24, y + 1))
        T(lst, 43, y + 5, gm.FONT.fit(name, LW - 46))
        y += 18

    cortex_row('Neural Cortex  3, -60, 2')
    type_row('inscriber', 'Inscriber (4)', 'on', True, True)
    pattern_row('silicon', 'Printed Silicon', 'on')
    pattern_row('circuit', 'Printed Neural Circuit', 'on')
    pattern_row('npu', 'Neural Processor', 'on')
    type_row('charger', 'Charger (1)', 'off', False, False)
    type_row('smelting', 'Furnace (1)', 'off', False, False)
    cortex_row('Neural Cortex  8, -60, 2')
    type_row('inscriber', 'Inscriber (3)', 'some', False, True)
    win.alpha_composite(lst, (8, 43))
    scrollbar(win, 162, 43, 98, 0.0, 0.45)

    # status line: outputs the bus still waits for; Clear forgets them (missing byproduct, broken machine)
    T(win, 8, 146, gm.FONT.fit('Waiting for: 1x Printed Silicon', 124), TEXT)
    gm.button(win, 136, 144, 33, 12, 'Clear')
    inventory_from(win, sb, 158, 158, 160)

    # left toolbar (AE2 vertical toolbar outside the window)
    tb = Image.new('RGBA', (TB, 4 * 20 + 6), (0, 0, 0, 0))
    gm.panel(tb, 0, 0, TB + 2, 4 * 20 + 6)
    tool_button(tb, 3, 3, state_icon(7, 6), on=True)    # blocking mode
    tool_button(tb, 3, 23, state_icon(0, 3))            # insert side
    tool_button(tb, 3, 43, state_icon(1, 3))            # extract side
    tool_button(tb, 3, 63, state_icon(6, 4))            # highlight cortexes
    im.alpha_composite(tb, (0, 6))
    im.alpha_composite(win, (TB, 0))
    # upgrade panel (right, like AE2 io buses): 2 card slots
    up_x = TB + W + 2
    gm.panel(im, up_x, 0, 26, 2 * 18 + 12)
    gm.slot(im, up_x + 4, 4, card('card_speed'))
    gm.slot(im, up_x + 4, 22, card('card_capacity'))
    if show_tooltip:
        tooltip(im, 24, 182, [('Insert into: North side', WHITE),
                             ('Default: the side touching the bus', hx('#aaaaaa')),
                             ('Click to cycle, right-click back', hx('#7f7f7f'))])
    return im


def main():
    gm.FONT = gm.Font()
    OUT.mkdir(parents=True, exist_ok=True)
    c, ch = cortex_screen(False), cortex_screen(True)
    b, bt = bus_screen(False), bus_screen(True)
    up(c, 3).save(OUT / 'm5_cortex.png')
    up(ch, 3).save(OUT / 'm5_cortex_hover.png')
    up(b, 3).save(OUT / 'm5_bus.png')
    up(bt, 3).save(OUT / 'm5_bus_tooltip.png')
    # side by side with AE2's own screens (raw backgrounds, same scale)
    pp = gui('pattern_provider').crop((0, 0, 176, 216))
    sb = gui('storagebus').crop((0, 0, 176, 253))
    gm.FONT.draw(pp, 8, 6, 'Pattern Provider (AE2)', TEXT)
    gm.FONT.draw(sb, 8, 6, 'Import Bus (AE2)', TEXT)
    pad = 12
    W = c.width + b.width + pp.width + sb.width + pad * 5
    H = max(c.height, b.height) + pad * 2
    sheet = Image.new('RGBA', (W, H), hx('#2a2a33'))
    x = pad
    for im in (pp, c, sb, b):
        sheet.alpha_composite(im, (x, pad))
        x += im.width + pad
    up(sheet, 2).save(OUT / 'm5_vergleich_ae2.png')
    print('ok')


if __name__ == '__main__':
    main()
