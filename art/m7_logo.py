"""Mod logo drafts (pixel art in the mod's palette, scaled with nearest neighbour).

    python art/m7_logo.py   -> art/review/m7_logo_sheet.png (+ one PNG per draft)

A  Neural Processor on a dark tile, traces running out to synapse nodes
B  wide banner: processor + wordmark
C  neuron: glowing core with branching dendrites, red synapses at the tips
"""
import math
import random
from PIL import Image, ImageDraw
import gui_mockup as gm
from gui_mockup import hx, fill, frame

gm.FONT = gm.Font()
F = gm.FONT
OUT = gm.OUT_DIR

BG0, BG1, BG2 = hx('#0d0d14'), hx('#191b26'), hx('#222433')
V1, V2, V3, V4, V5, V6 = map(hx, ['#2b1c4d', '#46307f', '#6c4bbd', '#9a74ec', '#c9adff', '#efe4ff'])
R1, R2, R3 = hx('#aa212b'), hx('#d83c3a'), hx('#ff8c74')
WHITE = hx('#ffffff')


def processor(scale=1):
    im = Image.open(gm.OWN / 'neural_processor.png').convert('RGBA').crop((0, 0, 16, 16))
    return im.resize((16 * scale, 16 * scale), Image.NEAREST)


def tile(w, h):
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    fill(im, 1, 0, w - 2, h, BG1)
    fill(im, 0, 1, w, h - 2, BG1)
    frame(im, 1, 1, w - 2, h - 2, BG2)
    fill(im, 2, h - 2, w - 4, 1, BG0)
    return im


def px(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), c)


def trace(im, pts, c, glow=None):
    """orthogonal / 45 degree pixel path through pts"""
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        n = max(abs(x1 - x0), abs(y1 - y0))
        for i in range(n + 1):
            x = x0 + round((x1 - x0) * i / n) if n else x0
            y = y0 + round((y1 - y0) * i / n) if n else y0
            if glow:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= x + dx < im.width and 0 <= y + dy < im.height and im.getpixel((x + dx, y + dy))[:3] == BG1[:3]:
                        px(im, x + dx, y + dy, glow)
            px(im, x, y, c)


def node(im, x, y, core=R2, ring=V3):
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        px(im, x + dx, y + dy, ring)
    px(im, x, y, core)


# ---------------------------------------------------------------- A
def draft_a():
    S = 48
    im = tile(S, S)
    c = S // 2
    paths = [
        [(c - 10, c - 4), (c - 16, c - 4), (c - 19, c - 7), (c - 19, c - 15)],
        [(c - 10, c + 2), (c - 18, c + 2)],
        [(c - 6, c + 10), (c - 6, c + 14), (c - 12, c + 20)],
        [(c + 4, c + 10), (c + 4, c + 19)],
        [(c + 10, c + 3), (c + 15, c + 3), (c + 19, c + 7), (c + 19, c + 14)],
        [(c + 10, c - 3), (c + 18, c - 3)],
        [(c + 6, c - 10), (c + 6, c - 14), (c + 12, c - 20)],
        [(c - 3, c - 10), (c - 3, c - 19)],
    ]
    for y in range(S):
        for x in range(S):
            d = math.hypot(x - c + 0.5, y - c + 0.5)
            if d < 15 and im.getpixel((x, y))[:3] == BG1[:3]:
                if d < 9 or (d < 12 and (x + y) % 2 == 0) or (d < 15 and (x + y) % 4 == 0 and y % 2 == 0):
                    px(im, x, y, V2 if d < 9 else V1)
    for p in paths:
        trace(im, p, V3, glow=V1)
    for p in paths:
        node(im, *p[-1])
    pr = processor(2)
    im.alpha_composite(pr, (c - 16, c - 17))
    return im


# ---------------------------------------------------------------- B
def draft_b(icon):
    W, H = 160, 48
    im = tile(W, H)
    im.alpha_composite(icon.crop((2, 2, 46, 46)), (2, 2))
    F.draw(im, 50, 13, 'Applied', V4, shadow=True)
    word = 'Neural Processing'
    F.draw(im, 50, 25, word, V6, shadow=True)
    # red synapse underline that runs left to right like the processor lines
    for i in range(F.width(word)):
        px(im, 50 + i, 35, R1 if i % 6 else R3)
    return im


# ---------------------------------------------------------------- C
def draft_c():
    S = 48
    im = tile(S, S)
    c = S // 2
    rnd = random.Random(7)
    tips = []

    def branch(x, y, ang, length, depth):
        pts = [(round(x), round(y))]
        for _ in range(length):
            ang += rnd.uniform(-0.35, 0.35)
            x = min(max(x + math.cos(ang) * 1.6, 4), S - 5)
            y = min(max(y + math.sin(ang) * 1.6, 4), S - 5)
            pts.append((round(x), round(y)))
        col = [V5, V4, V3, V3][min(depth, 3)]
        trace(im, pts, col, glow=V1 if depth < 2 else None)
        if depth < 2:
            for d in (-0.6, 0.6):
                branch(x, y, ang + d, max(3, length - 3), depth + 1)
        else:
            tips.append((min(max(pts[-1][0], 4), S - 5), min(max(pts[-1][1], 4), S - 5)))

    for k in range(6):
        a = k * math.tau / 6 + 0.3
        branch(c + math.cos(a) * 4, c + math.sin(a) * 4, a, 6, 0)
    for t in tips:
        node(im, *t, core=R3, ring=R1)
    # soma: violet core with a white heart
    for y in range(-5, 6):
        for x in range(-5, 6):
            d = math.hypot(x, y)
            if d <= 5.2:
                px(im, c + x, c + y, V2 if d > 4.2 else V3 if d > 3 else V4 if d > 1.6 else V6)
    return im


def main():
    a, c = draft_a(), draft_c()
    b = draft_b(c)
    drafts = {'A': (a, 8), 'B': (b, 4), 'C': (c, 8)}
    big = {k: im.resize((im.width * s, im.height * s), Image.NEAREST) for k, (im, s) in drafts.items()}
    for k, im in big.items():
        im.save(OUT / f'm7_logo_{k}.png')
    pad = 30
    W = big['A'].width + big['C'].width + pad * 3
    H = pad + big['A'].height + pad + big['B'].height + pad + 30
    sheet = Image.new('RGBA', (max(W, big['B'].width + pad * 2), H), hx('#3a3a44'))
    lab = Image.new('RGBA', (300, 12), (0, 0, 0, 0))

    def label(t, x, y):
        l = Image.new('RGBA', (200, 10), (0, 0, 0, 0))
        F.draw(l, 0, 0, t, WHITE)
        sheet.alpha_composite(l.resize((600, 30), Image.NEAREST), (x, y))

    label('A  processor + traces', pad, 0)
    sheet.alpha_composite(big['A'], (pad, pad))
    label('C  neuron', pad * 2 + big['A'].width, 0)
    sheet.alpha_composite(big['C'], (pad * 2 + big['A'].width, pad))
    y = pad * 2 + big['A'].height
    label('B  banner', pad, y - 30)
    sheet.alpha_composite(big['B'], (pad, y))
    sheet.save(OUT / 'm7_logo_sheet.png')
    print(OUT / 'm7_logo_sheet.png')


if __name__ == '__main__':
    main()
