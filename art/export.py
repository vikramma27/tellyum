# python export.py ids... : build/<id>.png -> ../app/src/main/assets/dishes/<id>.webp, quality chosen to fit the size budget
import sys,os,io
from PIL import Image
h=os.path.dirname(os.path.abspath(__file__));out=os.path.join(h,'..','app','src','main','assets','dishes');os.makedirs(out,exist_ok=True)
MAX={'leaf':165,'table':112,'icon':160}
for n in sys.argv[1:]:
    p=os.path.join(h,'build',n+'.png')
    if n.startswith('icon_'):
        im=Image.open(p);(im if n.endswith('foreground') else im.convert('RGB')).save(os.path.join(h,n+'.png'),optimize=True);print(n,'png');continue
    im=Image.open(p).convert('RGBA')
    if n in('table','icon'):im=im.convert('RGB')
    lim=MAX.get(n,27)*1024;q=94
    while True:
        b=io.BytesIO();im.save(b,'WEBP',quality=q,method=6,alpha_quality=90,exact=False)
        if b.tell()<=lim or q<=30:break
        q-=3
    open(os.path.join(out,n+'.webp'),'wb').write(b.getvalue());print(n,'q',q,round(b.tell()/1024,1),'KB')
