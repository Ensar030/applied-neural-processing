"""User decision 2026-12-09: Neural Processor and Printed Neural Circuit are ExtendedAE's concurrent processor
textures (concurrent_processor.png, concurrent_processor_print.png) with only the colours changed: the teal ramp
becomes the darker violet of the Neural Crystal; dark body and red lights stay.
ExtendedAE is LGPL-3.0 (GlodBlock); the recoloured files stay under LGPL-3.0.
usage: m6_items_recolor.py <dir with the two ExtendedAE PNGs> <out dir>"""
import sys
from PIL import Image

TEAL_TO_VIOLET = {  # by brightness, darkest first; Neural Crystal ramp 2b1c4d 46307f 6c4bbd 9a74ec c9adff
    '035256': '2b1c4d', '036674': '3a2668', '038383': '46307f', '039b8f': '5a3e9e', '03b99a': '6c4bbd',
    '3fd49d': '8460d4', '65e883': '9a74ec', 'b6f88d': 'c9adff', 'f4ffb5': 'efe4ff',
}


def recolor(src):
    im = Image.open(src).convert('RGBA')
    px = im.load()
    for y in range(im.size[1]):
        for x in range(im.size[0]):
            r, g, b, a = px[x, y]
            new = TEAL_TO_VIOLET.get('%02x%02x%02x' % (r, g, b))
            if a and new:
                px[x, y] = (int(new[0:2], 16), int(new[2:4], 16), int(new[4:6], 16), a)
    return im


if __name__ == '__main__':
    src, out = sys.argv[1], sys.argv[2]
    recolor(f'{src}/concurrent_processor.png').save(f'{out}/neural_processor.png')
    recolor(f'{src}/concurrent_processor_print.png').save(f'{out}/printed_neural_circuit.png')
