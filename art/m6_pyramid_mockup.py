"""M6 follow-up mockup: pyramid (plan tree) view for every Neural Pattern in the Neural Cortex.

    python art/m6_pyramid_mockup.py   -> art/review/m6_cortex_pyramide*.png
"""
from PIL import Image
import gui_mockup as gm
import m5_mockup as m5
from gui_mockup import fill, frame, hx, up, own, OUTL, HI, BODY, LIP, MUTED, TEXT, V3, V4, WHITE

PYR = ["...#...", "..###..", ".#####."]


def mini_button(im, x, y, enabled=True, hover=False):
    """16x9 AE2-style button with a pyramid glyph"""
    fill(im, x, y, 16, 9, OUTL)
    fill(im, x + 1, y + 1, 14, 7, V4 if hover else BODY)
    fill(im, x + 1, y + 1, 14, 1, HI)
    fill(im, x + 1, y + 7, 14, 1, LIP)
    c = (WHITE if hover else OUTL) if enabled else LIP
    for yy, row in enumerate(PYR):
        for xx, ch in enumerate(row):
            if ch == '#':
                fill(im, x + 4 + xx, y + 3 + yy, 1, 1, c)


def cortex(hover_btn=None):
    I = m5.items()
    pp = m5.gui('pattern_provider').crop((0, 0, 176, 216))
    W, H = 176, 283
    im = Image.new('RGBA', (W + 40, H + 30), (0, 0, 0, 0))
    win = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    win.alpha_composite(pp.crop((0, 0, 176, 66)), (0, 0))
    fill(win, 0, 66, 176, 119, BODY)
    fill(win, 0, 66, 1, 119, OUTL); fill(win, 1, 66, 1, 119, HI); fill(win, 175, 66, 1, 119, OUTL)
    win.alpha_composite(pp.crop((0, 116, 176, 216)), (0, 183))
    m5.T(win, 8, 6, 'Neural Cortex')
    m5.T(win, 8, 34, 'Neural Patterns')
    for i in range(3):
        win.alpha_composite(I['np'], (9 + i * 18, 46))
    for i in range(9):
        mini_button(win, 8 + i * 18, 64, enabled=i < 3, hover=(i == hover_btn))
    m5.T(win, 8, 78, 'Sub-patterns')
    s = '14, 1 without bus'
    m5.T(win, 168 - gm.FONT.width(s), 78, s, MUTED)
    m5.inset(win, 7, 88, 162, 92)
    rows = [('silicon', 'Printed Silicon', 'Inscriber', 'ready', '2 buses'),
            ('circuit', 'Printed Neural Circuit', 'Inscriber', 'busy', 'busy 1/2'),
            ('charged', 'Charged Neural Crystal', 'Charger', 'none', 'no bus'),
            ('si', 'Silicon', 'Furnace', 'ready', '1 bus'),
            ('npu', 'Neural Processor', 'Inscriber', 'ready', '2 buses')]
    col = {'ready': m5.GREEN, 'busy': m5.YELLOW, 'none': m5.RED}
    for i, (k, name, machine, st, label) in enumerate(rows):
        y = 89 + i * 18
        if i == 2:
            fill(win, 8, y, 154, 18, hx('#e7c7c3'))
        win.alpha_composite(I[k], (9, y + 1))
        m5.T(win, 28, y + 1, gm.FONT.fit(name, 130))
        m5.T(win, 28, y + 10, machine, MUTED)
        lx = 160 - gm.FONT.width(label)
        m5.dot(win, lx - 7, y + 11, col[st])
        m5.T(win, lx, y + 10, label, m5.RED if st == 'none' else TEXT)
    m5.scrollbar(win, 162, 89, 90, 0.0, 0.36)
    im.alpha_composite(win, (20, 5))
    m5.tab_button(im, 172, 0, m5.state_icon(3, 1))
    if hover_btn is not None:
        m5.tooltip(im, 20 + 8 + hover_btn * 18 + 8, 5 + 76, [
            ('Show plan', WHITE), ('Neural Processor x4, 4 steps', hx('#aaaaaa'))])
    return im


def viewer():
    """read-only plan: the Planning Terminal canvas without encoding; Back returns to the Cortex"""
    raws = [(own('neural_crystal'), 4, 0), (gm.mc('item/redstone'), 4, 312)]
    im = gm.screen('dark', gm.npu_graph, 'cards', '4', raws, [], 4)
    FONT, ox, sx, GH = gm.FONT, gm.TB, gm.TB + 378, gm.GH
    fill(im, ox + 8, 5, 300, 10, BODY)
    FONT.draw(im, ox + 8, 6, 'Plan of Neural Pattern 1 (read only)', TEXT)
    # toolbar: only fit and zoom stay
    fill(im, 0, 4, ox + 2, 4 * 18 + 10, (0x15, 0x15, 0x1c, 255))
    gm.panel(im, 0, 4, ox + 2, 2 * 18 + 10)
    gm.button(im, 3, 8, 17, 17, icon=gm.TOOL['fit'])
    gm.button(im, 3, 26, 17, 17, icon=gm.TOOL['zoom'])
    # sidebar: amount is fixed text, plan lists steps, bottom only Back
    fill(im, sx + 21, 21, 75, 12, BODY)
    FONT.draw(im, sx + 22, 23, 'x4', TEXT)
    fill(im, sx, 44, 96, 32, BODY)
    FONT.draw(im, sx, 44, 'Plan', TEXT)
    FONT.draw(im, sx + 2, 55, '4 steps', TEXT)
    FONT.draw(im, sx + 2, 65, 'Inscriber, Charger', MUTED)
    fill(im, sx, GH - 52, 96, 48, BODY)
    gm.button(im, sx, GH - 31, 96, 22, 'Back')
    return im


def main():
    gm.FONT = gm.Font()
    out = gm.OUT_DIR
    up(cortex(), 3).save(out / 'm6_cortex_pyramide.png')
    up(cortex(hover_btn=0), 3).save(out / 'm6_cortex_pyramide_hover.png')
    up(viewer(), 3).save(out / 'm6_pyramide_ansicht.png')
    print('ok')


if __name__ == '__main__':
    main()
