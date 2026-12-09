"""Contact sheet: our drafts enlarged next to AE2 originals, plus 1x/2x on light and dark backgrounds."""
import sys, os
from PIL import Image, ImageDraw, ImageFont

def load(p):
    im = Image.open(p).convert('RGBA')
    return im.crop((0, 0, 16, 16))

def main(draft_dir, ae2_dir, pairs, out):
    S = 12
    cell = 16 * S
    pad = 16
    font = ImageFont.load_default()
    rows = len(pairs)
    W = pad + (cell + pad) * 2 + 260
    H = pad + rows * (cell + pad + 14)
    sheet = Image.new('RGBA', (W, H), (40, 40, 46, 255))
    d = ImageDraw.Draw(sheet)
    for r, (ours, ref) in enumerate(pairs):
        y = pad + r * (cell + pad + 14)
        for c, (path, label) in enumerate(((os.path.join(draft_dir, ours + '.png'), ours), (os.path.join(ae2_dir, ref + '.png'), 'AE2: ' + ref))):
            x = pad + c * (cell + pad)
            bg = Image.new('RGBA', (cell, cell), (139, 139, 139, 255))
            bg.alpha_composite(load(path).resize((cell, cell), Image.NEAREST))
            sheet.paste(bg, (x, y + 14))
            d.text((x, y), label, fill=(230, 230, 230, 255), font=font)
        # 1x/2x on inventory-grey and dark
        x0 = pad + 2 * (cell + pad)
        for i, (bgc, scale) in enumerate((((139, 139, 139), 1), ((139, 139, 139), 2), ((30, 30, 36), 2), ((198, 198, 198), 3))):
            sz = 16 * scale
            bx = x0 + i * 62
            box = Image.new('RGBA', (sz + 8, sz + 8), bgc + (255,))
            box.alpha_composite(load(os.path.join(draft_dir, ours + '.png')).resize((sz, sz), Image.NEAREST), (4, 4))
            sheet.paste(box, (bx, y + 14))
    sheet.save(out)

if __name__ == '__main__':
    pairs = [tuple(p.split(':')) for p in sys.argv[4:]]
    main(sys.argv[1], sys.argv[2], pairs, sys.argv[3])
