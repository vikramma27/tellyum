"""icon.py: puts the icon together from build/icon_idli.png, build/icon_dosa.png and the drawn leaf. Writes the app's and the website's files."""
from PIL import Image,ImageFilter,ImageEnhance,ImageDraw
import os
H=os.path.dirname(os.path.abspath(__file__)); B=H+'/build/'; R=H+'/../app/src/main/res/drawable-xxxhdpi/'; S=1296
def cut(p,min_a=200):
    i=Image.open(p).convert('RGBA'); a=i.getchannel('A').point(lambda v:255 if v>=min_a else 0); return i,a.getbbox()
leaf=Image.open(H+'/../site/assets/leaf.webp').convert('RGB'); w,h=leaf.size; k=940; back=leaf.crop((1080,int(h*.49)-k//2,1080+k,int(h*.49)+k//2)).resize((S,S),Image.LANCZOS)
back=ImageEnhance.Brightness(ImageEnhance.Color(back).enhance(1.05)).enhance(.80)
shade=Image.new('L',(S,S),0); ImageDraw.Draw(shade).ellipse((S*.02,S*.02,S*.98,S*.98),fill=255); shade=shade.filter(ImageFilter.GaussianBlur(S*.13)); back=Image.composite(back,ImageEnhance.Brightness(back).enhance(.5),shade)
front=Image.new('RGBA',(S,S))
def put(img,box,width,cx,cy,turn=0):
    c=((box[0]+box[2])/2,(box[1]+box[3])/2); r=int(max(img.size)*.75); big=Image.new('RGBA',(2*r,2*r)); big.paste(img,(int(r-c[0]),int(r-c[1]))); big=big.rotate(turn,Image.BICUBIC); f=width/(box[2]-box[0]); n=int(2*r*f); big=big.resize((n,n),Image.LANCZOS); front.alpha_composite(big,(0,0),(0,0)) if False else None
    layer=Image.new('RGBA',(S,S)); layer.paste(big,(int(cx*S-n/2),int(cy*S-n/2))); front.alpha_composite(layer)
idli,ib=cut(B+'icon_idli.png'); dosa,db=cut(B+'icon_dosa.png')
put(dosa,db,S*.50,.5,.615,-9); put(idli,ib,S*.185,.385,.385); put(idli,ib,S*.185,.615,.385,14)
front.resize((432,432),Image.LANCZOS).save(R+'icon_front.webp',quality=92,method=6); back.resize((432,432),Image.LANCZOS).save(R+'icon_back.webp',quality=90,method=6)
full=back.convert('RGBA'); full.alpha_composite(front); see=full.crop((int(S/6),int(S/6),int(S*5/6),int(S*5/6))); m=Image.new('L',see.size,0); ImageDraw.Draw(m).rounded_rectangle((0,0,see.size[0]-1,see.size[1]-1),see.size[0]*.23,fill=255); see.putalpha(m)
for n in (64,180): see.resize((n,n),Image.LANCZOS).save(H+f'/../site/assets/icon-{n}.png',optimize=True)
see.save(B+'icon.png')
sheet=Image.new('RGB',(900,460),(236,238,240)); x=20
for n in (420,192,96,48,32): t=see.resize((n,n),Image.LANCZOS); sheet.paste(t,(x,20),t); x+=n+20
sheet.save(B+'icon_sizes.png')
