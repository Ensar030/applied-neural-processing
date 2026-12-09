"""M6 mockup: Neural Encoding Terminal = Planning Terminal with a neural side panel.

    python art/m6_mockup.py   -> art/review/m6_*.png
"""
from PIL import Image
import gui_mockup as gm
from gui_mockup import hx, fill, slot, button, own, up, BODY, TEXT, MUTED, LIP, INSET, V5

GREEN, RED = hx('#3f9d4f'), hx('#ce2401')


def neural_side(im, edit, steps, blanks, changed=True):
    FONT = gm.FONT
    ox, sx, GH = gm.TB, gm.TB + 378, gm.GH
    fill(im, ox + 8, 5, 200, 10, BODY)
    FONT.draw(im, ox + 8, 6, 'Neural Encoding Terminal', TEXT)
    fill(im, sx, 44, 96, 32, BODY)
    FONT.draw(im, sx, 44, 'Plan', TEXT)
    FONT.draw(im, sx + 2, 55, f'{steps} steps, 1 pattern', TEXT)
    if edit:
        FONT.draw(im, sx + 2, 65, 'Updates loaded', MUTED)
    elif blanks:
        FONT.draw(im, sx + 2, 65, f'Blank Neural: {blanks}', GREEN)
    else:
        FONT.draw(im, sx + 2, 65, 'No Blank Neural', RED)
    # bottom block: edit slot, output, encode
    fill(im, sx, GH - 84, 96, 80, BODY)
    y = GH - 79
    slot(im, sx, y, own('neural_pattern') if edit else None)
    if not edit:  # faint pattern outline: "put a Neural Pattern here"
        ghost = own('neural_pattern').copy()
        ghost.putalpha(ghost.getchannel('A').point(lambda a: a * 50 // 255))
        im.alpha_composite(ghost, (sx + 1, y + 1))
    FONT.draw(im, sx + 22, y, 'Edit', TEXT)
    FONT.draw(im, sx + 22, y + 10, gm.FONT.fit(edit or 'empty', 72), gm.V3 if edit else MUTED)
    y = GH - 55
    slot(im, sx, y, None if edit else None)
    FONT.draw(im, sx + 22, y, 'Output', TEXT)
    FONT.draw(im, sx + 22, y + 10, 'empty', MUTED)
    lbl = ('Re-encode' if changed else 'Encoded') if edit else 'Encode'
    ok = (edit and changed) or (not edit and blanks > 0)
    if ok:
        button(im, sx, GH - 31, 96, 22, lbl, primary=True)
    else:
        fill(im, sx, GH - 31, 96, 22, LIP)
        fill(im, sx + 1, GH - 30, 94, 20, INSET)
        FONT.draw(im, sx + (96 - FONT.width(lbl)) // 2, GH - 23, lbl, MUTED)
    return im


def main():
    gm.FONT = gm.Font()
    raws = [(own('neural_crystal'), 4, 0), (gm.mc('item/redstone'), 4, 312)]
    a = neural_side(gm.screen('dark', gm.npu_graph, 'cards', '4', raws, [], 4, selected='chg', hot=('chg',)),
                    None, 4, 3)
    b = neural_side(gm.screen('dark', gm.npu_graph, 'cards', '4', raws, [], 4, selected='chg', hot=('chg',)),
                    'Neural Processor', 4, 3)
    c = neural_side(gm.screen('dark', gm.npu_graph, 'cards', '4', raws, [], 4), None, 4, 0)
    out = gm.OUT_DIR
    up(a, 3).save(out / 'm6_a_neu_kodieren.png')
    up(b, 3).save(out / 'm6_b_muster_geladen.png')
    # side panels next to each other, 4x
    sx = gm.TB + 374
    crops = [x.crop((sx, 0, x.width, x.height)) for x in (a, b, c)]
    w = crops[0].width
    sheet = Image.new('RGBA', (w * 3 + 20, crops[0].height), hx('#15151c'))
    for i, cr in enumerate(crops):
        sheet.alpha_composite(cr, (i * (w + 10), 0))
    up(sheet, 3).save(out / 'm6_seitenleisten.png')
    print('ok')


if __name__ == '__main__':
    main()
