# The training list: every photo with its foods, once; nothing that is also in a test set.
import glob,os,json,numpy as np,collections,sys,zipfile,io,time
from PIL import Image
from dishmap import *
from hashes import fp
SP='work/'
SKIP={'cluster','desibox','foodbdbox','india20box','indiaveg','trays','traysb','worldc','pakistan','archana','wild-old','flick','foodseg','uec256box','junkbox','portugal'}
WEB={'archana'}
SPL=json.load(open('split.json')); TW=set(SPL['who']); import re
who=lambda s:re.sub(r'\W+','',s or '').lower()
BYE=set()
if os.path.exists('packs/wild2.jsonl'):
    for l in open('packs/wild2.jsonl',encoding='utf8'):
        try: q=json.loads(l)
        except Exception: continue
        if who(q[3]) in TW: BYE.add(q[0])
print(len(BYE),'web photos by test photographers left out')
H=[];P=[];N=[];L=[]
A=json.load(open('archana.json'))
for f in sorted(glob.glob('hash/*.npz')):
    b=os.path.basename(f)[:-4]
    if b in SKIP and b not in WEB: continue
    d=np.load(f); 
    for h,a in zip(d['h'],d['names']):
        if not h.any(): continue
        if b=='archana': l=A['food'].get(str(a),[])
        elif b=='wild2' and str(a) in BYE: continue
        elif b=='sweets': l=foods(re.sub(r'[\d()_ -]+$','',re.sub(r'^[0-9a-f]{8}-','',str(a).split('/')[-1].rsplit('.',1)[0])))
        else: l=foods(str(a).split('/')[-2])
        if not l and not (b=='archana' and str(a) in A['name']): continue
        H.append(h);P.append(b);N.append(str(a));L.append(tuple(l))
for p,f,_,_ in SPL['train']: H.append(fp(open(p,'rb').read())); P.append('own'); N.append(p); L.append(tuple(f))
H=np.array(H); print(len(H),'mapped',flush=True)
T=[]; 
for p,_,_,_ in SPL['test']: T.append(fp(open(p,'rb').read()))
for g in ('plates/plates/pics/*','plates/exam/**/*.jpg'):
    for f in glob.glob(SP+g,recursive=True):
        try: T.append(fp(open(f,'rb').read()))
        except Exception: pass
T=np.array(T); T=T[T.any(1)]; print(len(T),'test photos',flush=True)
# near-equal fingerprints: share one of eight 16-bit pieces and differ in at most 6 of 128 bits
X=np.concatenate([T,H]); par=np.arange(len(X)); 
def root(i):
    while par[i]!=i: par[i]=par[par[i]]; i=par[i]
    return i
Q=X.view('>u2').reshape(len(X),8); pop=np.unpackbits(np.arange(256,dtype=np.uint8)[:,None],1).sum(1)
for k in range(8):
    o=np.argsort(Q[:,k],kind='stable'); q=Q[o,k]; 
    for step in range(1,40):
        i=np.where(q[step:]==q[:-step])[0]
        if not len(i): break
        a,b=o[i],o[i+step]; m=pop[X[a]^X[b]].sum(1)<=6
        for x,y in zip(a[m],b[m]):
            x,y=root(x),root(y)
            if x!=y: par[max(x,y)]=min(x,y)
G=np.array([root(i) for i in range(len(X))]); g=G[len(T):]; test=g<len(T); print('also in a test set:',int(test.sum()),flush=True)
D=collections.defaultdict(list)
for i,r in enumerate(g):
    if not test[i]: D[r].append(i)
out=[]; clash=0
for r,I in D.items():
    sets=[set(L[i]) for i in I if L[i]]; c=set.intersection(*sets) if sets else set()
    if sets and not c: clash+=1; continue
    out.append((P[I[0]],N[I[0]],sorted(c)))
print(len(out),'different photos;',clash,'dropped for two names'); json.dump(out,open('index.json','w'))
c=collections.Counter(o[0] for o in out); print(c); u=collections.Counter(x for o in out for x in o[2]); print(len(u),'foods with photos;',sum(v>=30 for v in u.values()),'with 30 or more')
