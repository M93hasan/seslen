import sys, zipfile, struct
from pathlib import Path
def dimensions(data):
    assert data[:8] == b'\x89PNG\r\n\x1a\n', 'Expected PNG'
    return struct.unpack('>II', data[16:24])
with zipfile.ZipFile(sys.argv[1]) as z:
    names = z.namelist()
    if sys.argv[2] == 'android':
        assert not any(n.endswith('/seslen_logo.webp') for n in names), 'Old logo still packaged'
        for name, size in [('seslen_logo.png',(512,512)), ('seslen_tv_banner.png',(320,180))]:
            matches=[n for n in names if n.endswith('/'+name)]
            assert len(matches)==1, (name,matches)
            assert dimensions(z.read(matches[0]))==size, (name,dimensions(z.read(matches[0])))
    else:
        assert not any(n.endswith('/SeslenLogo.webp') for n in names), 'Old logo still packaged'
        matches=[n for n in names if n.endswith('/SeslenLogo.png')]
        assert len(matches)==1, matches
        assert len(z.read(matches[0]))>1000  # Xcode may optimize PNG into CgBI format; source dimensions checked below
        assert dimensions(Path('ios/Seslen/Resources/SeslenLogo.png').read_bytes())==(512,512)
        assert dimensions(Path('ios/Seslen/Assets.xcassets/AppIcon.appiconset/AppIcon.png').read_bytes())==(1024,1024)
print('New branding resources verified:', sys.argv[2])
