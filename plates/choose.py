"""choose.py <port> <name> <ours.tsv>: the seeing model gets the names our own reader thinks possible, and says which are really on the plate. Counted like ask.py."""
import base64,json,re,sys,time,urllib.request,os
port,name,tsv=sys.argv[1:4]; G={}
for l in open(tsv,encoding='utf8'):
    k,_,a,o=l.rstrip('\n').split('\t'); mine=[x.rsplit('~',1)[0] for x in a.split('|') if x]; G[k]=(mine,list(dict.fromkeys(mine+[x for x in o.split('|') if x]))[:30])
def ask(f,names):
    b=base64.b64encode(open(f,'rb').read()).decode()
    p="Look at this photo of a meal, most likely Indian. These foods may be on it:\n"+"\n".join("- "+n for n in sorted(names))+"\nWhich of them do you really see? Leave out every one that is not there. If two names fit the same food, give only the better one. Answer with JSON only."
    s={"type":"object","properties":{"foods":{"type":"array","maxItems":12,"items":{"type":"string","enum":names}}},"required":["foods"]}
    q={"messages":[{"role":"user","content":[{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+b}},{"type":"text","text":p}]}],"temperature":0,"max_tokens":300,"chat_template_kwargs":{"enable_thinking":False},"response_format":{"type":"json_schema","json_schema":{"name":"plate","schema":s}}}
    r=json.load(urllib.request.urlopen(urllib.request.Request(f'http://127.0.0.1:{port}/v1/chat/completions',json.dumps(q).encode(),{'Content-Type':'application/json'}),timeout=900))['choices'][0]['message']['content']
    try: return list(dict.fromkeys(json.loads(r[r.find('{'):r.rfind('}')+1])['foods']))
    except Exception: return [n for n in names if '"'+n+'"' in r]
T={}
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]!='#' and '|' in l: k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
def count(S):
    h=a=e=s=0
    for k,got in S.items():
        used={g for rx in T[k] for g in got if rx.search(g)}; h+=sum(any(rx.search(g) for g in got) for rx in T[k]); a+=len(T[k]); e+=len(got)-len(used); s+=len(got)
    return f"found {h}/{a} = {100*h/a:.1f} %, wrong {e} of {s}"
A={};B={};t=time.time(); log=[]
for k,(mine,names) in G.items():
    f=f'plates/pics/{k}.jpg'
    if k not in T or not os.path.exists(f) or not names: continue
    B[k]=mine; A[k]=ask(f,names); log.append(f"{k}: {A[k]} OURS {mine}"); print(log[-1],flush=True)
both={k:[x for x in B[k] if x in A[k]] or B[k][:1] for k in A}; either={k:list(dict.fromkeys(B[k]+A[k])) for k in A}
r=f"{name}, {len(A)} plates, {(time.time()-t)/len(A):.0f} s a plate\nours alone: {count(B)}\nmodel chooses: {count(A)}\nonly where both agree: {count(both)}\neither: {count(either)}"; print(r); open('result.txt','w').write(r+'\n'+'\n'.join(log))
