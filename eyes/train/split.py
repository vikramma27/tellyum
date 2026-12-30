import json,re,hashlib,os
SP='work/'; from dishmap import IDS
who=lambda s:re.sub(r'\W+','',re.sub('<[^>]+>','',s or '')).lower(); h=lambda s:int(hashlib.md5(('t'+s).encode()).hexdigest(),16)%100
lab=json.load(open(SP+'eyes/labels.json',encoding='utf8')); DM=json.load(open('../../eyes/dishes.json',encoding='utf8')); W={}
for l in open(SP+'eyes/pics/list.jsonl',encoding='utf8'): x=json.loads(l); W[str(x['id'])]=who(x.get('who') or x.get('artist'))
E=[]
for k,d in lab.items():
    f=[x for x in (d if isinstance(d,list) else DM.get(d,[])) if x in IDS] if d else []; p=SP+f'eyes/pics/{k}.jpg'
    if f and os.path.exists(p): E.append((p,f,W.get(k,k),'eyes'))
for l in open(SP+'alike/list.jsonl',encoding='utf8'):
    x=json.loads(l); d=x['dish']; f=[d]+(['dragon_chicken'] if d=='schezwan_chicken' else []); p=SP+f"alike/pics/{x['id']}.jpg"
    if d in IDS and os.path.exists(p): E.append((p,f,who(x['who']),'alike'))
tw={e[2] for e in E if h(e[2])<45}; te=[e for e in E if e[2] in tw]; tr=[e for e in E if e[2] not in tw]
json.dump({'test':te,'train':tr,'who':sorted(tw)},open('split.json','w')); import collections
print(len(E),'photos; test',collections.Counter(e[3] for e in te),'train',collections.Counter(e[3] for e in tr),len(tw),'photographers only in the test')
