# The sealed exam: 25 plates sorted by eye before the reader existed, taken once with the very files of the phone. python exam.py
import sys,re,runpy,pickle,os,json
E='work/plates/exam/'; assert not os.path.exists('exam.pkl'),'already taken'
sys.argv=['x','nets/finder','ship']; import plates as pe,numpy as np
from PIL import Image,ImageOps
from company import shift; import rules
T={}
for l in open(E+'truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
P={}; fs={os.path.splitext(f)[0]:f for f in os.listdir(E+'pics')}
for k in T:
    im=ImageOps.exif_transpose(Image.open(E+'pics/'+fs[k])).convert('RGB'); im.thumbnail((1600,1600),Image.BICUBIC); X=pe.find(im); R=pe.soft(pe.look([pe.crop(im,a) for a,_ in X]+[im])@pe.W.T+pe.B); P[k]=([(list(map(float,a)),q) for a,q in X],[[(pe.ids[i],float(r[i])) for i in np.argsort(-r)[:12]] for r in R])
pickle.dump((P,{k:[x.pattern for x in v] for k,v in T.items()}),open('exam.pkl','wb')); rules.T=T; rules.FEAST=set(); s=rules.score(shift(P),find=.3,low=.15,lowfind=.5) if False else None
h=a=e=n=o=c=so=su=0; Q=shift(P)
for k,t in T.items():
    X,R=Q[k]; L=rules.place(X,R[:len(X)],find=.3,low=.15,lowfind=.5)
    if not L and R[-1][0][1]>=.3: L=[(R[-1][0][0],[d for d,_ in R[-1][1:7]],R[-1][0][1])]
    N=[rules.nm(x[0]) for x in L]; O=[rules.nm(x[0])+' '+' '.join(rules.nm(d) for d in x[1]) for x in L]; m=[any(x.search(y) for y in N) for x in t]; h+=sum(m); a+=len(m); c+=all(m); n+=1; e+=sum(not any(x.search(y) for x in t) for y in N); o+=sum(any(x.search(y) for y in O) for x in t)
    for y,x in zip(N,L):
        if x[2]>=.45: su+=1; so+=any(z.search(y) for z in t)
print(f'exam: {n} plates, {a} foods; first {h} = {100*h/a:.1f} %, named or offered {o} = {100*o/a:.1f} %, complete {c}, extra {e}, right when sure {so} of {su}')
