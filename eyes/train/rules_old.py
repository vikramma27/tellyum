# The rules of Plate.place, old and new, on what the phone's files saw. rules.py <scratch> <repo>
import sys,pickle,struct,json,re,itertools,numpy as np
SC,repo=sys.argv[1:3]
P={}; [P.update(pickle.load(open(f'{SC}/run/seen{k}.pkl','rb'))) for k in range(4)]
F={x['id']:x for x in json.load(open(repo+'/core/src/main/resources/foods.json',encoding='utf8'))['foods']}
nm=lambda d:(F[d]['en']+' '+' '.join(a for a in F[d]['alias'][:6] if a.isascii())).lower() if d in F else d
b=open(repo+'/app/src/main/assets/menu.bin','rb').read(); _,d,n=struct.unpack('>iii',b[:12]); p=12; ids=[];W=[];B=[]
for _ in range(n):
    k=struct.unpack('>H',b[p:p+2])[0]; p+=2; ids.append(b[p:p+k].decode()); p+=k; q,c=struct.unpack('>ff',b[p:p+8]); p+=8; W.append(np.frombuffer(b[p:p+d],np.int8)*c); p+=d; B.append(q)
W=np.array(W,np.float32);B=np.array(B,np.float32)
def soft(s): s=s-s.max(1,keepdims=True); e=np.exp(s); return e/e.sum(1,keepdims=True)
T={}
for l in open(repo+'/plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
T['user']=[re.compile(x) for x in ('egg','biryani|kuska|tomato rice|rice','vadam|fryum|murukku|snack|onion ring')]
cat=lambda i:F[i]['cat'] if i in F else ''
HOME={'tiffin','curry','rice','bread'}; ANY=set('chicken_fried_rice veg_fried_rice egg_fried_rice bread_white bread_wheat burger_bun naan'.split()); ELSE=set('clam_chowder ceviche miso_soup jam milk pasta_cooked tomato_pasta sausage taco_chicken cappuccino coffee_black'.split()); WHOLE=re.compile('meals|thali|combo|platter')
area=lambda a:(a[2]-a[0])*(a[3]-a[1])
def within(a,b): w=min(a[2],b[2])-max(a[0],b[0]); h=min(a[3],b[3])-max(a[1],b[1]); A=area(a); return max(0,w)*max(0,h)/A if A>0 else 0
foreign=lambda i:cat(i)=='western' or i in ELSE
def group(i):
    c=cat(i)
    if c=='rice' or i in('rice_cooked','paella','risotto'): return 'rice'
    if c in('curry','bread','fish','egg'): return c
    return None
def place(k,o):
    X,V=P[k]; R=[[(ids[i],float(r[i])) for i in np.argsort(-r)[:12]] for r in soft(V@W.T+B)]; whole=dict(R[-1]); S=[(a,q,r) for (a,q),r in zip(X,R[:-1])]
    if any(q>=.4 and r[0][1]>=.45 and cat(r[0][0]) in HOME and r[0][0] not in ANY for a,q,r in S) or o.get('always') and any(cat(r[0][0]) in HOME or group(r[0][0])=='rice' and sum(p for i,p in r if group(i)=='rice' )>.4 for a,q,r in S): S=[(a,q,sorted([(i,p*(.25 if foreign(i) else 1)) for i,p in r],key=lambda t:-t[1])) for a,q,r in S]
    if o.get('kind'):   # a kind that is clear, though its members share the chance
        N=[]
        for a,q,r in S:
            t={}; 
            for i,p in r:
                g=group(i)
                if g: t[g]=t.get(g,0)+p
            g=max(t,key=t.get) if t else None
            if g and r[0][1]<.45 and t[g]>=o['kind']:
                if o.get('whole'): r=sorted([(i,p*(1+o['whole']*whole.get(i,0))) if group(i)==g else (i,p) for i,p in r],key=lambda z:-z[1])
                m=next(x for x in r if group(x[0])==g); N.append((a,q,[(m[0],m[1])]+[x for x in r if x is not m],t[g]))
            else: N.append((a,q,r,r[0][1]))
        S=N
    else: S=[(a,q,r,r[0][1]) for a,q,r in S]
    keep=[]
    for i,x in enumerate(S):
        a,q,r,z=x; ins=[y for j,y in enumerate(S) if j!=i and area(y[0])<area(a)*.6 and within(y[0],a)>.85]
        big=o.get('big') and z>=o['big'] and all(y[2][0][0]!=r[0][0] and group(y[2][0][0])!=group(r[0][0]) for y in ins if y[3]>=o['list']) and not WHOLE.search(r[0][0])
        if len(ins)<2 or big or (r[0][1]>=.45 and all(y[2][0][0]!=r[0][0] for y in ins) and sum(area(y[0]) for y in ins)<area(a)*.3 and not WHOLE.search(r[0][0])): keep.append(x)
    G={}
    for a,q,r,z in sorted(keep,key=lambda x:-x[1]*x[3]):
        t=r[0]; f=t[0] if z>=.45 else next((i for i,p in r[:4] if i in G and p>=t[1]*.6),t[0])
        if o.get('join') and z<.45 and f not in G: f=next((i for i,p in r[:12] if i in G and p>=o['join']),f)
        if f not in G and t[1]<.15 and q<.5: continue
        G.setdefault(f,[]).append((a,q,r,z))
    L=[];M=[]
    for f,l in G.items():
        a,q,r,z=l[0]; e=(f,[i for i,_ in r if i!=f][:7],z,len(l),a); 
        ok=z>=o.get('list',0) or q>=o.get('seen',9) and z>=o.get('seenlist',9)
        if ok and o.get('inside') and z<.45 and any(within(a,y[4])>.8 and area(a)<area(y[4])*.5 for y in L): ok=False
        (L if ok else M).append(e)
    if not L and M and o.get('list'): L=M[:1];M=M[1:]
    if not L and R[-1][0][1]>=.3: L=[(R[-1][0][0],[i for i,_ in R[-1][1:7]],R[-1][0][1],1,None)]
    return L[:14],M
def score(o,keys):
    h=a=e=al=n=off=0
    for k in keys:
        L,M=place(k,o); t=T[k]; N=[nm(x[0]) for x in L]; O=N+[nm(i) for x in L for i in x[1]]+[nm(x[0]) for x in M[:o.get('most',5)]]
        h+=sum(any(x.search(y) for y in N) for x in t); al+=sum(any(x.search(y) for y in O) for x in t); a+=len(t); e+=sum(not any(x.search(y) for x in t) for y in N); n+=len(N); off+=min(len(M),5)
    return f'named {100*h/a:.0f}%  named or offered {100*al/a:.0f}%  wrong on the list {e} of {n}  chips {off}'
K=[k for k in P if k in T and k!='user']
if __name__=='__main__':
    print(len(K),'plates,',sum(len(T[k]) for k in K),'foods'); print('shipped     ',score({},K))
    for L in (.2,.25,.3,.35,.45): print('list',L,'  ',score({'list':L},K))
    print()
    for L,kd,al,js,bg,wh,ins in itertools.product((.25,.3,.35),(.4,.5),(0,1),(0,.05),(0,.5),(0,3),(0,1)):
        o={'list':L,'kind':kd,'always':al,'join':js,'big':bg,'whole':wh,'inside':ins}; print({k:v for k,v in o.items() if v},score(o,K))
