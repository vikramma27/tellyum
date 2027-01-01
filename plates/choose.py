"""choose.py <folder>: counts every way, and the way that would have been chosen on the other plates."""
import glob,os,re,sys
T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l:
        k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
W={}
for f in glob.glob(sys.argv[1]+'/*.tsv'):
    d={}
    for l in open(f,encoding='utf8'):
        k,_,a,o=l.rstrip('\n').split('\t'); g=[x.rsplit('~',1)[0] for x in a.split('|') if x]; m=[x for x in o.split('|') if x]; h=[[i for i,n in enumerate(g) if r.search(n)] for r in T[k]]; used={i for x in h for i in x}
        d[k]=(sum(map(bool,h)),sum(bool(x) or any(r.search(n) for n in m) for x,r in zip(h,T[k])),len(g)-len(used),all(h))
    W[os.path.basename(f)[:-4]]=d
ks=sorted(W['none']); tot=lambda d,K:[sum(d[k][i] for k in K) for i in range(4)]; worth=lambda d,K:(lambda t:t[0]-.5*t[2])(tot(d,K))
for n in sorted(W,key=lambda n:-worth(W[n],ks))[:14]+['none','join g0.0 t0.8 w0.7 one','join g0.4 t0.8 w0.7 one']: print(f'{n:28}',tot(W[n],ks))
for folds in (len(ks),5,2):
    s=[0]*4; c={}
    for i in range(folds):
        out=ks[i::folds]; rest=[k for k in ks if k not in out]; b=max(sorted(W),key=lambda n:worth(W[n],rest)); c[b]=c.get(b,0)+1; s=[x+y for x,y in zip(s,tot(W[b],out))]
    print(f'chosen on the other plates, {folds} parts:',s,c)
print('right at once, right with one touch, wrong on the list, plates with nothing missed; foods',sum(len(T[k]) for k in ks))
