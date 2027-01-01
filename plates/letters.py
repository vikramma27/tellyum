"""letters.py: as judge.py, but every place, and it only writes down what was said.
judge.py <port> <name> <spots.tsv>: the small model as a judge over our reader's eight names, for every place. It answers with one letter; how sure it is of each letter is joined with how sure our reader is.
Asked twice, in two orders, because small models like the first of a list. How much its word counts is chosen on the other plates, one plate left out at a time."""
import base64,io,json,math,random,re,sys,time,urllib.request
from PIL import Image
port,name,tsv=sys.argv[1:4]; random.seed(7); T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
L=[l.rstrip('\n').split('\t') for l in open(tsv,encoding='utf8')]; L=[x for x in L if x[0] in T and x[3]]; ABC='ABCDEFGH'; R=[]; began=time.time(); calls=0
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
    o=Image.open(f'plates/pics/{k}.jpg').convert('RGB'); nx=(a[2]-a[0])*.06; ny=(a[3]-a[1])*.06; q=o.crop((int(max(0,a[0]-nx)*o.width),int(max(0,a[1]-ny)*o.height),int(min(1,a[2]+nx)*o.width),int(min(1,a[3]+ny)*o.height))).resize((40,40),Image.BOX).crop((8,8,32,32)); sat=sorted(0 if max(p)==0 else (max(p)-min(p))/max(p) for p in q.getdata())[288]
    S=[n for n,_ in c]; random.shuffle(S); one=ask(d,S); two=ask(d,S[::-1]); z={n:(one[n]+two[n])/2 for n in one}; s=math.log(sum(math.exp(v) for v in z.values()))
    R.append('\t'.join([k,box,sure,str(sat),'|'.join(f'{n}~{p}~{z[n]-s}' for n,p in c)]))
open('letters.tsv','w',encoding='utf8').write('\n'.join(R)+'\n'); print(len(R),calls,(time.time()-began)/calls)
