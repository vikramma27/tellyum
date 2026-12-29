"""fetch.py <dishes.json> <folder> <most per dish>: freely licensed photos from Wikimedia Commons, once"""
import sys,json,time,random,urllib.request,urllib.parse,os,threading,queue
D,O,most=json.load(open(sys.argv[1])),sys.argv[2],int(sys.argv[3]); H={'User-Agent':'food-photo-bench/1.0'}; lock=threading.Lock(); M=O+'/list.jsonl'; have={json.loads(l)['id'] for l in open(M,encoding='utf-8')} if os.path.exists(M) else set(); out=open(M,'a',encoding='utf-8')
def get(u):
    for k in range(9):
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=H),timeout=40).read()
        except urllib.error.HTTPError as e:
            if e.code==404: return None
            w=float(e.headers.get('retry-after') or 2)+.3*k; print('wait',e.code,w,flush=True) if w>10 else None; time.sleep(w)
        except Exception: time.sleep(3*(k+1))
def api(**q): b=get('https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode({'action':'query','format':'json',**q})); return json.loads(b) if b else {}
def one(dish):
    r=random.Random(dish); cats=['Category:'+dish]; more=[x['title'] for x in api(list='categorymembers',cmtype='subcat',cmlimit=25,cmtitle='Category:'+dish).get('query',{}).get('categorymembers',[])]; l=[]
    for c in cats+more[:6]:
        if len(l)>=45: break
        p=[p for p in api(generator='categorymembers',gcmtype='file',gcmlimit=200,gcmtitle=c,prop='imageinfo',iiprop='url|mime|extmetadata',iiurlwidth=500,iiextmetadatafilter='LicenseShortName|Artist').get('query',{}).get('pages',{}).values() if p.get('imageinfo') and p['imageinfo'][0].get('mime')=='image/jpeg']; r.shuffle(p); l+=[(c,x) for x in p]
    n=0; per={}
    for c,p in l:
        if n>=most: break
        x=p['imageinfo'][0]; who=x.get('extmetadata',{}).get('Artist',{}).get('value','?')[:200]
        if per.get(who,0)>=5: continue
        i=p['pageid']; f=f'{O}/{i}.jpg'
        with lock:
            if i in have: continue
            have.add(i)
        b=get(x.get('thumburl') or x['url'])
        if not b: continue
        open(f,'wb').write(b); per[who]=per.get(who,0)+1; n+=1
        with lock: out.write(json.dumps({'id':i,'dish':dish,'who':who,'title':p['title'],'cat':c,'licence':x.get('extmetadata',{}).get('LicenseShortName',{}).get('value','?')},ensure_ascii=False)+'\n'); out.flush()
        time.sleep(1.5)
    print(dish,n,flush=True)
got={}
if os.path.exists(M):
    for x in open(M,encoding='utf-8'): x=json.loads(x)['dish']; got[x]=got.get(x,0)+1
q=queue.Queue(); [q.put(d) for d in D if got.get(d,0)<20]
def work():
    while True:
        try: d=q.get_nowait()
        except queue.Empty: return
        try: one(d)
        except Exception as e: print('failed',d,repr(e)[:120],flush=True)
t=[threading.Thread(target=work) for _ in range(1)]; [x.start() for x in t]; [x.join() for x in t]; print('done',len(have))
