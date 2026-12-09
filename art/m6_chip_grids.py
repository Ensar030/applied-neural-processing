"""Neural Processor and Printed Neural Circuit, hand-drawn pixel grids in the style of AE2's processors (chip seen
from above-front, leg band along the lower-left edge, drips on the right) but with own details: a violet neuron core
with red synapse dots instead of AE2's dot rows. These grids are written into Affinity (art/affinity/*.af) and
exported from there."""
PAL = {
    'O': '0d0d14', '1': '191b26', '2': '222433', '3': '2c3142', '4': '35424f', '5': '444d57', '6': '58666b',
    'r': 'aa212b', 'R': 'd83c3a',
    'a': '2b1c4d', 'b': '46307f', 'c': '6c4bbd', 'd': '9a74ec', 'e': 'c9adff', 'f': 'efe4ff',
}
# black top face, violet rim along both lower edges, violet feet hanging straight down (user, 2026-12-09)
PROCESSOR = [
    "................",
    "........OO......",
    "......OO21O.....",
    "....OO12R12O....",
    "..OO2R2r212RO...",
    ".O21R2r2r2R212O.",
    ".O2122rRr22122O.",
    ".cO3222r322332O.",
    ".cdO33343433OOc.",
    "..cdO34433OOcd..",
    "...cdO343OOcdc..",
    "....cdOOOcdc.e..",
    ".....cdbdc.e.e..",
    "......bb.e.e....",
    ".........e......",
    "................",
]
PRINTED = [
    "................",
    "................",
    "........bb......",
    "......bbccb.....",
    "....bbcdccdb....",
    "..bbcdcccdccb...",
    ".bccdcceecdccb..",
    ".bcdccefedcdccb.",
    ".acbcdceddccdeb.",
    "..acbcdddcceab..",
    "...acbefdcab.e..",
    "....acbdcab.f...",
    ".....acbca.e....",
    "......aa.d......",
    "................",
    "................",
]
GRIDS = {'neural_processor': PROCESSOR, 'printed_neural_circuit': PRINTED}


def rgba(ch):
    if ch == '.':
        return (0, 0, 0, 0)
    h = PAL[ch]
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


if __name__ == '__main__':
    import sys
    from PIL import Image
    for name, g in GRIDS.items():
        assert len(g) == 16 and all(len(r) == 16 for r in g), name
        im = Image.new('RGBA', (16, 16))
        for y, row in enumerate(g):
            for x, ch in enumerate(row):
                im.putpixel((x, y), rgba(ch))
        im.save(f'{sys.argv[1]}/{name}.png')
