"""learn.py <numbers.npz> [names.npz] : unseen photographers, five folds"""
import sys,json,hashlib,os,numpy as np
z=dict(np.load(sys.argv[1])); u=np.unique(z['id'],return_index=True)[1]; z={k:v[u] for k,v in z.items()}; N=np.load('names.npz'); ids=list(N['ids']); at={s:i for i,s in enumerate(ids)}; D=json.load(open('dishes.json')); M={}
for l in open('pics/list.jsonl',encoding='utf-8'): x=json.loads(l); M[x['id']]=x
label=json.load(open('sorted.json'))   # id -> dish or foods, or "" to leave out
unit=lambda a:a/np.linalg.norm(a,axis=1,keepdims=True); X=unit(z['whole']+z['middle']); T=N['T']; keep=[]; R=[]; who=[]
for k,i in enumerate(z['id']):
    d=label.get(str(i),'' if label else M[int(i)]['dish'])
    r=[at[f] for f in (d if isinstance(d,list) else D.get(d,[])) if f in at] if d else []
    if r: keep.append(k); R.append(r); who.append(M[int(i)]['who'])
X=X[keep]; fold=np.array([int(hashlib.md5(w.encode()).hexdigest(),16)%5 for w in who]); print(len(X),'photos',len(set(who)),'photographers',len({tuple(r) for r in R}),'dishes',len(ids),'foods to choose from')
G=np.zeros((len(X),len(ids)),bool)
for k,r in enumerate(R): G[k,r]=True
cnt={}; 
for r in R: cnt[tuple(r)]=cnt.get(tuple(r),0)+1
w8=np.array([cnt[tuple(r)]**-.4 for r in R]); w8/=w8.mean()
def soft(S): S=S-S.max(1,keepdims=True); E=np.exp(S); return E/E.sum(1,keepdims=True)
def fit(tr,scale,lam,steps=250,lr=.15,start=None):
    mu=X[tr].mean(0); W0=(scale*T).T.astype(np.float32); W=W0.copy(); b=np.zeros(len(ids),np.float32); A=X[tr]; g=G[tr]; w=w8[tr][:,None]; m=v=0; mb=vb=0
    for s in range(1,steps+1):
        P=soft(A@W+b); Q=P*g; Q/=Q.sum(1,keepdims=True)+1e-9; E=(P-Q)*w/len(A); dW=A.T@E+lam*(W-W0); db=E.sum(0)+lam*.1*b
        m=.9*m+.1*dW; v=.99*v+.01*dW**2; W-=lr*(m/(1-.9**s))/(np.sqrt(v/(1-.99**s))+1e-6)*(1-s/steps*.9); mb=.9*mb+.1*db; vb=.99*vb+.01*db**2; b-=lr*.3*(mb/(1-.9**s))/(np.sqrt(vb/(1-.99**s))+1e-6)*(1-s/steps*.9)
    return W.astype(np.float32),b
def rate(P): o=np.argsort(-P,1)[:,:6]; h=np.take_along_axis(G,o,1); return [round(100*float(h[:,:k].any(1).mean()),1) for k in(1,3,5,6)]
def cross(scale,lam):
    P=np.zeros(G.shape,np.float32)
    for k in range(5): te=fold==k; W,b=fit(np.where(~te)[0],scale,lam); P[te]=soft(X[te]@W+b)
    return P
if __name__=='__main__':
    print('names only',rate(X@T.T)); best=None
    for scale in (40,80):
        for lam in (1e-6,1e-5,1e-4):
            P=cross(scale,lam); r=rate(P); print(scale,lam,r,flush=True)
            if best is None or r[0]+r[3]>best[0]: best=(r[0]+r[3],scale,lam,P)
    _,scale,lam,P=best; top=P.argmax(1); ok=G[np.arange(len(P)),top]; c=P.max(1)
    for t in(.3,.5,.6,.7,.8,.9,.95): s=c>=t; print(f'sure from {t}: {100*s.mean():.0f} % of photos, right {100*ok[s].mean():.1f} %')
    np.savez('last.npz',P=P.astype(np.float16),top=top,ok=ok,id=z['id'][keep],scale=scale,lam=lam)
