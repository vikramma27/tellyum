# preview.png: several dishes served on the leaf, on the table, at phone size. sheet.png: every picture with its name.
import os,sys
from PIL import Image,ImageDraw,ImageFont
h=os.path.dirname(os.path.abspath(__file__));A=os.path.join(h,'..','app','src','main','assets','dishes');B=os.path.join(h,'build')
def g(n,s=None):
    p=os.path.join(A,n+'.webp') if '--final' in sys.argv else os.path.join(B,n+'.png')
    if not os.path.exists(p):p=os.path.join(B,n+'.png')
    im=Image.open(p).convert('RGBA');return im.resize((s,s),Image.LANCZOS) if s else im
def preview():
    c=g('table').convert('RGBA');l=g('leaf');l=l.resize((1080,750),Image.LANCZOS);c.alpha_composite(l,(0,560))
    D=300 # leaf is 1440 px at 384 px per dish frame -> 288 at this width
    for n,x,y in [('rice',560,930),('dosa',300,800),('sambar',820,770),('chutney_white',985,900),('poriyal',830,1080),('idli',270,1050),('chutney_green',560,745),('coffee',930,1330),('vada',530,1110)]:
        c.alpha_composite(g(n,D),(x-D//2,y-D//2))
    c.convert('RGB').save(os.path.join(h,'preview.png'))
def sheet(ids):
    s,k=240,9;r=(len(ids)+k-1)//k;im=Image.new('RGB',(k*s,r*(s+20)),(20,14,11));lf=g('leaf').crop((560,560,900,900)).resize((s,s)).convert('RGB');d=ImageDraw.Draw(im)
    for i,n in enumerate(ids):
        x,y=i%k*s,i//k*(s+20);im.paste(lf,(x,y));a=g(n);a.thumbnail((s,s),Image.LANCZOS);im.paste(a,(x+(s-a.width)//2,y+(s-a.height)//2),a)
        t=a.resize((64,64),Image.LANCZOS) if a.width==a.height else None
        if t:im.paste(lf.resize((64,64)),(x+s-64,y+s-64));im.paste(t,(x+s-64,y+s-64),t)
        d.text((x+5,y+s+4),n,fill=(235,215,180))
    im.save(os.path.join(h,'sheet.png'))
if __name__=='__main__':
    if 'preview' in sys.argv:preview()
    if 'sheet' in sys.argv:sheet([x for x in open(os.path.join(h,'ids.txt')).read().split()])
