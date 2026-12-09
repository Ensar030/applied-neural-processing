"""Neural Processor, Variante E mit Laufanimation in den roten Linien.
python -I art/m6_processor_anim.py <neural_processor.png (aktuell)> <out_dir>
Schreibt neural_processor.png (Frame-Streifen), neural_processor.png.mcmeta, Vorschau-GIF und Frame-Bogen."""
import sys, os, json
from PIL import Image, ImageDraw

REDS = {(0xaa,0x21,0x2b),(0xd8,0x3c,0x3a)}
FACE = {2:(9,10),3:(7,11),4:(5,12),5:(3,13),6:(1,14)}
LINES = [((9,2),4),((7,3),3),((5,4),3),((3,5),2)]     # Variante E: Start oben links, Länge

DIM   = (0x55,0x14,0x1e)                               # alles aus
LIT   = {'dark':(0xc0,0x2a,0x31), 'bright':(0xf0,0x4a,0x42), 'tip':(0xff,0x8c,0x74)}
TRAIL = {'dark':(0x86,0x1c,0x26), 'bright':(0xa8,0x26,0x2c), 'tip':(0xc8,0x3a,0x38)}
STEP_TICKS, REST_TICKS = 3, 24

def clean(src):
    im = src.copy(); px = im.load()
    for y,(a,b) in FACE.items():
        for x in range(a,b+1):
            if px[x,y][:3] in REDS:
                px[x,y] = (0x19,0x1b,0x26,255) if (x+y)%2 else (0x22,0x24,0x33,255)
    return im

def pixels():   # (x,y,index,role)
    for (x,y),n in LINES:
        for i in range(n):
            role = 'tip' if i == n-1 else ('dark' if i < n/2 else 'bright')
            yield x+i, y+i, i, role

def frame(base, t):
    """t = None: alles dunkel; sonst leuchtet Schritt t, Schritt t-1 glimmt nach."""
    im = base.copy(); px = im.load()
    for x,y,i,role in pixels():
        c = DIM
        if t is not None and i == t: c = LIT[role]
        elif t is not None and i == t-1: c = TRAIL[role]
        px[x,y] = c+(255,)
    return im

src = Image.open(sys.argv[1]).convert('RGBA'); out = sys.argv[2]; os.makedirs(out, exist_ok=True)
base = clean(src)
steps = max(n for _,n in LINES)
frames = [(frame(base,None), REST_TICKS)] + [(frame(base,t), STEP_TICKS) for t in range(steps+1)]

strip = Image.new('RGBA',(16,16*len(frames)))
for k,(f,_) in enumerate(frames): strip.paste(f,(0,16*k))
strip.save(os.path.join(out,'neural_processor.png'))
json.dump({"animation":{"frames":[{"index":k,"time":t} for k,(_,t) in enumerate(frames)]}},
          open(os.path.join(out,'neural_processor.png.mcmeta'),'w'), indent=2)

S=16
gif = []
for f,t in frames:
    g = Image.new('RGBA',(16*S+32,16*S+32),(139,139,139,255)); b=f.resize((16*S,16*S),Image.NEAREST)
    g.paste(b,(16,16),b); gif.append((g.convert('RGB'),t*50))
gif[0][0].save(os.path.join(out,'neural_processor_preview.gif'), save_all=True,
               append_images=[g for g,_ in gif[1:]], duration=[d for _,d in gif], loop=0)

S=10; cw=16*S+16
sheet = Image.new('RGBA',(cw*len(frames)+16,16*S+50),(198,198,198,255)); d=ImageDraw.Draw(sheet)
for k,(f,t) in enumerate(frames):
    b=f.resize((16*S,16*S),Image.NEAREST); x=8+k*cw
    d.rectangle([x,8,x+16*S,8+16*S],fill=(139,139,139,255)); sheet.paste(b,(x,8),b)
    d.text((x+4,16*S+16),f"Frame {k}: {t} Ticks",fill=(20,20,20,255))
sheet.save(os.path.join(out,'neural_processor_frames.png'))
print(len(frames),'frames,', sum(t for _,t in frames),'ticks')
