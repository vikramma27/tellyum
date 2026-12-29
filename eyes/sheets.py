import json,os,sys
from PIL import Image,ImageDraw,ImageOps
L={}; S=set()
for l in open('pics/list.jsonl',encoding='utf-8'):
    x=json.loads(l)
    if x["id"] in S: continue
    S.add(x["id"]); L.setdefault(x['dish'],[]).append(x['id'])
want=sys.argv[2:]; w=106; rows=[]
for d in want:
    p=L[d]
    for i in range(0,len(p),12): rows.append((d if i==0 else '',i,p[i:i+12]))
H=sum(w+(14 if r[0] else 0) for r in rows); s=Image.new('RGB',(12*w,H),'white'); D=ImageDraw.Draw(s); y=0
for d,i,p in rows:
    if d: D.text((2,y+1),d,fill='red'); y+=14
    for k,q in enumerate(p):
        try: im=ImageOps.exif_transpose(Image.open(f'pics/{q}.jpg')).convert('RGB')
        except Exception: continue
        im.thumbnail((w-3,w-3)); s.paste(im,(k*w,y)); D.rectangle((k*w,y,k*w+17,y+11),fill='black'); D.text((k*w+2,y),str(i+k),fill='yellow')
    y+=w
s.save(sys.argv[1])
