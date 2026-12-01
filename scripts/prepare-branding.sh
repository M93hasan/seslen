#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - "$@" <<'PY'
from PIL import Image
import sys
from pathlib import Path
src=Image.open('branding/seslen-logo.webp').convert('RGBA')
def save(path,img):
    p=Path(path); p.parent.mkdir(parents=True,exist_ok=True); img.save(p)
def square(n,opaque=False):
    im=src.resize((n,n),Image.Resampling.LANCZOS)
    if opaque:
        bg=Image.new('RGB',(n,n),'#347DDC'); bg.paste(im,mask=im.getchannel('A')); return bg
    return im
if sys.argv[1]=='android':
    save('android-tv/app/src/main/res/drawable-nodpi/seslen_logo.png',square(512))
    banner=Image.new('RGB',(320,180),'#101B2D')
    logo=square(164); banner.paste(logo,(78,8),logo)
    save('android-tv/app/src/main/res/drawable-nodpi/seslen_tv_banner.png',banner)
elif sys.argv[1]=='ios':
    save('ios/Seslen/Resources/SeslenLogo.png',square(512))
    save('ios/Seslen/Assets.xcassets/AppIcon.appiconset/AppIcon.png',square(1024,True))
elif sys.argv[1]=='web':
    save('iphone/apple-touch-icon.png',square(180,True))
else: raise SystemExit('Use android, ios or web')
PY
