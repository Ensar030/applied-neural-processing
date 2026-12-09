"""Red status light of the Synapse Bus (more than one Neural Cortex on the network). Own pixels, AE2 indicator layout."""
import sys
from PIL import Image, ImageDraw
out_tex, out_sheet, ref = sys.argv[1], sys.argv[2], sys.argv[3]
HI, LO = (255, 92, 76, 255), (196, 44, 36, 255)
tex = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
for i in range(16):
    tex.putpixel((7, i), HI); tex.putpixel((8, i), LO)
    tex.putpixel((i, 7), HI); tex.putpixel((i, 8), LO)
tex.putpixel((7, 8), HI)
tex.save(out_tex)

# review sheet: indicator crop (6..10) as it sits on the bus, next to AE2's green has-channel light (tinted)
def crop(img, tint=None):
    c = img.crop((6, 6, 10, 10)).convert('RGBA')
    if tint:
        px = c.load()
        for y in range(4):
            for x in range(4):
                r, g, b, a = px[x, y]
                px[x, y] = (r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255, a)
    return c
green = Image.open(ref).convert('RGBA')
sheet = Image.new('RGB', (560, 260), (40, 40, 48))
d = ImageDraw.Draw(sheet)
sheet.paste(tex.resize((192, 192), Image.NEAREST), (20, 40), tex.resize((192, 192), Image.NEAREST))
d.text((20, 16), 'synapse_bus_conflict.png (16x16, x12)', fill=(230, 230, 230))
for i, (img, label) in enumerate([(crop(green, (90, 220, 120)), 'AE2 channel (tinted)'), (crop(tex), 'conflict (new)')]):
    x = 250 + i * 150
    big = Image.new('RGBA', (4, 4), (60, 62, 74, 255)); big.alpha_composite(img)
    sheet.paste(big.resize((112, 112), Image.NEAREST), (x, 60))
    d.text((x, 186), label, fill=(230, 230, 230))
d.text((250, 16), 'light on the bus (4x4 px, x28)', fill=(230, 230, 230))
sheet.save(out_sheet)
