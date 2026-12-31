# The app's rules (Plate.place) on the saved finds: python rules.py  -> tries thresholds
import pickle,json,re,itertools,sys
SP='work/plates/'; F={x['id']:x for x in json.load(open('foods.json',encoding='utf8'))['foods']}
nm=lambda d:(F[d]['en']+' '+' '.join(a for a in F[d]['alias'][:6] if a.isascii())).lower() if d in F else d
T={}
for l in open(SP+'truth.txt',encoding='utf8'):
    if l[0]!='#': k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
FEAST={'14','18','20','21','22','23','24','25','26','50','2','5','7','8','9'}; WHOLE=re.compile('meals|thali|combo|platter')
def within(a,b): w=min(a[2],b[2])-max(a[0],b[0]); h=min(a[3],b[3])-max(a[1],b[1]); A=(a[2]-a[0])*(a[3]-a[1]); return max(0,w)*max(0,h)/A if A>0 else 0
area=lambda a:(a[2]-a[0])*(a[3]-a[1])
def place(X,R,find=.3,clear=.45,low=0.,lowfind=.5,join=.6):
    S=[(a,q,r) for (a,q),r in zip(X,R) if q>=find and r]; keep=[]
    for i,(a,q,r) in enumerate(S):
        ins=[x for j,x in enumerate(S) if j!=i and area(x[0])<area(a)*.6 and within(x[0],a)>.85]
        if len(ins)<2 or (r[0][1]>=clear and all(x[2][0][0]!=r[0][0] for x in ins) and sum(area(x[0]) for x in ins)<area(a)*.3 and not WHOLE.search(r[0][0])): keep.append((a,q,r))
    G={}
    for a,q,r in sorted(keep,key=lambda x:-x[1]*x[2][0][1]):
        t=r[0]; k=t[0] if t[1]>=clear else next((d for d,p in r[:4] if d in G and p>=t[1]*join),t[0])
        if k not in G and t[1]<low and q<lowfind: continue
        G.setdefault(k,[]).append((a,q,r))
    out=[]
    for k,L in G.items():
        r=L[0][2]; out.append((k,[d for d,_ in r if d!=k][:7],dict(r)[k]))
    return out[:14]
def score(P,**o):
    res={}
    for g in ('everyday','feast'):
        h=a=c=e=n=o7=sureok=sure=0
        for k,t in T.items():
            if (k in FEAST)!=(g=='feast') or k not in P: continue
            X,R=P[k]; L=place(X,R[:len(X)],**o)
            if not L and R[-1][0][1]>=.3: L=[(R[-1][0][0],[d for d,_ in R[-1][1:7]],R[-1][0][1])]
            N=[nm(x[0]) for x in L]; O=[nm(x[0])+' '+' '.join(nm(d) for d in x[1]) for x in L]; m=[any(x.search(y) for y in N) for x in t]; h+=sum(m); a+=len(m); c+=all(m); n+=1; e+=sum(not any(x.search(y) for x in t) for y in N); o7+=sum(any(x.search(y) for y in O) for x in t)
            for y,x in zip(N,L):
                if x[2]>=o.get('clear',.45): sure+=1; sureok+=any(z.search(y) for z in t)
        res[g]=(round(100*h/a,1),round(100*o7/a,1),f'{c}/{n}',e,round(100*sureok/max(1,sure)),sure)
    return res
if __name__=='__main__':
    P=pickle.load(open(sys.argv[1] if len(sys.argv)>1 else 'plates.pkl','rb')); print('found first | found or offered | complete | extra | right when sure, of')
    for find,low,lf in itertools.product((.3,.35,.4,.5),(0,.15,.25,.35),(.5,.7)): 
        if low==0 and lf==.7: continue
        print(find,low,lf,score(P,find=find,low=low,lowfind=lf))
