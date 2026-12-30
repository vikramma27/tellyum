# python export.py ids... : build/<id>.png -> ../app/src/main/assets/dishes/<id>.webp, quality chosen to fit the size budget
import sys,os,io
import numpy as np
from PIL import Image
h=os.path.dirname(os.path.abspath(__file__));out=os.path.join(h,'..','app','src','main','assets','dishes');os.makedirs(out,exist_ok=True);road=os.path.join(out,'..','walk');os.makedirs(road,exist_ok=True)
def smooth(im):
    # baked shadows are pure black with alpha: average their sampling grain away without touching the food's edge
    a=np.asarray(im).astype(np.float32);al=a[...,3];sh=(a[...,:3].max(-1)<3)&(al<250);k=np.exp(-np.arange(-9,10)**2/(2*3.2**2))
    def blur(x):
        for ax in(0,1):x=np.apply_along_axis(lambda v:np.convolve(v,k,'same'),ax,x)
        return x
    w=blur(sh.astype(np.float32));b=blur(al*sh)/np.maximum(w,1e-4)
    d=np.where(sh,b,al);d=np.where(sh&(d<2.5),0,d);d=np.where(d>250,255,d)
    d=np.where(sh,np.round(d/3)*3,d);a[...,3]=np.clip(d,0,255);return Image.fromarray(a.round().astype(np.uint8),'RGBA')
MAX={'leaf':165,'table':112,'icon':160}
for n in sys.argv[1:]:
    p=os.path.join(h,'build',n+'.png')
    if n.startswith('icon_'):
        im=Image.open(p);(im if n.endswith('foreground') else im.convert('RGB')).save(os.path.join(h,n+'.png'),optimize=True);print(n,'png');continue
    im=Image.open(p).convert('RGBA')
    if n in('table','icon'):im=im.convert('RGB')
    if im.mode=='RGBA':im=smooth(im)
    w=n.split('_')[0] in('walk','stand','road')
    lim=MAX.get(n,(9 if n.startswith('walk') else 20) if w else 27)*1024;q=94
    while True:
        b=io.BytesIO();im.save(b,'WEBP',quality=q,method=6,alpha_quality=90,exact=False)
        if b.tell()<=lim or q<=30:break
        q-=3
    open(os.path.join(road if w else out,n+'.webp'),'wb').write(b.getvalue());print(n,'q',q,round(b.tell()/1024,1),'KB')
