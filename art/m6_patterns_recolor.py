"""Neural Patterns: AE2 blank_pattern / processing_pattern umgefärbt (AE2-Grafik, CC BY-NC-SA 3.0).
python -I art/m6_patterns_recolor.py <ae2 texture dir> <out_dir> [sheet.png]
Schreibt blank_neural_pattern_<v>.png und neural_pattern_<v>.png pro Variante v (dark, light)."""
import sys, os
from PIL import Image, ImageDraw

def hx(s): return tuple(int(s[i:i+2],16) for i in (0,2,4))

BODY = {  # AE2-Farbe -> (dunkle Variante, helle Variante)
 'f2f2f2':('3b4256','f2f0f8'), 'dedfe3':('2f3445','dedbe8'), 'cbccd4':('262a39','cac6d8'),
 'adb0c4':('1f2230','ada6c6'), '9a9fb4':('1a1c27','9a92b8'), '878fa5':('15161f','877ea8'),
 '696d88':('2b1c4d','6a5f8e'), '4d4d67':('1c1430','4a3d6e'), '413f54':('0d0d14','3a2668'),
 '7da9d2':('5a3e9e','6c4bbd'), '9cd3ff':('8460d4','9a74ec'), 'daffff':('c9adff','efe4ff'),
}
LINES = {  # Linienfarbe in processing_pattern -> (weiß, rot)
 '915dcd':('cfd0dc','aa212b'), 'd878da':('ffffff','d83c3a'),
}

def build(ae2):
    blank = Image.open(os.path.join(ae2,'blank_pattern.png')).convert('RGBA')
    proc  = Image.open(os.path.join(ae2,'processing_pattern.png')).convert('RGBA')
    out = {}
    for vi,v in enumerate(('dark','light')):
        for li,name in enumerate(('blank_neural_pattern','neural_pattern')):
            im = Image.new('RGBA',(16,16)); px=im.load()
            for y in range(16):
                for x in range(16):
                    p = proc.getpixel((x,y))
                    if p[3]==0: continue
                    k='%02x%02x%02x'%p[:3]
                    if blank.getpixel((x,y)) != p and k in LINES:   # Linienpixel
                        px[x,y] = hx(LINES[k][li])+(255,)
                    else:
                        px[x,y] = hx(BODY[k][vi])+(p[3],)
            out[(name,v)] = im
    return out

if __name__ == '__main__':
    ae2, od = sys.argv[1], sys.argv[2]; os.makedirs(od, exist_ok=True)
    res = build(ae2)
    for (n,v),im in res.items(): im.save(os.path.join(od,f'{n}_{v}.png'))
    if len(sys.argv) > 3:
        S=12; cw=16*S+30
        sh = Image.new('RGBA',(cw*4+20,16*S+90),(198,198,198,255)); d=ImageDraw.Draw(sh)
        order=[('blank_neural_pattern','dark'),('neural_pattern','dark'),('blank_neural_pattern','light'),('neural_pattern','light')]
        labels=['A1 dunkel, leer','A2 dunkel, beschrieben','B1 hell, leer','B2 hell, beschrieben']
        for i,(key,lab) in enumerate(zip(order,labels)):
            im=res[key]; x=10+i*cw
            d.rectangle([x,10,x+16*S+20,30+16*S],fill=(139,139,139,255))
            b=im.resize((16*S,16*S),Image.NEAREST); sh.paste(b,(x+10,20),b)
            for m,ox in ((1,0),(2,24),(3,64)):
                s=im.resize((16*m,16*m),Image.NEAREST); sh.paste(s,(x+ox,40+16*S),s)
            d.text((x+120,50+16*S),lab,fill=(20,20,20,255))
        sh.save(sys.argv[3])
