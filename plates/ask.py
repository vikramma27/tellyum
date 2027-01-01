"""ask.py <port> <name> [photos...]: shows each plate to a seeing model behind llama-server, and counts what it found."""
import base64,json,re,sys,time,urllib.request,os
port,name=sys.argv[1:3]; only=sys.argv[3:]
# No example foods in here: small models repeat them instead of looking.
P=("List every separate food in this photo of a meal, most of them Indian or South Indian. Look first, then name each one by its exact everyday dish name, with its kind if you can see it. Name only what is really in the photo. "
"One entry for each kind of food; do not list the same food twice. count: how many pieces of it are there, with halves and cut pieces put together into whole ones (two halves of an egg are 1); for food that is not in pieces, such as rice or curry, 1. grams: your estimate of the weight of all of it. Leave out plates, spoons, hands and leaves used as plates. Answer with JSON only, like {\"foods\": [{\"name\": \"...\", \"count\": 1, \"grams\": 100}]}")
SCHEMA={"type":"object","properties":{"foods":{"type":"array","maxItems":14,"items":{"type":"object","properties":{"name":{"type":"string","maxLength":40},"count":{"type":"number"},"grams":{"type":"integer"}},"required":["name","count","grams"]}}},"required":["foods"]}
def ask(f):
    b=base64.b64encode(open(f,'rb').read()).decode()
    q={"messages":[{"role":"user","content":[{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+b}},{"type":"text","text":P}]}],"temperature":0,"max_tokens":500,"repeat_penalty":1.05,"chat_template_kwargs":{"enable_thinking":False},"response_format":{"type":"json_schema","json_schema":{"name":"plate","schema":SCHEMA}}}
    r=json.load(urllib.request.urlopen(urllib.request.Request(f'http://127.0.0.1:{port}/v1/chat/completions',json.dumps(q).encode(),{'Content-Type':'application/json'}),timeout=900)); return r['choices'][0]['message']['content'],r.get('timings',{})
def read(t):
    try: return json.loads(t[t.find('{'):t.rfind('}')+1])['foods']
    except Exception: return [{'name':a,'count':float(b),'grams':0} for a,b in re.findall(r'"name":\s*"([^"]+)",\s*"count":\s*([\d.]+)',t)]
if __name__=='__main__':
    if only:
        for f in only: t=time.time(); a,m=ask(f); print(os.path.basename(f),round(time.time()-t),'s',[(x['name'],x['count'],x.get('grams')) for x in read(a)],flush=True)
        sys.exit()
    hit=all_=extra=said=ch=cn=whole=0; n=0; t0=time.time(); log=[]
    for l in open('plates/truth.txt',encoding='utf8'):
        if l[0]=='#': continue
        k,rest=l.split('|',1); k=k.strip(); f=f'plates/pics/{k}.jpg'
        if not os.path.exists(f): continue
        try: a,_=ask(f)
        except Exception as e: print(k,'failed',e); continue
        got=read(a); used=set(); miss=[]; n+=1
        for it in rest.split(';'):
            it=it.strip(); c=None
            if re.search(r'=\d+$',it): it,c=it.rsplit('=',1)
            rx=re.compile('|'.join(re.escape(w.strip()) for w in it.split('/')),re.I); m=[i for i,g in enumerate(got) if rx.search(g['name'])]; all_+=1
            if m:
                hit+=1; used|=set(m)
                if c: cn+=1; ch+=any(abs(got[i]['count']-int(c))<.01 for i in m)
            else: miss.append(it.split('/')[0])
        whole+=not miss; said+=len(got); extra+=len(got)-len(used)
        s=f"{k}: {[(g['name'],g['count'],g.get('grams')) for g in got]} MISSED {miss} EXTRA {[g['name'] for i,g in enumerate(got) if i not in used]}"; print(s,flush=True); log.append(s)
    r=f"{name}: {n} plates, found {hit}/{all_} foods = {100*hit/max(1,all_):.1f} %, nothing missed on {whole}, counts right {ch}/{cn}, not on my list {extra} of {said}, {(time.time()-t0)/max(1,n):.0f} s a plate"; print(r); open('result.txt','w').write(r+'\n'+'\n'.join(log))
