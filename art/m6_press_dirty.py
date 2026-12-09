"""Neural Processor Press im 'unsauberen' AE2-Pressenstil, Dreieck bleibt.
Eigene Pixel (zufällig, fester Seed), nur die Grau-Palette entspricht dem AE2-Stil.
python -I art/m6_press_dirty.py <out_dir> [ae2_dir für Vergleich] -> press_dirty_<seed>.png + Bogen"""
import sys, os, random
from PIL import Image, ImageDraw

def hx(s): return tuple(int(s[i:i+2],16) for i in (0,2,4))+(255,)
OUT_A, OUT_B = hx('4d4d67'), hx('413f54')                 # Umriss, zwei Töne
F, E, D, C, G = hx('f2f2f2'), hx('dedfe3'), hx('cbccd4'), hx('adb0c4'), hx('9a9fb4')
H, I = hx('878fa5'), hx('696d88')
TRI = [(7,4),(8,4),(6,5),(9,5),(5,6),(10,6),(4,7),(11,7)] + [(x,8) for x in range(4,12)]
TRI_IN = [(7,5),(8,5),(6,6),(7,6),(8,6),(9,6),(5,7),(6,7),(7,7),(8,7),(9,7),(10,7)]

def make(seed):
    r = random.Random(seed)
    im = Image.new('RGBA',(16,16)); px = im.load()
    def pick(*w):
        cols, ws = zip(*w); return r.choices(cols, ws)[0]
    # Umriss: oben/links eher hell-dunkel, rechts/unten eher dunkel, unregelmäßig gemischt
    for x in range(3,13):
        px[x,2]  = pick((OUT_A,7),(OUT_B,3))
        px[x,13] = pick((OUT_A,3),(OUT_B,7))
    for y in range(3,13):
        px[2,y]  = pick((OUT_A,8),(OUT_B,2)) if y < 9 else pick((OUT_A,4),(OUT_B,6))
        px[13,y] = pick((OUT_A,2),(OUT_B,8))
    # Fläche: fleckig, Flecken in 2er-Klumpen
    patch = {}
    for by in range(3,10,2):
        for bx in range(3,13,2):
            patch[(bx,by)] = pick((E,4),(D,3),(C,3),(G,1))
    for y in range(3,10):
        for x in range(3,13):
            base = patch[(x - (x-3)%2, y - (y-3)%2)]
            px[x,y] = base if r.random() < .55 else pick((E,4),(D,3),(C,3),(G,1))
    # oberste Reihe heller, ein paar Glanzpixel nahe den Ecken
    for x in range(3,13):
        px[x,3] = pick((E,5),(D,3),(C,2))
    for p in ((3,4),(12,4),(3,9),(12,9)):
        if r.random() < .75: px[p] = F
    # Vorderkante
    for x in range(3,13):
        px[x,10] = pick((E,6),(D,3),(C,1))
        px[x,11] = pick((H,7),(I,3))
        px[x,12] = pick((I,8),(H,2))
    # Dreieck: Innenfläche etwas vertieft (dunkler), Linie aus zwei dunklen Tönen, vereinzelt abgenutzt
    for p in TRI_IN:
        px[p] = pick((C,5),(G,3),(D,2))
    for p in TRI:
        px[p] = pick((OUT_B,6),(OUT_A,3),(I,1))
    return im

if __name__ == '__main__':
    od = sys.argv[1]; os.makedirs(od, exist_ok=True)
    seeds = [3, 11, 27, 42, 58, 91]
    items = []
    if len(sys.argv) > 2:
        cur = os.path.join('src/main/resources/assets/aenpu/textures/item/neural_processor_press.png')
        items.append(('Aktuell', Image.open(cur).convert('RGBA')))
    for s in seeds:
        im = make(s); im.save(os.path.join(od, f'press_dirty_{s}.png')); items.append((f'Seed {s}', im))
    if len(sys.argv) > 2:
        for f in ('silicon_press.png','logic_processor_press.png'):
            items.append(('AE2 '+f.split('_')[0]+' (Vorbild)', Image.open(os.path.join(sys.argv[2],f)).convert('RGBA')))
    S=12; cw=16*S+40; cols=3; rows=(len(items)+cols-1)//cols
    sh = Image.new('RGBA',(cols*cw+10, rows*(cw+40)+10),(198,198,198,255)); d=ImageDraw.Draw(sh)
    for k,(name,im) in enumerate(items):
        x=10+(k%cols)*cw; y=10+(k//cols)*(cw+40)
        d.rectangle([x,y,x+16*S+20,y+16*S+20],fill=(139,139,139,255))
        b=im.resize((16*S,16*S),Image.NEAREST); sh.paste(b,(x+10,y+10),b)
        for m,ox in ((1,0),(2,24),(3,64)):
            s_=im.resize((16*m,16*m),Image.NEAREST); sh.paste(s_,(x+ox,y+16*S+24),s_)
        d.text((x+120,y+16*S+34),name,fill=(20,20,20,255))
    sh.save(os.path.join(od,'m6_press_dirty.png'))
