#!/usr/bin/env python3
"""Rebuild docs/hero.png — composite of REAL DevShot stills (round-alpha) on a
planet-limb gradient. Needs: Inter fonts (/usr/share/fonts/opentype/inter), the
shots below in shot-dir, launcher icon. Re-capture stills first if the UI moved:
  adb shell am broadcast -n com.wearosignal.app/.debug.DevShotReceiver -e shot NAME
"""
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import random
SHOTS = "/home/clay/.hermes/profiles/weardev/cache/scratch/swo-shots/shots/"
REPO  = "/run/media/clay/dev/wearosignal/orb-redesign/"
W,H = 1600,640
img = Image.new("RGB",(W,H)); d = ImageDraw.Draw(img)
for y in range(H):
    t=y/H; d.line([(0,y),(W,y)], fill=(int(14*(1-t)+2*t),int(23*(1-t)+3*t),int(41*(1-t)+6*t)))
rim = Image.new("RGBA",(W,H),(0,0,0,0)); rd = ImageDraw.Draw(rim)
cx,cy,rad = 380,1520,980
rd.ellipse([cx-rad,cy-rad,cx+rad,cy+rad], fill=(18,29,54,255))
rd.arc([cx-rad,cy-rad,cx+rad,cy+rad], start=200, end=340, fill=(122,156,198,90), width=6)
img.paste(rim,(0,0),rim)
rnd = random.Random(7)
for i in range(90):
    x,y = rnd.randrange(W), rnd.randrange(int(H*0.5)); s = rnd.choice([1,1,1,2])
    if rnd.random()>0.4: d.rectangle([x,y,x+s,y+s], fill=(180,190,210))
F="/usr/share/fonts/opentype/inter/"
fb=ImageFont.truetype(F+"Inter-Bold.otf",62); fm=ImageFont.truetype(F+"Inter-Medium.otf",27)
fr=ImageFont.truetype(F+"Inter-Regular.otf",24); fs=ImageFont.truetype(F+"Inter-SemiBold.otf",20)
d.text((90,150),"Signal Wear OS",font=fb,fill=(255,255,255))
d.text((92,235),"Independent Signal client for Wear OS",font=fm,fill=(154,166,186))
d.text((92,278),"linked multi-device · reactions · voice notes · bezel scroll",font=fr,fill=(122,156,198))
d.text((92,320),"by Superior Byte Works, LLC",font=fr,fill=(200,210,226))
bx=92
for txt in ("AGPLv3","Wear OS 3+ (API 30+)","E2E · libsignal","PIN app lock"):
    wd=d.textlength(txt,font=fs)+28
    d.rounded_rectangle([bx,375,bx+wd,417],radius=21,outline=(122,156,198,255),width=2)
    d.text((bx+14,383),txt,font=fs,fill=(178,200,228)); bx+=wd+14
ic=Image.open(REPO+"app/src/main/res/mipmap-xxxhdpi/ic_launcher.png").convert("RGBA").resize((84,84),Image.LANCZOS)
m=Image.new("L",(84,84),0); ImageDraw.Draw(m).rounded_rectangle([0,0,84,84],radius=19)
img.paste(ic,(90,48),Image.composite(ic.split()[3],Image.new("L",(84,84),0),m))
for src,x,y,diam in (("v42-settings-top.png",890,210,280),("v18-thread_1796091562269.png",1130,100,330),("v40-unlocked.png",1330,300,260)):
    pass
sh=Image.new("RGBA",(W,H),(0,0,0,0)); sd=ImageDraw.Draw(sh); placed=[]
for src,x,y,diam in (("v42-settings-top.png",890,210,280),("v18-thread_1796091562269.png",1130,100,330),("v40-unlocked.png",1330,300,260)):
    a=Image.open(SHOTS+src).convert("RGBA")
    if a.size!=(diam,diam): a=a.resize((diam,diam),Image.LANCZOS)
    sd.ellipse([x+6,y+14,x+diam+6,y+diam+14],fill=(0,0,0,130)); placed.append((a,x,y))
sh=sh.filter(ImageFilter.GaussianBlur(18))
img=img.convert("RGBA"); img.alpha_composite(sh)
for a,x,y in placed: img.alpha_composite(a,(x,y))
img.convert("RGB").save(REPO+"docs/hero.png")
print("hero rebuilt")
