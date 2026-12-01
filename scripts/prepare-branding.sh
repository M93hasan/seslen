#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - "$@" <<'PY'
from PIL import Image, ImageOps, ImageDraw, ImageFont
import sys
from pathlib import Path
src=Image.open('branding/seslen-logo.webp').convert('RGBA')
def save(path,img):
    p=Path(path); p.parent.mkdir(parents=True,exist_ok=True); img.save(p)
def square(n,opaque=False):
    im=Image.new('RGBA',(n,n)); fitted=ImageOps.contain(src,(n,n),Image.Resampling.LANCZOS); im.paste(fitted,((n-fitted.width)//2,(n-fitted.height)//2))
    if opaque:
        bg=Image.new('RGB',(n,n),'#347DDC'); bg.paste(im,mask=im.getchannel('A')); return bg
    return im
if sys.argv[1]=='android':
    save('android-tv/app/src/main/res/drawable-nodpi/seslen_logo.png',square(512))
    banner=Image.new('RGB',(320,180),'#101B2D')
    logo=square(112); banner.paste(logo,(104,12),logo)
    draw=ImageDraw.Draw(banner)
    font=ImageFont.load_default(size=30)
    draw.text((160,145),'Seslen',font=font,fill='#F2F7FF',anchor='mm')
    save('android-tv/app/src/main/res/drawable-nodpi/seslen_tv_banner.png',banner)
elif sys.argv[1]=='ios':
    save('ios/Seslen/Resources/SeslenLogo.png',square(512))
    save('ios/Seslen/Assets.xcassets/AppIcon.appiconset/AppIcon.png',square(1024,True))
elif sys.argv[1]=='web':
    save('iphone/apple-touch-icon.png',square(180,True))
else: raise SystemExit('Use android, ios or web')
PY
