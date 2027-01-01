"""judge.py <port> <name> <spots.tsv>: the small model as a judge over our reader's eight names, for every place. It answers with one letter; how sure it is of each letter is joined with how sure our reader is.
Asked twice, in two orders, because small models like the first of a list. How much its word counts is chosen on the other plates, one plate left out at a time."""
import base64,io,json,math,random,re,sys,time,urllib.request
from PIL import Image
port,name,tsv=sys.argv[1:4]; random.seed(7); T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
L=[l.rstrip('\n').split('\t') for l in open(tsv,encoding='utf8')]; L=[x for x in L if float(x[2])>=.4 and x[0] in T and x[3]]; ABC='ABCDEFGH'; R=[]; began=time.time(); calls=0
def ask(d,names):
    global calls; calls+=1
    q={"messages":[{"role":"user","content":[{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+d}},{"type":"text","text":"This is a part of a photo of a meal, most likely Indian. Which of these is the food in the middle?\n"+"\n".join(f"{ABC[i]}. {n}" for i,n in enumerate(names))+"\nAnswer with one letter."}]}],"temperature":0,"max_tokens":1,"logprobs":True,"top_logprobs":30,"chat_template_kwargs":{"enable_thinking":False}}
    r=json.load(urllib.request.urlopen(urllib.request.Request(f'http://127.0.0.1:{port}/v1/chat/completions',json.dumps(q).encode(),{'Content-Type':'application/json'}),timeout=600)); p={}
    for t in r['choices'][0]['logprobs']['content'][0]['top_logprobs']:
        c=t['token'].strip()
        if len(c)==1 and c in ABC: p[c]=max(p.get(c,-99),t['logprob'])
    low=min(p.values(),default=-9)-1; return {n:p.get(ABC[i],low) for i,n in enumerate(names)}
for k,box,sure,c in L:
    c=[(x.rsplit('~',1)[0],float(x.rsplit('~',1)[1])) for x in c.split('|')]; im=Image.open(f'plates/pics/{k}.jpg').convert('RGB'); a=[float(z) for z in box.split(',')]; mx=(a[2]-a[0])*.15; my=(a[3]-a[1])*.15
    im=im.crop((int(max(0,a[0]-mx)*im.width),int(max(0,a[1]-my)*im.height),int(min(1,a[2]+mx)*im.width),int(min(1,a[3]+my)*im.height))); f=448/max(im.size); im=im.resize((max(28,round(im.width*f)),max(28,round(im.height*f)))); b=io.BytesIO(); im.save(b,'JPEG',quality=92); d=base64.b64encode(b.getvalue()).decode()
    S=[n for n,_ in c]; random.shuffle(S); one=ask(d,S); two=ask(d,S[::-1]); z={n:(one[n]+two[n])/2 for n in one}; s=math.log(sum(math.exp(v) for v in z.values()))
    R.append((k,[(n,math.log(max(p,1e-4)),z[n]-s,any(rx.search(n) for rx in T[k])) for n,p in c],c[0][1]))
def pick(r,a,t): return max(r[1],key=lambda x:x[1] if r[2]>=t else (1-a)*x[1]+a*x[2])[3]
grid=[(a/10,t) for a in range(11) for t in (.45,.6,.8,2)]; ks=sorted({r[0] for r in R}); best={k:max(grid,key=lambda g:(sum(pick(r,*g) for r in R if r[0]!=k),-g[1],-g[0])) for k in ks}
n=len(R); o=[pick(r,0,2) for r in R]; m=[pick(r,1,2) for r in R]; j=[pick(r,*best[r[0]]) for r in R]; un=[i for i,r in enumerate(R) if r[2]<.45]; p=lambda x:f'{sum(x)} = {100*sum(x)/max(1,len(x)):.1f} %'
t=f"{name}: {n} places, {len(ks)} plates. Ours {p(o)}, model alone {p(m)}, **together {p(j)}** (right name among the eight: {p([any(x[3] for x in r[1]) for r in R])})\nmended {sum(b and not a for a,b in zip(o,j))}, spoilt {sum(a and not b for a,b in zip(o,j))}; where ours is unsure ({len(un)}): ours {sum(o[i] for i in un)}, together {sum(j[i] for i in un)}\nshare of its word and up to which certainty it is asked: {sorted(set(best.values()))}; {(time.time()-began)/calls:.1f} s a question; only asked below .6: {p([pick(r,.5,.6) for r in R])} with half a word"
print(t); open('result.txt','w',encoding='utf8').write(t+'\n'+json.dumps(R))
