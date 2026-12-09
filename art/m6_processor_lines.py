"""Varianten der roten Linien auf dem Neural Processor (alle laufen von oben links nach unten rechts).
python -I art/m6_processor_lines.py <neural_processor.png> <out_dir>"""
import sys, os
from PIL import Image, ImageDraw

DARK, MID, BRIGHT, HOT = (0xaa,0x21,0x2b), (0xc2,0x2e,0x33), (0xd8,0x3c,0x3a), (0xff,0x6e,0x5e)
REDS = {(0xaa,0x21,0x2b),(0xd8,0x3c,0x3a)}
# Innenfläche der Oberseite pro Zeile (x von..bis), Zeilen 2..6
FACE = {2:(9,10),3:(7,11),4:(5,12),5:(3,13),6:(1,14)}
STARTS = [(9,2),(7,3),(5,4),(3,5),(1,6)]   # erste Pixel an der oberen linken Kante

def inside(x,y): return y in FACE and FACE[y][0] <= x <= FACE[y][1]

def clean(src):
    im = src.copy(); px = im.load()
    for y,(a,b) in FACE.items():
        for x in range(a,b+1):
            if px[x,y][:3] in REDS:
                # durch dunkles Flächengrau ersetzen, im Wechsel wie das Original
                px[x,y] = (0x19,0x1b,0x26,255) if (x+y)%2 else (0x22,0x24,0x33,255)
    return im

def put(px,x,y,c):
    if inside(x,y): px[x,y] = c+(255,)

def diag(x,y,n):            # 45 Grad
    return [(x+i,y+i) for i in range(n)]
def iso(x,y,n):             # Iso-Achse: 2 nach rechts, 1 nach unten
    return [(x+i,y+i//2) for i in range(n)]
def stair(x,y,n):           # Treppe: rechts, runter, rechts, runter
    return [(x+(i+1)//2,y+i//2) for i in range(n)]

def ramp(pts, tip=False):
    out=[]; n=len(pts)
    for i,p in enumerate(pts):
        c = DARK if i < n/2 else BRIGHT
        if tip and i == n-1: c = HOT
        out.append((p,c))
    return out

def V_original(px,base): pass  # unverändert

def V_full(px,_):
    for (x,y) in STARTS[:4]:
        n = 7-y
        for p,c in ramp(diag(x,y,n)): put(px,*p,c)

def V_iso(px,_):
    for (x,y) in [(9,2),(6,3),(3,5)]:
        for p,c in ramp(iso(x,y,9)): put(px,*p,c)

def V_dashed(px,_):
    for (x,y) in STARTS[:4]:
        for i,p in enumerate(diag(x,y,7-y)):
            if i%3 != 2: put(px,*p,DARK if i<2 else BRIGHT)

def V_vias(px,_):
    for (x,y),n in zip(STARTS[:4],(4,3,3,2)):
        pts = diag(x,y,n)
        for p,c in ramp(pts,tip=True): put(px,*p,c)

def V_band(px,_):
    for (x,y) in [(7,3),(8,3)]:
        for p,c in ramp(diag(x,y,4)): put(px,*p,c)
    for p,c in ramp(diag(3,5,2)): put(px,*p,c)
    for p,c in ramp(diag(10,2,2)): put(px,*p,c)

def V_stair(px,_):
    for (x,y) in [(9,2),(6,3),(3,5)]:
        for p,c in ramp(stair(x,y,7)): put(px,*p,c)

def V_ticks(px,_):
    for (x,y) in [(9,2),(7,3),(10,4),(5,4),(8,5),(11,5),(3,5),(6,6)]:
        put(px,x,y,DARK); put(px,x+1,y+1,BRIGHT)

def V_fan(px,_):
    for (x,y),n in zip(STARTS[:4],(2,3,3,2)):
        for p,c in ramp(diag(x,y,n)): put(px,*p,c)
    for p,c in ramp(iso(9,2,6),tip=True): put(px,*p,c)

def V_converge(px,_):
    # Linien enden alle nahe am selben Punkt unten rechts (Fokus)
    for (x,y) in [(9,2),(7,3),(5,4)]:
        for p,c in ramp(diag(x,y,7-y)): put(px,*p,c)
    put(px,13,6,HOT)

VARIANTS = [("A Original",V_original),("B Volle Diagonalen",V_full),("C Iso-Bahnen",V_iso),
            ("D Gestrichelt",V_dashed),("E Mit Leuchtspitze",V_vias),("F Doppelband",V_band),
            ("G Treppe",V_stair),("H Kurze Striche",V_ticks),("I Gestaffelt",V_fan),("J Zusammenlaufend",V_converge)]

src = Image.open(sys.argv[1]).convert('RGBA'); out_dir = sys.argv[2]; os.makedirs(out_dir,exist_ok=True)
S=12; cell=16*S+40; cols=5; rows=(len(VARIANTS)+cols-1)//cols
sheet = Image.new('RGBA',(cols*cell+10, rows*(cell+70)+10),(198,198,198,255)); d=ImageDraw.Draw(sheet)
for k,(name,fn) in enumerate(VARIANTS):
    im = src.copy() if fn is V_original else clean(src)
    fn(im.load(),src); im.save(os.path.join(out_dir,'proc_'+name[0]+'.png'))
    cx=10+(k%cols)*cell; cy=10+(k//cols)*(cell+70)
    d.rectangle([cx,cy,cx+16*S+20,cy+16*S+20],fill=(139,139,139,255))
    big=im.resize((16*S,16*S),Image.NEAREST); sheet.paste(big,(cx+10,cy+10),big)
    for m,ox in ((1,0),(2,24),(3,64)):
        sm=im.resize((16*m,16*m),Image.NEAREST); sheet.paste(sm,(cx+ox,cy+16*S+24),sm)
    d.text((cx+120,cy+16*S+34),name,fill=(20,20,20,255))
sheet.save(os.path.join(out_dir,'m6_processor_lines.png'))
