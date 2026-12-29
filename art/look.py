# contact sheet of drafts: python look.py out.png size cols ids...
import sys,os
from PIL import Image,ImageDraw
h=os.path.dirname(os.path.abspath(__file__));out,s,c=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]);ids=sys.argv[4:]
r=(len(ids)+c-1)//c;im=Image.new('RGB',(c*s,r*s),(74,112,38));d=ImageDraw.Draw(im)
for i,n in enumerate(ids):
    p=os.path.join(h,'build',n+'.png')
    if not os.path.exists(p):continue
    a=Image.open(p).convert('RGBA');a.thumbnail((s,s),Image.LANCZOS);im.paste(a,(i%c*s,i//c*s),a);d.text((i%c*s+5,i//c*s+4),n,fill=(230,240,200))
im.save(out)
