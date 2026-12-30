# Between two rounds: python blend.py <a> <b> <share of b> <out>. The later round began where the earlier one ended, so the way between them is a reader too.
import sys,torch
a,b=(torch.load(f'nets/{n}.pt',map_location='cpu',weights_only=False) for n in sys.argv[1:3]); k=float(sys.argv[3]); o=dict(b)
print({x:(type(v).__name__,getattr(v,'shape',None) or (len(v) if hasattr(v,'__len__') else v)) for x,v in a.items()})
assert set(a['net'])==set(b['net']); o['net']={n:((1-k)*a['net'][n].float()+k*v.float()).to(v.dtype) for n,v in b['net'].items()}
ia={str(x):i for i,x in enumerate(a['ids'])}; W=b['W'].float().clone(); B=b['b'].float().clone(); Wa=a['W'].float(); ax=0 if W.shape[0]==len(b['ids']) else 1; m=0
sa,sb=float(a['scale']),float(b['scale'])
for j,x in enumerate(b['ids']):
    i=ia.get(str(x))
    if i is None: continue
    m+=1; s=(j,) if ax==0 else (slice(None),j); t=(i,) if ax==0 else (slice(None),i); W[s]=(1-k)*Wa[t]*sa/sb+k*W[s]; B[j]=(1-k)*a['b'][i].float()+k*B[j]
o['W']=W.to(b['W'].dtype); o['b']=B.to(b['b'].dtype); torch.save(o,f'nets/{sys.argv[4]}.pt'); print(m,'of',len(b['ids']),'shared; scales',sa,sb)
