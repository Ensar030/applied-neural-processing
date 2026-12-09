"""Neural Processor Press im "unsauberen" AE2-Pressenstil, Dreieck in Form und Größe unverändert.
Eigene Pixel (nur die Farbpalette entspricht AE2-Grau). python -I art/m6_press_rough.py <out_dir> [aktuelle press] [ae2 press dir]"""
import sys, os
from PIL import Image, ImageDraw

PAL = {'A':'4d4d67','B':'413f54','c':'adb0c4','d':'cbccd4','e':'dedfe3','f':'f2f2f2',
       'g':'9a9fb4','h':'878fa5','i':'696d88','.':None}

FRAME = lambda face, left, right, front: (
 ["................",
  "...AAAABABBAA..."] +
 ["..%s%s%s.." % (left[k], face[k], right[k]) for k in range(len(face))] +
 ["..%s%s%s.." % (left[len(face)+k], front[k], right[len(face)+k]) for k in range(len(front))] +
 ["...BBABBBBABB...",
  "................"])

LEFT  = "AAAABAAABABB"
RIGHT = "AABBBBABBBBB"
FRONT = ["eeedeeedee", "hhihhhihii", "iihiiiihii", "iiiiiiiiii"]

# Dreieck: Spitze x7-8/y4, Flanken, Basis y8 x4..11 (wie bisher)
V1 = ["cdeeeeeedc",
      "dfceddedfc",
      "ecdeBAdedc",
      "decAgcBded",
      "cdBgcdeAcd",
      "eAgccddeBc",
      "dBBABBBABe",
      "dfcgccgcfd"]
# V2: Dreieck als durchgehendes Loch (wie die Ausschnitte der AE2-Pressen)
V2 = ["cdeeeeeedc",
      "dfceddedfc",
      "ecdeBAdedc",
      "decA..Bded",
      "cdB....Acd",
      "eA......Bc",
      "dBBABBBABe",
      "dfcgccgcfd"]
# V3: schmutziger, mehr Flecken und eine gebrochene Kante
V3 = ["cdeceeedgc",
      "dfcedgedfc",
      "egdeBAdcdc",
      "decAgcBdgd",
      "cgBgcdcAcd",
      "eAgcgddeBc",
      "dBBAgBBABe",
      "dfcgcggcfd"]

def build(face):
    rows = FRAME(face, LEFT, RIGHT, FRONT)
    assert len(rows)==16 and all(len(r)==16 for r in rows), [len(r) for r in rows]
    im = Image.new('RGBA',(16,16)); px = im.load()
    for y,r in enumerate(rows):
        for x,ch in enumerate(r):
            if PAL[ch]: px[x,y] = tuple(int(PAL[ch][i:i+2],16) for i in (0,2,4))+(255,)
    return im

if __name__ == '__main__':
    od = sys.argv[1]; os.makedirs(od, exist_ok=True)
    items = []
    if len(sys.argv) > 2: items.append(("A Aktuell", Image.open(sys.argv[2]).convert('RGBA')))
    for n,f in (("B Unsauber",V1),("C Unsauber, Loch",V2),("D Schmutziger",V3)):
        im = build(f); im.save(os.path.join(od,'press_'+n[0]+'.png')); items.append((n,im))
    if len(sys.argv) > 3:
        for f in ('logic_processor_press.png','calculation_processor_press.png'):
            items.append(("AE2 "+f.split('_')[0]+" (Ref.)", Image.open(os.path.join(sys.argv[3],f)).convert('RGBA')))
    S=12; cw=16*S+40; cols=3; rows=(len(items)+cols-1)//cols
    sh = Image.new('RGBA',(cols*cw+10, rows*(cw+40)+10),(198,198,198,255)); d=ImageDraw.Draw(sh)
    for k,(name,im) in enumerate(items):
        x=10+(k%cols)*cw; y=10+(k//cols)*(cw+40)
        d.rectangle([x,y,x+16*S+20,y+16*S+20],fill=(139,139,139,255))
        b=im.resize((16*S,16*S),Image.NEAREST); sh.paste(b,(x+10,y+10),b)
        for m,ox in ((1,0),(2,24),(3,64)):
            s=im.resize((16*m,16*m),Image.NEAREST); sh.paste(s,(x+ox,y+16*S+24),s)
        d.text((x+120,y+16*S+34),name,fill=(20,20,20,255))
    sh.save(os.path.join(od,'m6_press_rough.png'))
