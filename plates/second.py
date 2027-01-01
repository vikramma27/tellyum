"""second.py <open_clip name> <weights> <spots.tsv>: does a stronger picture encoder, without any chat part, help our reader choose among its own eight names?
It is never taught: it compares the picture with the words. How much its word counts is chosen on the other plates only, one plate left out at a time, so no plate helps to judge itself."""
import json,math,re,sys,time,torch,open_clip
from PIL import Image
arch,weights,tsv=sys.argv[1:4]; T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
model,_,pre=open_clip.create_model_and_transforms(arch,pretrained=weights); model.eval(); tok=open_clip.get_tokenizer(arch)
L=[l.rstrip('\n').split('\t') for l in open(tsv,encoding='utf8')]; L=[x for x in L if float(x[2])>=.4 and x[0] in T and x[3]]
ways=['a photo of {}.','a photo of {}, Indian food.','a close-up of {} on a plate.']; names=sorted({x.rsplit('~',1)[0] for r in L for x in r[3].split('|')}); W={}; R=[]; spent=0
with torch.no_grad():
    for n in names:
        e=torch.nn.functional.normalize(model.encode_text(tok([w.format(n.lower()) for w in ways])),dim=-1).mean(0); W[n]=e/e.norm()
    scale=model.logit_scale.exp().item()
    for k,box,sure,c in L:
        c=[(x.rsplit('~',1)[0],float(x.rsplit('~',1)[1])) for x in c.split('|')]; im=Image.open(f'plates/pics/{k}.jpg').convert('RGB'); a=[float(z) for z in box.split(',')]; v=0
        for m in (0,.15):
            mx,my=(a[2]-a[0])*m,(a[3]-a[1])*m; p=im.crop((int(max(0,a[0]-mx)*im.width),int(max(0,a[1]-my)*im.height),max(int(max(0,a[0]-mx)*im.width)+8,int(min(1,a[2]+mx)*im.width)),max(int(max(0,a[1]-my)*im.height)+8,int(min(1,a[3]+my)*im.height))))
            t=time.time(); e=model.encode_image(pre(p)[None])[0]; spent+=time.time()-t; v=v+e/e.norm()
        v=v/v.norm(); s=torch.log_softmax(torch.stack([W[n]@v for n,_ in c])*scale,0).tolist()
        R.append((k,[(n,math.log(max(p,1e-4)),z,any(rx.search(n) for rx in T[k])) for (n,p),z in zip(c,s)],c[0][1]))
def pick(r,a): return max(r[1],key=lambda x:(1-a)*x[1]+a*x[2])[3]
grid=[i/20 for i in range(21)]; ks=sorted({r[0] for r in R}); best={k:max(grid,key=lambda a:(sum(pick(r,a) for r in R if r[0]!=k),-a)) for k in ks}
n=len(R); o=[pick(r,0) for r in R]; m=[pick(r,1) for r in R]; j=[pick(r,best[r[0]]) for r in R]; un=[i for i,r in enumerate(R) if r[2]<.45]; size=sum(p.numel() for p in model.visual.parameters())/1e6
p=lambda x:f'{sum(x)} = {100*sum(x)/max(1,len(x)):.1f} %'
t=f"{arch}: {n} places, {len(ks)} plates. Ours {p(o)}, encoder alone {p(m)}, **together {p(j)}** (right name among the eight: {p([any(x[3] for x in r[1]) for r in R])})\nmended {sum(b and not a for a,b in zip(o,j))}, spoilt {sum(a and not b for a,b in zip(o,j))}; where ours is unsure ({len(un)}): ours {sum(o[i] for i in un)}, together {sum(j[i] for i in un)}\n{size:.0f} million numbers for the picture part, about {size*1.03:.0f} MB in 8 bits; {spent/n/2:.2f} s a picture on this machine; share of its word {sorted(set(best.values()))}"
print(t); open('result.txt','w',encoding='utf8').write(t+'\n'+'\n'.join(f"{r[0]}\t{max(r[1],key=lambda x:x[1])[0]}\t{a}\t{max(r[1],key=lambda x:(1-best[r[0]])*x[1]+best[r[0]]*x[2])[0]}\t{b}" for r,a,b in zip(R,o,j)))
