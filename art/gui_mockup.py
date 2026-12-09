"""GUI mockup of the Neural Planning Terminal, drawn at 1x GUI pixels.

Everything here is drawn so the Java screen can reproduce it 1:1: axis-aligned fills, 1px orthogonal
edges, integer font scale, item icons at 16px. Item icons and the font are read from the game jars only
for the preview (the game renders those itself); all GUI parts are self-drawn.

    python art/gui_mockup.py      -> art/review/m4_*.png
"""
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
AE2 = ROOT / 'libs/appliedenergistics2-19.2.20.jar'
MC = ROOT / 'build/moddev/artifacts/neoforge-21.1.265-client-extra-aka-minecraft-resources.jar'
OWN = ROOT / 'src/main/resources/assets/aenpu/textures/item'
OUT_DIR = ROOT / 'art/review'

def hx(c):
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)

# AE2 1.21 GUI palette (same colour values, own drawing)
OUTL, HI, BODY, INSET, SH, LIP, DEEP = map(hx, ['#413f54', '#f2f2f2', '#cbccd4', '#adb0c4', '#9a9fb4', '#878fa5', '#696d88'])
TEXT, MUTED = hx('#413f54'), hx('#878fa5')
V1, V2, V3, V4, V5, V6 = map(hx, ['#2b1c4d', '#46307f', '#6c4bbd', '#9a74ec', '#c9adff', '#efe4ff'])
WHITE, BLACK = hx('#ffffff'), hx('#000000')
STATUS = {
    'CRAFTED': V3, 'BASE': LIP, 'EXISTING_PATTERN': hx('#3f9d4f'), 'FROM_STOCK': hx('#3b82d6'),
    'STOPPED': hx('#d9862b'), 'NO_RECIPE': hx('#ce2401'),
}
SUB = {'BASE': 'Grundstoff', 'EXISTING_PATTERN': 'Pattern da', 'FROM_STOCK': 'aus Vorrat',
       'STOPPED': 'gestoppt', 'NO_RECIPE': 'kein Rezept'}
KIND = {'item': None, 'fluid': hx('#3fa9f5'), 'gas': hx('#e3c341')}

THEMES = {
    'dark': dict(canvas=hx('#262532'), dot=hx('#34334a'), edge=hx('#b4b7c9'), hot=V5, label=hx('#dedfe3'), frame=DEEP),
    'light': dict(canvas=INSET, dot=SH, edge=OUTL, hot=V3, label=TEXT, frame=SH),
}

# ---------------------------------------------------------------- sources (preview only)
_jars = {}

def jar_png(jar, path):
    z = _jars.setdefault(jar, zipfile.ZipFile(jar))
    im = Image.open(z.open(path)).convert('RGBA')
    w = im.width
    im = im.crop((0, 0, w, w))
    return im if w == 16 else im.resize((16, 16), Image.NEAREST)

def own(name):
    im = Image.open(OWN / f'{name}.png').convert('RGBA')
    return im.crop((0, 0, 16, 16))

def tint(im, c):
    out = im.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            px[x, y] = (r * c[0] // 255, g * c[1] // 255, b * c[2] // 255, a)
    return out

def ae(p):
    return jar_png(AE2, f'assets/ae2/textures/{p}.png')

def mc(p):
    return jar_png(MC, f'assets/minecraft/textures/{p}.png')

# ---------------------------------------------------------------- font (vanilla glyphs, scale 1)
class Font:
    def __init__(self):
        sheet = jar_png.__globals__['_jars'].setdefault(MC, zipfile.ZipFile(MC))
        im = Image.open(sheet.open('assets/minecraft/textures/font/ascii.png')).convert('RGBA')
        self.g, self.w = {}, {}
        for code in range(32, 127):
            gx, gy = (code % 16) * 8, (code // 16) * 8
            glyph = im.crop((gx, gy, gx + 8, gy + 8))
            cols = [x for x in range(8) if any(glyph.getpixel((x, y))[3] for y in range(8))]
            self.g[chr(code)] = glyph
            self.w[chr(code)] = (max(cols) + 1) if cols else 3
        self.w[' '] = 3

    UML = {'ä': 'a', 'ö': 'o', 'ü': 'u', 'Ä': 'A', 'Ö': 'O', 'Ü': 'U'}

    def adv(self, ch):
        if ch == '…':
            return 6
        return self.w[self.UML.get(ch, ch)] + 1

    def width(self, s):
        return sum(self.adv(c) for c in s) - 1 if s else 0

    def fit(self, s, maxw):
        if self.width(s) <= maxw:
            return s
        while s and self.width(s + '…') > maxw:
            s = s[:-1]
        return s.rstrip() + '…'

    def draw(self, im, x, y, s, color, shadow=False):
        if shadow:
            sc = (color[0] // 4, color[1] // 4, color[2] // 4, 255)
            self._draw(im, x + 1, y + 1, s, sc)
        self._draw(im, x, y, s, color)

    def _draw(self, im, x, y, s, color):
        px = im.load()
        for ch in s:
            if ch == '…':
                for i in range(3):
                    _put(px, im, x + i * 2, y + 6, color)
                x += 6
                continue
            base = self.UML.get(ch, ch)
            glyph = self.g[base]
            for gy in range(8):
                for gx in range(8):
                    if glyph.getpixel((gx, gy))[3]:
                        _put(px, im, x + gx, y + gy, color)
            if ch in self.UML:
                dy = -1 if ch.isupper() else 0
                _put(px, im, x + 1, y + dy, color)
                _put(px, im, x + 3, y + dy, color)
            x += self.adv(ch)

def _put(px, im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height:
        px[x, y] = c

FONT = None

# ---------------------------------------------------------------- primitives
def fill(im, x, y, w, h, c):
    if w > 0 and h > 0:
        ImageDraw.Draw(im).rectangle([x, y, x + w - 1, y + h - 1], fill=c)

def frame(im, x, y, w, h, c):
    fill(im, x, y, w, 1, c); fill(im, x, y + h - 1, w, 1, c)
    fill(im, x, y, 1, h, c); fill(im, x + w - 1, y, 1, h, c)

def panel(im, x, y, w, h):
    """AE2-style window: dark outline, light rim, 2px bottom lip."""
    fill(im, x, y, w, h, OUTL)
    fill(im, x + 1, y + 1, w - 2, h - 2, HI)
    fill(im, x + 2, y + 2, w - 4, h - 6, BODY)
    fill(im, x + 1, y + h - 3, w - 2, 2, LIP)

def slot(im, x, y, icon=None, count=None):
    frame(im, x, y, 18, 18, HI)
    fill(im, x + 1, y + 1, 16, 16, INSET)
    fill(im, x + 1, y + 1, 16, 1, SH)
    if icon:
        im.alpha_composite(icon, (x + 1, y + 1))
    if count:
        FONT.draw(im, x + 18 - FONT.width(count), y + 10, count, WHITE, shadow=True)

def button(im, x, y, w, h, label=None, primary=False, icon=None):
    top, body, bot, txt = (V4, V3, V1, WHITE) if primary else (HI, BODY, LIP, TEXT)
    fill(im, x, y, w, h, OUTL)
    fill(im, x + 1, y + 1, w - 2, h - 2, body)
    fill(im, x + 1, y + 1, w - 2, 1, top); fill(im, x + 1, y + 1, 1, h - 2, top)
    fill(im, x + 1, y + h - 2, w - 2, 1, bot); fill(im, x + w - 2, y + 1, 1, h - 2, bot)
    if label:
        FONT.draw(im, x + (w - FONT.width(label)) // 2, y + (h - 8) // 2 + 1, label, txt, shadow=primary)
    if icon:
        im.alpha_composite(icon, (x + (w - icon.width) // 2, y + (h - icon.height) // 2))

def text_field(im, x, y, w, s):
    fill(im, x, y, w, 12, OUTL)
    frame(im, x, y, w, 12, DEEP)
    FONT.draw(im, x + 3, y + 2, s, HI)
    fill(im, x + 3 + FONT.width(s) + 1, y + 2, 1, 8, HI)  # caret

def glyph(rows, colors):
    h, w = len(rows), len(rows[0])
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in colors:
                im.putpixel((x, y), colors[ch])
    return im

# ---------------------------------------------------------------- self-drawn icons
W, D, L, M = 'w', 'd', 'l', 'm'
BADGE = {  # 8x8 recipe-type badges
    'crafting': ["dddddddd", "dlldlldd", "dlldlldd", "dddddddd", "dlldlldd", "dlldlldd", "dddddddd", "........"],
    'smelting': ["...l....", "...ll...", "..lmll..", "..lmml..", ".lmmmml.", ".lmwwml.", "ddddddd.", "........"],
    'inscriber': ["dddddddd", "dllllld.", "d.....d.", "d.mmm.d.", "d.....d.", "dllllld.", "ddddddd.", "........"],
    'charger': ["....ll..", "...ll...", "..ll....", ".lllll..", "...ll...", "..ll....", ".ll.....", "........"],
    'reaction': [".d...d..", ".dl.ld..", "..dld...", "..dmd...", ".dmmmd..", ".dmmmd..", "..ddd...", "........"],
}
BADGE_COL = {'d': OUTL, 'l': V3, 'm': V4, 'w': V6}
STATUS_ICON = {  # 5x5 glyphs on a 7x7 status chip
    'EXISTING_PATTERN': ["....w", "...w.", "w.w..", ".w...", "....."],
    'FROM_STOCK': ["wwwww", "w...w", "wwwww", "w...w", "wwwww"],
    'STOPPED': ["wwwww", "wwwww", "wwwww", "wwwww", "wwwww"],
    'NO_RECIPE': ["..w..", "..w..", "..w..", ".....", "..w.."],
    'BASE': [".....", ".www.", ".www.", ".www.", "....."],
}
WARN = glyph(["...y...", "..yky..", "..yky..", ".yykyy.", ".yyyyy.", "yyykyyy", "yyyyyyy"],
             {'y': hx('#e3b341'), 'k': OUTL})
TOOL = {
    'patterns': glyph(["................", "..dddddddddd....", "..dFFFFFFFFd....", "..dFlllllFFd....",
                        "..dFlFFFlFFd....", "..dFlllllFFd....", "..dFFFFFFFFd....", "..dFlllllFFd.gg.",
                        "..dFFFFFFFFd.gg.", "..dddddddddd....", "..........gg....", ".........gg.....",
                        "...gg...gg......", "....gg.gg.......", ".....ggg........", "................"],
                       {'d': OUTL, 'F': HI, 'l': V3, 'g': hx('#3f9d4f')}),
    'stock': glyph(["................", "................", "...dddddddddd...", "...dFFFFFFFFd...",
                     "...dFFFFFFFFd...", "...dddddddddd...", "...dFFFFFFFFd...", "...dFFbbbFFFd...",
                     "...dFFFFFFFFd...", "...dddddddddd...", "...dFFFFFFFFd...", "...dFFbbbFFFd...",
                     "...dFFFFFFFFd...", "...dddddddddd...", "................", "................"],
                    {'d': OUTL, 'F': HI, 'b': hx('#3b82d6')}),
    'fit': glyph(["................", ".dddd......dddd.", ".d..........d...", ".d..........d...",
                   ".d...vvvvvv.d...", ".....v....v.....", ".....v.vv.v.....", ".....v.vv.v.....",
                   ".....v....v.....", ".....vvvvvv.....", "................", ".d..........d...",
                   ".d..........d...", ".dddd......dddd.", "................", "................"],
                  {'d': OUTL, 'v': V3}),
    'zoom': glyph(["................", "....dddd........", "...d....d.......", "..d.vv...d......",
                    "..d.v.v..d......", "..d..vv..d......", "..d......d......", "...d....d.......",
                    "....ddddd.......", "........dd......", ".........dd.....", "..........dd....",
                    "...........dd...", "................", "................", "................"],
                   {'d': OUTL, 'v': V3}),
}
ARROW_L = glyph(["..d", ".dd", "ddd", ".dd", "..d"], {'d': OUTL})
ARROW_R = glyph(["d..", "dd.", "ddd", "dd.", "d.."], {'d': OUTL})
MINI = {  # node toolbar icons 7x7
    'stop': glyph([".......", ".ddddd.", ".ddddd.", ".ddddd.", ".ddddd.", ".ddddd.", "......."], {'d': STATUS['STOPPED']}),
    'variant': glyph(["....d..", "ddddddd", "....d..", ".......", "..d....", "ddddddd", "..d...."], {'d': OUTL}),
    'expand': glyph(["...d...", "...d...", "...d...", "ddddddd", ".ddddd.", "..ddd..", "...d..."], {'d': V3}),
}

def badge(kind):
    return glyph(BADGE[kind], BADGE_COL)

# ---------------------------------------------------------------- graph model + layout (ported 1:1 to Java)
MACHINE = {'crafting': 'Assembler', 'smelting': 'Furnace', 'inscriber': 'Inscriber', 'charger': 'Charger',
           'reaction': 'Reaction Chamber'}

class N:
    def __init__(self, nid, name, icon, amount, status, rtype=None, alts=(1, 1), kind='item', tags=False):
        self.id, self.name, self.icon, self.amount, self.status = nid, name, icon, amount, status
        self.rtype, self.alts, self.kind, self.tags = rtype, alts, kind, tags
        self.dummy = False
        self.x = self.y = self.w = self.h = 0
        self.depth = 0

    @property
    def cx(self):
        return self.x + self.w // 2

def fmt(n):
    return str(n) if n < 1000 else f'{n / 1000:.1f}k'.replace('.0k', 'k')

GEOM = {  # card w, crafted h, flat h, horizontal gap between subtrees, vertical gap between rows
    'cards': dict(w=96, h=32, hf=22, hgap=14, vgap=40),
    'overview': dict(w=18, h=18, hf=18, hgap=8, vgap=26),
}

def build_tree(nodes, edges, target):
    """Plan graph -> pure tree. Everything used in several places is shown once per use (raw materials
    and shared intermediates alike), each copy with the amount that branch needs. Patterns are still
    encoded once per recipe; only the picture repeats."""
    by = {n.id: n for n in nodes}
    ins = {}
    for e in edges:
        ins.setdefault(e['dst'], []).append(e)

    def mk(gid, amount, kind):
        src = by[gid]
        t = N(gid, src.name, src.icon, amount, src.status, src.rtype, src.alts, kind, src.tags)
        t.gid, t.children = gid, []
        if src.status == 'CRAFTED':
            for e in ins.get(gid, []):
                need = -(-e['amount'] * amount // src.amount)  # this branch's share, rounded up
                t.children.append(mk(e['src'], need, e.get('kind', 'item')))
        return t
    return mk(target, by[target].amount, 'item')

def flatten(t):
    out = [t]
    for c in t.children:
        out += flatten(c)
    return out

def layout(root, mode, area):
    """Tidy tree: every subtree gets its own column band, the parent sits centred over its children.
    Bands never overlap, so connectors can never cross."""
    g = GEOM[mode]
    ax, ay, aw, ah = area
    for t in flatten(root):
        t.w = g['w']
        t.h = g['h'] if t.status == 'CRAFTED' else g['hf']
    width = {}

    def measure(t):
        cw = sum(measure(c) for c in t.children) + g['hgap'] * (len(t.children) - 1) if t.children else 0
        width[id(t)] = max(t.w, cw)
        return width[id(t)]

    def place(t, left, depth):
        t.depth = depth
        t.y = depth * (g['h'] + g['vgap'])
        if t.children:
            cw = sum(width[id(c)] for c in t.children) + g['hgap'] * (len(t.children) - 1)
            x = left + (width[id(t)] - cw) // 2
            for c in t.children:
                place(c, x, depth + 1)
                x += width[id(c)] + g['hgap']
            t.x = (t.children[0].cx + t.children[-1].cx) // 2 - t.w // 2
        else:
            t.x = left + (width[id(t)] - t.w) // 2
    total = measure(root)
    place(root, 0, 0)
    allnodes = flatten(root)
    height = max(n.y + n.h for n in allnodes)
    dx = ax + (aw - total) // 2 if total <= aw - 8 else ax + aw // 2 - root.cx
    dy = ay + (ah - height) // 2 if height <= ah - 24 else ay + 12
    for n in allnodes:
        n.x += dx
        n.y += dy
    return allnodes

# ---------------------------------------------------------------- graph drawing
def draw_canvas_bg(im, x, y, w, h, th):
    fill(im, x - 1, y - 1, w + 2, h + 2, HI)
    fill(im, x, y, w, h, th['canvas'])
    fill(im, x, y, w, 1, th['frame'])
    px = im.load()
    for yy in range(y + 4, y + h, 8):
        for xx in range(x + 4, x + w, 8):
            px[xx, yy] = th['dot']

def draw_edges(im, nodes, th, mode, hot_ids, clip):
    """Connector per parent: one trunk up into the parent (arrow), one bar, one drop per child."""
    cx, cy, cw, ch = clip
    g = GEOM[mode]
    layer = Image.new('RGBA', im.size, (0, 0, 0, 0))
    labels = []
    for p in nodes:
        if not p.children:
            continue
        bar = p.y + p.h + g['vgap'] // 2 - (2 if mode == 'cards' else 0)
        phot = p.gid in hot_ids
        base = th['edge']
        xs = [c.cx for c in p.children] + [p.cx]
        fill(layer, min(xs), bar, max(xs) - min(xs) + 1, 1, base)
        for c in p.children:
            hot = phot or c.gid in hot_ids
            col = th['hot'] if hot else (KIND[c.kind] or base)
            fill(layer, c.cx, bar, 1, c.y - bar, col)
            if hot or KIND[c.kind]:  # colour the bar piece from this child to the trunk as well
                fill(layer, min(c.cx, p.cx), bar, abs(c.cx - p.cx) + 1, 1, col)
            if mode == 'cards':
                labels.append((c.cx + 3, c.y - 10, fmt(c.amount), hot))
        tcol = th['hot'] if phot or any(c.gid in hot_ids for c in p.children) else base
        fill(layer, p.cx, p.y + p.h, 1, bar - p.y - p.h + 1, tcol)
        for i in range(3):
            fill(layer, p.cx - i, p.y + p.h + i, 2 * i + 1, 1, tcol)
    mask = Image.new('L', im.size, 0)
    ImageDraw.Draw(mask).rectangle([cx, cy, cx + cw - 1, cy + ch - 1], fill=255)
    im.paste(layer, (0, 0), Image.composite(layer, Image.new('RGBA', im.size), mask).split()[3])
    for x, y, s, hot in labels:
        if cx <= x and x + FONT.width(s) < cx + cw and cy <= y and y + 8 < cy + ch:
            FONT.draw(im, x, y, s, th['hot'] if hot else th['label'])

def draw_node_card(im, n, selected=False):
    sc = STATUS[n.status]
    x, y, w, h = n.x, n.y, n.w, n.h
    if n.status == 'CRAFTED':
        fill(im, x, y, w, h, sc)
        fill(im, x + 1, y + 1, w - 2, h - 2, BODY)
        fill(im, x + 1, y + 1, w - 2, 1, HI); fill(im, x + 1, y + 1, 1, h - 2, HI)
        fill(im, x + 1, y + h - 2, w - 2, 1, LIP)
        fill(im, x + 1, y + 11, w - 2, 1, SH)
        FONT.draw(im, x + 3, y + 2, FONT.fit(MACHINE[n.rtype], w - 6), TEXT)
        slot(im, x + 2, y + 12, n.icon, fmt(n.amount) if n.depth == 0 else None)
        if n.alts[1] > 1:
            s = f'{n.alts[0]}/{n.alts[1]}'
            bx = x + 23
            button(im, bx, y + 15, 9, 11, icon=ARROW_L)
            FONT.draw(im, bx + 11, y + 17, s, TEXT)
            button(im, bx + 12 + FONT.width(s), y + 15, 9, 11, icon=ARROW_R)
        if selected:
            tools = ['stop'] + (['variant'] if n.tags else [])
            for i, t in enumerate(tools):
                button(im, x + w - 3 - (len(tools) - i) * 11, y + 15, 11, 11, icon=MINI[t])
    else:
        fill(im, x, y, w, h, sc)
        fill(im, x + 1, y + 1, w - 2, h - 2, hx('#bfc1cf'))
        fill(im, x + 1, y + 1, w - 2, 1, BODY)
        slot(im, x + 2, y + 2, n.icon)
        FONT.draw(im, x + 23, y + 7, FONT.fit(SUB[n.status], w - 26 - (12 if selected else 0)), MUTED)
        if selected:
            button(im, x + w - 13, y + 5, 11, 11, icon=MINI['expand'])
    if n.status not in ('CRAFTED', 'BASE'):
        chip(im, x + w - 6, y - 2, n.status)
    if selected:
        frame(im, x - 1, y - 1, w + 2, h + 2, V5)

def chip(im, x, y, status):
    fill(im, x, y, 7, 7, STATUS[status])
    frame(im, x, y, 7, 7, OUTL)
    im.alpha_composite(glyph(STATUS_ICON[status], {'w': WHITE}), (x + 1, y + 1))

def draw_node_compact(im, n, selected=False):
    sc = STATUS[n.status]
    fill(im, n.x, n.y, 18, 18, sc)
    fill(im, n.x + 1, n.y + 1, 16, 16, BODY if n.status == 'CRAFTED' else hx('#bfc1cf'))
    im.alpha_composite(n.icon, (n.x + 1, n.y + 1))
    FONT.draw(im, n.x + 18 - FONT.width(fmt(n.amount)), n.y + 10, fmt(n.amount), WHITE, shadow=True)
    if n.status == 'CRAFTED' and n.rtype:
        fill(im, n.x - 4, n.y - 4, 10, 10, OUTL)
        im.alpha_composite(badge(n.rtype), (n.x - 3, n.y - 3))
    if n.alts[1] > 1:
        fill(im, n.x + 14, n.y + 1, 3, 3, V4)
    if n.status not in ('CRAFTED', 'BASE'):
        chip(im, n.x + 13, n.y - 2, n.status)
    if selected:
        frame(im, n.x - 1, n.y - 1, 20, 20, V5)

def draw_graph(im, nodes, th, mode, area, selected=None, hot=()):
    ax, ay, aw, ah = area
    draw_edges(im, nodes, th, mode, set(hot), area)
    layer = Image.new('RGBA', im.size, (0, 0, 0, 0))
    first = next((n for n in nodes if n.gid == selected), None)
    for n in nodes:
        (draw_node_card if mode == 'cards' else draw_node_compact)(layer, n, n is first)
        if selected and n.gid == selected and n is not first:  # other copies of the selected item
            frame(layer, n.x - 1, n.y - 1, n.w + 2, n.h + 2, V4)
    clip = Image.new('L', im.size, 0)
    ImageDraw.Draw(clip).rectangle([ax, ay, ax + aw - 1, ay + ah - 1], fill=255)
    im.paste(layer, (0, 0), Image.composite(layer, Image.new('RGBA', im.size), clip).split()[3])

def minimap(im, nodes, area, th):
    ax, ay, aw, ah = area
    mw, mh = 70, 40
    mx, my = ax + aw - mw - 4, ay + ah - mh - 4
    real = nodes
    x0 = min(n.x for n in real); x1 = max(n.x + n.w for n in real)
    y0 = min(n.y for n in real); y1 = max(n.y + n.h for n in real)
    s = min((mw - 4) / (x1 - x0), (mh - 4) / (y1 - y0))
    ox = mx + 2 + ((mw - 4) - int((x1 - x0) * s)) // 2
    fill(im, mx - 1, my - 1, mw + 2, mh + 2, OUTL)
    fill(im, mx, my, mw, mh, hx('#1c1b26'))
    for n in real:
        fill(im, ox + int((n.x - x0) * s), my + 2 + int((n.y - y0) * s), max(2, int(n.w * s)), max(2, int(n.h * s)),
             STATUS[n.status])
    vx0 = max(mx, ox + int((ax - x0) * s)); vy0 = max(my, my + 2 + int((ay - y0) * s))
    vx1 = min(mx + mw, ox + int((ax + aw - x0) * s)); vy1 = min(my + mh, my + 2 + int((ay + ah - y0) * s))
    frame(im, vx0, vy0, vx1 - vx0, vy1 - vy0, WHITE)

# ---------------------------------------------------------------- JEI-style recipe preview (hover)
def tooltip_box(im, x, y, w, h):
    bg = (16, 0, 16, 240)
    fill(im, x + 1, y, w - 2, h, bg); fill(im, x, y + 1, w, h - 2, bg)
    for i in range(h - 2):
        t = i / max(1, h - 3)
        c = (int(0x50 + (0x28 - 0x50) * t), 0, int(0xff + (0x7f - 0xff) * t), 255)
        fill(im, x + 1, y + 1 + i, 1, 1, c); fill(im, x + w - 2, y + 1 + i, 1, 1, c)
    fill(im, x + 1, y + 1, w - 2, 1, (0x50, 0, 0xff, 255)); fill(im, x + 1, y + h - 2, w - 2, 1, (0x28, 0, 0x7f, 255))

PROGRESS = glyph(["...........dd.......", "...........ddd......", "dddddddddddddddd....", "dddddddddddddddddd..",
                  "dddddddddddddddd....", "...........ddd......", "...........dd......."], {'d': hx('#8b8b8b')})

def jei_slot(im, x, y, icon=None, count=None):
    """JEI draws vanilla-style slots on the recipe background."""
    fill(im, x, y, 18, 18, hx('#8b8b8b'))
    fill(im, x + 1, y + 1, 17, 17, WHITE)
    fill(im, x + 1, y + 1, 16, 16, hx('#8b8b8b'))
    fill(im, x, y, 17, 1, hx('#373737')); fill(im, x, y, 1, 17, hx('#373737'))
    fill(im, x + 1, y + 1, 16, 16, hx('#8b8b8b'))
    if icon:
        im.alpha_composite(icon, (x + 1, y + 1))
    if count:
        FONT.draw(im, x + 18 - FONT.width(count), y + 10, count, WHITE, shadow=True)

def jei_preview(im, x, y, title, lines, draw_recipe, rw, rh):
    """Hover popup: item + amount, then the recipe exactly as JEI shows it. In game this is JEI's own
    IRecipeLayoutDrawable, so every mod's machine looks like in JEI."""
    w = max(rw + 12, max(FONT.width(s) for s, _ in [(title, 0)] + lines) + 10)
    h = 16 + rh + 8 + len(lines) * 10 + 4
    tooltip_box(im, x, y, w, h)
    FONT.draw(im, x + 5, y + 5, title, WHITE, shadow=True)
    px, py = x + (w - rw) // 2, y + 16
    fill(im, px, py, rw, rh, hx('#c6c6c6'))         # JEI recipe background
    frame(im, px, py, rw, rh, hx('#555555'))
    fill(im, px + 1, py + 1, rw - 2, 1, WHITE); fill(im, px + 1, py + 1, 1, rh - 2, WHITE)
    draw_recipe(im, px, py)
    for i, (s, c) in enumerate(lines):
        FONT.draw(im, x + 5, py + rh + 5 + i * 10, s, c, shadow=True)

def inscriber_recipe(top, mid, bot, out):
    def draw(im, x, y):
        FONT.draw(im, x + 5, y + 4, 'Inscriber', hx('#404040'))
        jei_slot(im, x + 8, y + 15, top)
        jei_slot(im, x + 30, y + 33, mid)
        jei_slot(im, x + 8, y + 51, bot)
        im.alpha_composite(PROGRESS, (x + 54, y + 39))
        jei_slot(im, x + 82, y + 33, out)
        FONT.draw(im, x + 5, y + 72, 'Press stays', hx('#707070'))
    return draw, 108, 84

BOLT = glyph(["...yy", "..yy.", ".yy..", "yyyyy", "..yy.", ".yy..", "yy..."], {'y': hx('#f0c419')})

def charger_recipe(inp, out):
    def draw(im, x, y):
        FONT.draw(im, x + 5, y + 4, 'Charger', hx('#404040'))
        jei_slot(im, x + 8, y + 18, inp)
        im.alpha_composite(PROGRESS, (x + 32, y + 24))
        im.alpha_composite(BOLT, (x + 39, y + 15))
        jei_slot(im, x + 58, y + 18, out)
        FONT.draw(im, x + 5, y + 40, '1,600 AE', hx('#707070'))
    return draw, 84, 52

# ---------------------------------------------------------------- variant picker
def variant_popup(im, nodes, nid, title, icons):
    n = next(x for x in nodes if x.gid == nid)
    w = max(len(icons) * 18 + 8, FONT.width(title) + 8)
    x, y = n.x + n.w + 6, n.y - 6
    panel(im, x, y, w, 34)
    FONT.draw(im, x + 4, y + 3, title, TEXT)
    for i, ic in enumerate(icons):
        slot(im, x + 4 + i * 18, y + 13, ic)
    frame(im, x + 4, y + 13, 18, 18, V3)

# ---------------------------------------------------------------- screen
GW, GH = 480, 340  # 1080p at GUI scale 3 (640x360); the canvas grows/shrinks with the window
TB = 22

def wrap(s, maxw, lines=2):
    words, out, cur = s.replace('-', '- ').split(), [], ''
    for wd in words:
        t = cur + wd if cur.endswith('-') else (cur + ' ' + wd).strip()
        if FONT.width(t) <= maxw or not cur:
            cur = t
        else:
            out.append(cur)
            cur = wd
    out.append(cur)
    if len(out) > lines:
        out = out[:lines - 1] + [' '.join(out[lines - 1:])]
    return [FONT.fit(l, maxw) for l in out]

def screen(th_name, graph, mode, amount, raws, warns, patterns, selected=None, hot=(), blanks=23,
           overlay=None, show_minimap=False, toggles=(True, False)):
    th = THEMES[th_name]
    im = Image.new('RGBA', (TB + GW + 6, GH + 6), hx('#15151c'))
    ox = TB
    panel(im, 0, 4, TB + 2, 4 * 18 + 10)
    for i, (k, on) in enumerate([('patterns', toggles[0]), ('stock', toggles[1]), ('fit', False), ('zoom', mode == 'overview')]):
        button(im, 3, 8 + i * 18, 17, 17, icon=TOOL[k])
        if on:
            fill(im, 4, 8 + i * 18 + 15, 15, 1, V4)
    panel(im, ox, 0, GW, GH)
    FONT.draw(im, ox + 8, 6, 'Neural Planning Terminal', TEXT)
    area = (ox + 7, 19, 366, GH - 26)
    draw_canvas_bg(im, *area, th)
    gnodes, edges, target = graph()
    nodes = layout(build_tree(gnodes, edges, target), mode, area)
    draw_graph(im, nodes, th, mode, area, selected, hot)
    if show_minimap:
        minimap(im, nodes, area, th)
    sx = ox + 378
    FONT.draw(im, sx, 6, 'Target', TEXT)
    t = nodes[0]
    slot(im, sx, 18, t.icon)
    text_field(im, sx + 21, 21, 75, amount)
    FONT.draw(im, sx, 44, 'Plan', TEXT)
    ok = blanks >= patterns
    FONT.draw(im, sx + 2, 55, f'{patterns} patterns', TEXT)
    FONT.draw(im, sx + 2, 65, f'Blanks: {blanks}' + ('' if ok else f', {patterns - blanks} missing'),
              hx('#3f9d4f') if ok else STATUS['NO_RECIPE'])
    FONT.draw(im, sx, 82, 'Raw materials', TEXT)
    for i, (icon, need, have) in enumerate(raws[:5]):
        yy = 93 + i * 20
        slot(im, sx, yy, icon)
        FONT.draw(im, sx + 21, yy + 1, f'{fmt(need)} needed', TEXT)
        FONT.draw(im, sx + 21, yy + 10, f'Stock: {fmt(have)}', hx('#3f9d4f') if have >= need else STATUS['NO_RECIPE'])
    if len(raws) > 5:
        FONT.draw(im, sx + 2, 93 + 5 * 20, f'+{len(raws) - 5} more', MUTED)
    wy = 232
    FONT.draw(im, sx, wy - 11, 'Warnings', TEXT)
    if not warns:
        FONT.draw(im, sx + 2, wy, 'none', MUTED)
    for s in warns:
        lines = wrap(s, 87, 3)
        if wy + len(lines) * 9 > GH - 52:
            break
        im.alpha_composite(WARN, (sx, wy))
        for line in lines:
            FONT.draw(im, sx + 9, wy, line, TEXT)
            wy += 9
        wy += 2
    button(im, sx, GH - 48, 96, 14, 'Output: ME Network')
    lbl = f'Encode ({patterns})'
    if ok:
        button(im, sx, GH - 31, 96, 22, lbl, primary=True)
    else:
        fill(im, sx, GH - 31, 96, 22, LIP)
        fill(im, sx + 1, GH - 30, 94, 20, INSET)
        FONT.draw(im, sx + (96 - FONT.width(lbl)) // 2, GH - 23, lbl, MUTED)
    if overlay:
        overlay(im, nodes)
    return im

# ---------------------------------------------------------------- example plans (English names = game in English)
def npu_graph():
    nodes = [
        N('npu', 'Neural Processor', own('neural_processor'), 4, 'CRAFTED', 'inscriber'),
        N('ps', 'Printed Silicon', ae('item/printed_silicon'), 4, 'CRAFTED', 'inscriber'),
        N('pnc', 'Printed Neural Circuit', own('printed_neural_circuit'), 4, 'CRAFTED', 'inscriber'),
        N('red', 'Redstone Dust', mc('item/redstone'), 4, 'BASE'),
        N('sil', 'Silicon', ae('item/silicon'), 4, 'EXISTING_PATTERN'),
        N('chg', 'Charged Neural Crystal', own('charged_neural_crystal'), 4, 'CRAFTED', 'charger', (1, 2)),
        N('nc', 'Neural Crystal', own('neural_crystal'), 4, 'BASE'),
    ]
    edges = [dict(src='ps', dst='npu', amount=4), dict(src='pnc', dst='npu', amount=4), dict(src='red', dst='npu', amount=4),
             dict(src='sil', dst='ps', amount=4), dict(src='chg', dst='pnc', amount=4), dict(src='nc', dst='chg', amount=4)]
    return nodes, edges, 'npu'

def ma_icon():
    im = Image.new('RGBA', (16, 16), hx('#2b2a3a'))
    im.alpha_composite(ae('block/molecular_assembler_lights'))
    im.alpha_composite(ae('block/molecular_assembler'))
    return im

def ma_graph():
    water = tint(mc('block/water_still'), hx('#3f76e4'))
    nodes = [
        N('ma', 'Molecular Assembler', ma_icon(), 8, 'CRAFTED', 'crafting'),
        N('iron', 'Iron Ingot', mc('item/iron_ingot'), 32, 'BASE'),
        N('qg', 'Quartz Glass', ae('block/glass/quartz_glass_item'), 16, 'CRAFTED', 'crafting'),
        N('glass', 'Glass', mc('block/glass'), 20, 'STOPPED'),
        N('cd', 'Certus Quartz Dust', ae('item/certus_quartz_dust'), 16, 'CRAFTED', 'inscriber', (1, 2)),
        N('an', 'Annihilation Core', ae('item/annihilation_core'), 8, 'CRAFTED', 'crafting'),
        N('fo', 'Formation Core', ae('item/formation_core'), 8, 'CRAFTED', 'crafting'),
        N('nq', 'Nether Quartz', mc('item/quartz'), 24, 'BASE'),
        N('cc', 'Certus Quartz Crystal', ae('item/certus_quartz_crystal'), 40, 'BASE'),
        N('fd', 'Fluix Dust', ae('item/fluix_dust'), 16, 'CRAFTED', 'inscriber'),
        N('fc', 'Fluix Crystal', ae('item/fluix_crystal'), 16, 'CRAFTED', 'reaction', (1, 3)),
        N('water', 'Water', water, 1000, 'BASE', kind='fluid'),
        N('lp', 'Logic Processor', ae('item/logic_processor'), 16, 'CRAFTED', 'inscriber'),
        N('pl', 'Printed Logic Circuit', ae('item/printed_logic_processor'), 16, 'CRAFTED', 'inscriber'),
        N('gold', 'Gold Ingot', mc('item/gold_ingot'), 16, 'BASE'),
        N('ps', 'Printed Silicon', ae('item/printed_silicon'), 16, 'EXISTING_PATTERN'),
        N('red', 'Redstone Dust', mc('item/redstone'), 32, 'BASE'),
        N('ct', 'Crafting Table', mc('block/crafting_table_front'), 8, 'CRAFTED', 'crafting', tags=True),
        N('pk', 'Oak Planks', mc('block/oak_planks'), 32, 'FROM_STOCK'),
    ]
    E = lambda s, d, a, k='item': dict(src=s, dst=d, amount=a, kind=k)
    edges = [E('iron', 'ma', 32), E('qg', 'ma', 16), E('an', 'ma', 8), E('fo', 'ma', 8), E('ct', 'ma', 8),
             E('glass', 'qg', 20), E('cd', 'qg', 16), E('cc', 'cd', 16),
             E('nq', 'an', 8), E('fd', 'an', 8), E('lp', 'an', 8),
             E('cc', 'fo', 8), E('fd', 'fo', 8), E('lp', 'fo', 8),
             E('fc', 'fd', 16), E('cc', 'fc', 16), E('red', 'fc', 16), E('nq', 'fc', 16), E('water', 'fc', 1000, 'fluid'),
             E('pl', 'lp', 16), E('ps', 'lp', 16), E('red', 'lp', 16), E('gold', 'pl', 16),
             E('pk', 'ct', 32)]
    return nodes, edges, 'ma'

# ---------------------------------------------------------------- legend
SUB = {'BASE': 'Raw material', 'EXISTING_PATTERN': 'Has pattern', 'FROM_STOCK': 'In stock',
       'STOPPED': 'Stopped', 'NO_RECIPE': 'No recipe'}

def legend():
    im = Image.new('RGBA', (340, 230), BODY)
    panel(im, 0, 0, 340, 230)
    FONT.draw(im, 8, 6, 'Legend', TEXT)
    y = 20
    demo = [('CRAFTED', 'crafted - becomes a pattern'), ('BASE', 'raw material, not expanded'),
            ('EXISTING_PATTERN', 'pattern already in network'), ('FROM_STOCK', 'enough in storage'),
            ('STOPPED', 'stopped by player'), ('NO_RECIPE', 'no usable recipe')]
    for st, desc in demo:
        n = N('x', 'Example', own('neural_crystal'), 4, st, 'charger', (1, 2) if st == 'CRAFTED' else (1, 1))
        n.x, n.y, n.w, n.h = 8, y + 2, 96, 32 if st == 'CRAFTED' else 22
        draw_node_card(im, n)
        n2 = N('x', '', own('neural_crystal'), 4, st, alts=n.alts)
        n2.x, n2.y = 112, y + 2
        draw_node_compact(im, n2)
        FONT.draw(im, 136, y + 7, desc, TEXT)
        y += 36 if st == 'CRAFTED' else 26
    y += 2
    for i, (k, lbl) in enumerate([('item', 'Item'), ('fluid', 'Fluid'), ('gas', 'Gas (AppMek)')]):
        c = KIND[k] or OUTL
        fill(im, 8 + i * 100, y + 4, 22, 1, c)
        for j in range(3):
            fill(im, 30 + i * 100 - j, y + 4 - j, 1, 2 * j + 1, c)
        FONT.draw(im, 34 + i * 100, y, lbl, TEXT)
    return im

# ---------------------------------------------------------------- output
def up(im, s):
    return im.resize((im.width * s, im.height * s), Image.NEAREST)

def main():
    global FONT
    FONT = Font()
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    npu_raws = [(own('neural_crystal'), 4, 0), (mc('item/redstone'), 4, 312)]

    def npu_hover(im, nodes):
        n = next(x for x in nodes if x.gid == 'chg')
        draw, rw, rh = charger_recipe(own('neural_crystal'), own('charged_neural_crystal'))
        jei_preview(im, n.x + n.w + 8, n.y - 20, 'Charged Neural Crystal',
                    [('4 needed - 4 crafts', hx('#aaaaaa')), ('Recipe 1/2: Charger', hx('#aaaaaa')),
                     ('< > switch: Reaction Chamber', V5)], draw, rw, rh)

    a = screen('dark', npu_graph, 'cards', '4', npu_raws, [], 4, selected='chg', hot=('chg',), overlay=npu_hover)
    a_plain = screen('dark', npu_graph, 'cards', '4', npu_raws, [], 4, selected='chg', hot=('chg',))
    b = screen('light', npu_graph, 'cards', '4', npu_raws, [], 4, selected='chg', hot=('chg',))
    ma_raws = [(mc('item/iron_ingot'), 32, 640), (ae('item/certus_quartz_crystal'), 40, 12), (mc('item/redstone'), 32, 312),
               (mc('item/gold_ingot'), 16, 90), (mc('item/quartz'), 24, 64), (tint(mc('block/water_still'), hx('#3f76e4')), 1000, 0)]
    ma_warn = ['Cycle skipped: Fluix Dust from Fluix Crystal']
    planks = lambda im, nodes: variant_popup(im, nodes, 'ct', 'Variant: Planks',
                                             [mc(f'block/{w}_planks') for w in ('oak', 'spruce', 'birch', 'dark_oak')])
    an_graph = lambda: ma_graph()[:2] + ('an',)
    an_raws = [(mc('item/quartz'), 16, 64), (ae('item/certus_quartz_crystal'), 8, 12), (mc('item/redstone'), 16, 312),
               (mc('item/gold_ingot'), 8, 90), (tint(mc('block/water_still'), hx('#3f76e4')), 500, 0)]
    c = screen('dark', an_graph, 'overview', '8', an_raws, [], 5, selected='red', hot=('red',))
    d = screen('dark', ma_graph, 'overview', '8', ma_raws, ma_warn, 11, show_minimap=True, blanks=8, toggles=(True, True))
    e = screen('dark', an_graph, 'cards', '8', an_raws, [], 5, selected='fc', hot=('fc',), show_minimap=True)
    up(a, 3).save(OUT_DIR / 'm4v3_a_hover_jei.png')
    up(c, 3).save(OUT_DIR / 'm4v3_c_overview.png')
    up(d, 3).save(OUT_DIR / 'm4v3_d_large_overview.png')
    up(e, 3).save(OUT_DIR / 'm4v3_e_cards_pan.png')
    up(legend(), 3).save(OUT_DIR / 'm4v3_legend.png')
    ref_t = Image.open(ROOT / 'art/ref/ae2gui/terminal.png').convert('RGBA').crop((0, 0, 195, 170))
    sheet = Image.new('RGBA', ((a.width * 2 + 30) * 2, (a.height + 240 + 30) * 2), hx('#2a2a33'))
    sheet.alpha_composite(up(a_plain, 2), (10, 10))
    sheet.alpha_composite(up(b, 2), (a.width * 2 + 40, 10))
    sheet.alpha_composite(up(ref_t, 2), (10, a.height * 2 + 40))
    sheet.alpha_composite(up(legend(), 2), (10 + 195 * 2 + 30, a.height * 2 + 40))
    sheet.save(OUT_DIR / 'm4v3_compare_ae2.png')
    print('ok')

if __name__ == '__main__':
    main()
