# The new rules, with the taught row and the colour of the rice, against those of 1.2.0. rules_new.py <scratch> <repo>
import rules_old as rules; from rules_old import *
from PIL import Image,ImageOps
OLD={k:v for k,v in P.items()}; base=score({},K); r=np.load(SC+'/run/row0.001.npz'); j=ids.index('vadam'); C={}
for k in P:
    im=ImageOps.exif_transpose(Image.open(f'{SC}/pics/{k}.jpg')).convert('RGB'); im.thumbnail((640,640)); A=np.asarray(im).astype(float); mx=A.max(2);mn=A.min(2); s=np.where(mx>0,(mx-mn)/np.maximum(mx,1),0); C[k]=[]
    for a,q in P[k][0]:
        x0,y0,x1,y1=(int(z*t) for z,t in zip(a,(im.width,im.height)*2)); w,h=x1-x0,y1-y0; c=s[y0+h//5:y1-h//5,x0+w//5:x1-w//5]; C[k].append(float(np.median(c)) if c.size else 0)
W[j]=r['w'];B[j]=r['b']; print('shipped      ',base); print('row only     ',score({},K))
PLAIN=set('rice_cooked curd_rice ven_pongal pori puttu idiyappam paruppu mashed_potato'.split())
def place(k,o):
    X,V=P[k]; R=[[(ids[i],float(r[i])) for i in np.argsort(-r)[:12]] for r in soft(V@W.T+B)]; S=[[a,q,r,c] for (a,q),r,c in zip(X,R[:-1],C[k])]; ricey=lambda r:sum(p for i,p in r if group(i)=='rice')
    for x in S:
        if x[3]>=o['sat'] and ricey(x[2])>.3: x[2]=sorted([(i,p*(.1 if i in PLAIN else 1)) for i,p in x[2]],key=lambda t:-t[1]); x.append(1)
        else: x.append(0)
    if any(q>=.4 and r[0][1]>=.45 and cat(r[0][0]) in HOME and r[0][0] not in ANY or q>=.4 and ricey(r)>=o['rice'] for a,q,r,c,l in S): 
        for x in S: x[2]=sorted([(i,p*(.25 if foreign(i) else 1)) for i,p in x[2]],key=lambda t:-t[1])
    N=[]
    for a,q,r,c,l in S:
        z=r[0][1]; t={}
        for i,p in r:
            g=group(i)
            if g: t[g]=t.get(g,0)+p
        g=max(t,key=t.get) if t else None
        if g and z<.45 and (t[g]>=o['kind'] or l and g=='rice' and t[g]>=.2):
            m=next((x for x in r if group(x[0])==g and not (l and foreign(x[0]))),None) or next(x for x in r if group(x[0])==g)
            b=[(i,p) for i,p in r if 'biryani' in i or i=='kuska']; bs=sum(p for i,p in b)
            if o['kuska'] and g=='rice' and len(b)>1 and bs>m[1]: m=('kuska',bs) if b[0][1]<.6*bs else b[0]; r=[x for x in r if x[0]!=m[0]]+[m]
            r=[m]+[x for x in r if x is not m]; z=max(t[g],.4 if l else 0)
        N.append((a,q,r,z,(g if l and r[0][0] not in PLAIN else None) if z>=o['kind'] else None))
    keep=[]
    for i,x in enumerate(N):
        a,q,r,z,g=x; ins=[y for m,y in enumerate(N) if m!=i and area(y[0])<area(a)*.6 and within(y[0],a)>.85]
        if len(ins)<2 or (r[0][1]>=.45 and all(y[2][0][0]!=r[0][0] for y in ins) and sum(area(y[0]) for y in ins)<area(a)*.3 and not WHOLE.search(r[0][0])) or (F.get(r[0][0],{}).get('def',[''])[0]=='piece' and z>=.45) or (o['bed'] and g=='rice' and z>=o['bed'] and not WHOLE.search(r[0][0])): keep.append(x)
    # Rice is the bed other foods lie on: seen twice in one place it is one rice.
    rice=sorted([x for x in keep if x[4]=='rice'],key=lambda x:-x[3]*x[1]); own=[]
    for x in rice:
        if o['bed'] and any(within(x[0],y[0])>.7 or within(y[0],x[0])>.7 for y in own): keep=[y for y in keep if y is not x]
        else: own.append(x)
    G={}
    for a,q,r,z,g in sorted(keep,key=lambda x:-x[1]*x[3]):
        t=r[0]; f=t[0] if z>=.45 else next((i for i,p in r[:4] if i in G and p>=t[1]*.6),t[0])
        if z<.45 and f not in G and not g: f=next((i for i,p in r if i in G and p>=.05),f)
        if f not in G and t[1]<.15 and q<.5: continue
        G.setdefault(f,[]).append((a,q,r,z))
    L=[];M=[]
    for f,l in G.items():
        l=[x for x in l if sum(y is not x and within(y[0],x[0])>.7 and area(y[0])<area(x[0])*.6 for y in l)<2] or l; own=[]
        for x in l:
            if all(within(x[0],y[0])<=.7 and within(y[0],x[0])<=.7 for y in own): own.append(x)
        a,q,r,z=max(own,key=lambda x:x[3]); (L if z>=o['list'] else M).append((f,[i for i,_ in r if i!=f][:7],z,len(own),a))
    if not L and M: M.sort(key=lambda x:-x[2]); L=M[:1];M=M[1:]
    if not L and R[-1][0][1]>=.3: L=[(R[-1][0][0],[i for i,_ in R[-1][1:7]],R[-1][0][1],1,None)]
    return L[:14],M
rules.place=place
for bed in (0,.4):
  for ku in (0,1):
    for L in (.3,.35): print('bed',bed,'kuska',ku,L,score({'list':L,'kind':.4,'sat':.8,'rice':.4,'bed':bed,'kuska':ku},K))
o={'list':.35,'kind':.4,'sat':.8,'rice':.4,'bed':.4,'kuska':1}
for n,l in zip(('LIST','CHIPS'),place('user',o)): print(n,[(x[0],round(x[2],2),x[3],x[1]) for x in l])
