"""crops.py <port> <name> <spots.tsv>: one place of a plate at a time; the model picks one of the eight names our reader thinks likeliest. Right = the name is on that plate by truth.txt. Both are counted on the same places."""
import base64,io,json,random,re,sys,time,urllib.request
from PIL import Image
port,name,tsv=sys.argv[1:4]; random.seed(7); T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
def ask(im,names):
    b=io.BytesIO(); im.save(b,'JPEG',quality=92); d=base64.b64encode(b.getvalue()).decode()
    q={"messages":[{"role":"user","content":[{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+d}},{"type":"text","text":"This is a part of a photo of a meal, most likely Indian. Which of these is the food in the middle?\n"+"\n".join("- "+n for n in names)+"\nAnswer with JSON only."}]}],"temperature":0,"max_tokens":40,"chat_template_kwargs":{"enable_thinking":False},"response_format":{"type":"json_schema","json_schema":{"name":"food","schema":{"type":"object","properties":{"food":{"type":"string","enum":names}},"required":["food"]}}}}
    r=json.load(urllib.request.urlopen(urllib.request.Request(f'http://127.0.0.1:{port}/v1/chat/completions',json.dumps(q).encode(),{'Content-Type':'application/json'}),timeout=600))['choices'][0]['message']['content']; return json.loads(r)['food']
L=[l.rstrip('\n').split('\t') for l in open(tsv,encoding='utf8')]; L=[x for x in L if float(x[2])>=.4 and x[0] in T and x[3]]; random.shuffle(L); L=L[:160]
o=m=both=best=n=uo=um=un=0; first=0; t=time.time(); log=[]
for k,box,sure,names in L:
    c=[(x.rsplit('~',1)[0],float(x.rsplit('~',1)[1])) for x in names.split('|')]; N=[x[0] for x in c]; S=N[:]; random.shuffle(S); im=Image.open(f'plates/pics/{k}.jpg').convert('RGB'); a=[float(z) for z in box.split(',')]; mx=(a[2]-a[0])*.15; my=(a[3]-a[1])*.15
    im=im.crop((int(max(0,a[0]-mx)*im.width),int(max(0,a[1]-my)*im.height),int(min(1,a[2]+mx)*im.width),int(min(1,a[3]+my)*im.height))); f=448/max(im.size); im=im.resize((max(28,round(im.width*f)),max(28,round(im.height*f))))
    g=ask(im,S); ok=lambda x:any(rx.search(x) for rx in T[k]); n+=1; x,y=ok(N[0]),ok(g); o+=x; m+=y; both+=x and y; best+=any(map(ok,N)); first+=g==S[0]
    if c[0][1]<.45: un+=1; uo+=x; um+=y
    log.append(f"{k} ours {N[0]} {c[0][1]:.2f} {'ok' if x else '-'} | model {g} {'ok' if y else '-'}")
r=f"{name}: {n} places, ours right {o} = {100*o/n:.1f} %, model right {m} = {100*m/n:.1f} %, both {both}, possible at best {best}\nwhere ours is unsure: {un} places, ours {uo}, model {um}; took the first of the list {first} times; {(time.time()-t)/n:.1f} s a place"; print(r); open('result.txt','w').write(r+'\n'+'\n'.join(log))
