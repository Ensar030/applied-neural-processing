"""Neural Processor Press: Gravur-Varianten statt des Dreiecks.
python -I art/m6_press_patterns.py <neural_processor_press.png> <out_dir>"""
import sys, os, random
from PIL import Image, ImageDraw

def hx(s): return tuple(int(s[i:i+2],16) for i in (0,2,4))+(255,)
ENG, ENG2, LIP = hx('413f54'), hx('696d88'), hx('f2f2f2')
FACE = {'c':hx('dedfe3'),'e':hx('cbccd4'),'b':hx('f2f2f2'),'f':hx('adb0c4')}
X0, Y0 = 4, 3          # Gravurfeld 8 breit, 7 hoch (x 4..11, y 3..9)

# '#' tiefe Gravur, '+' flache Gravur
P = {
"B Leiterbahnen": [
 "#+......",
 ".#..#+..",
 "..#..#..",
 "#..#..#.",
 ".#..#..#",
 "..#..#.+",
 "...+..#.",],
"C Neuron": [
 "#.....#.",
 ".#...#..",
 "..+##...",
 "..####..",
 "...##+..",
 "..#...#.",
 ".#.....#",],
"D Kern mit vier Bahnen": [
 "#.#.....",
 ".#.#....",
 "..####..",
 "..#..#..",
 "..####..",
 "....#.#.",
 ".....#.#",],
"E Kern mit Bahnen": [
 "#.......",
 ".#......",
 "..####..",
 "..#..#..",
 "..####..",
 "......#.",
 ".......#",],
"F Stufenpyramide": [
 "...##...",
 "..#..#..",
 "..####..",
 ".#.##.#.",
 ".######.",
 "#.#..#.#",
 "########",],
"G Zwei Knoten": [
 "###.....",
 "#.#.....",
 "####....",
 "...#....",
 "....####",
 ".....#.#",
 ".....###",],
"H Verzweigung": [
 "#.......",
 ".#..#...",
 "..##....",
 "...#..#.",
 "....##..",
 "#....#..",
 ".#....#.",],
}

def speckle(im, seed=7):
    """leichte Metallmaserung auf der Plattenfläche wie bei AE2-Pressen"""
    r = random.Random(seed); px = im.load()
    for y in range(Y0, Y0+7):
        for x in range(X0, X0+8):
            if px[x,y] == FACE['c']:
                v = r.random()
                if v < .22: px[x,y] = FACE['e']
                elif v < .30: px[x,y] = FACE['b']

def engrave(im, grid):
    px = im.load()
    for j,row in enumerate(grid):
        for i,ch in enumerate(row):
            if ch == '.': continue
            px[X0+i,Y0+j] = ENG if ch == '#' else ENG2
    # heller Lichtrand unter/rechts der Gravur
    for j,row in enumerate(grid):
        for i,ch in enumerate(row):
            if ch != '#': continue
            for dx,dy in ((1,1),):
                x,y = i+dx, j+dy
                if 0<=x<8 and 0<=y<7 and grid[y][x]=='.': px[X0+x,Y0+y] = LIP

def blank(src):
    im = src.copy(); px = im.load()
    for y in range(Y0, Y0+7):
        for x in range(X0, X0+8):
            px[x,y] = FACE['c']
    return im

src = Image.open(sys.argv[1]).convert('RGBA'); od = sys.argv[2]; os.makedirs(od, exist_ok=True)
items = [("A Aktuell", src.copy())]
for name, g in P.items():
    assert len(g)==7 and all(len(r)==8 for r in g), name
    im = blank(src); speckle(im); engrave(im, g); items.append((name, im))
    im.save(os.path.join(od, 'press_'+name[0]+'.png'))
S=12; cw=16*S+40; cols=4; rows=(len(items)+cols-1)//cols
sh = Image.new('RGBA',(cols*cw+10, rows*(cw+40)+10),(198,198,198,255)); d=ImageDraw.Draw(sh)
for k,(name,im) in enumerate(items):
    x=10+(k%cols)*cw; y=10+(k//cols)*(cw+40)
    d.rectangle([x,y,x+16*S+20,y+16*S+20],fill=(139,139,139,255))
    b=im.resize((16*S,16*S),Image.NEAREST); sh.paste(b,(x+10,y+10),b)
    for m,ox in ((1,0),(2,24),(3,64)):
        s=im.resize((16*m,16*m),Image.NEAREST); sh.paste(s,(x+ox,y+16*S+24),s)
    d.text((x+120,y+16*S+34),name,fill=(20,20,20,255))
sh.save(os.path.join(od,'m6_press_patterns.png'))
