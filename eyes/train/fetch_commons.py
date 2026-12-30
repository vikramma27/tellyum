# Photos of dishes no set has, by name, from Wikimedia Commons (free licences). Kept with title, author and licence. Labels are checked later.
import json,urllib.request,urllib.parse,os,re,time,zipfile,concurrent.futures as cf,threading
D='''sambar|rasam|sambar rice=sambar rice,sambar sadam|rasam rice|curd rice=curd rice,thayir sadam|lemon rice=lemon rice india,chitranna|tamarind rice=tamarind rice,puliyodarai,pulihora|tomato rice|coconut rice=coconut rice india|bisi bele bath|vangi bath|ven pongal|sweet pongal=sakkarai pongal,sweet pongal|puttu|parotta=parotta,kerala porotta|kothu parotta=kothu parotta,kottu roti|avial|poriyal=poriyal,thoran|kootu=kootu curry|aviyal|olan|erissery|kaalan|pulissery|moru curry|keerai=keerai masiyal,keerai kootu|vatha kuzhambu=kuzhambu,vatha kulambu|meen kuzhambu=meen kuzhambu,kerala fish curry|fish fry=fish fry india,meen varuval|karimeen pollichathu|chicken 65|pepper chicken|chilli chicken|tandoori chicken|grilled chicken|barbecue chicken=barbecue chicken|dragon chicken|chicken lollipop|chettinad chicken|chicken sukka=chicken sukka,kori sukka|chicken ghee roast=ghee roast chicken|chicken kebab=chicken kebab|chicken tikka|malai tikka|butter chicken|chicken korma|kadai chicken|chicken fry=chicken fry india,chicken varuval|mutton curry=mutton curry,lamb curry india|mutton chukka=mutton sukka,mutton chukka|mutton biryani|dindigul biryani|ambur biryani|hyderabadi biryani|thalassery biryani|egg biryani|chicken biryani|egg curry|boiled egg|egg podimas=egg bhurji|kaldosai=dosa egg|plain dosa=dosa|ghee roast dosa=ghee roast dosa,paper dosa|onion dosa|pesarattu|adai=adai dosa|neer dosa|appam|idiyappam|kuzhi paniyaram|rava idli|kanchipuram idli|podi idli|idli upma|upma|rava kesari=kesari bath,rava kesari|semiya upma|semiya payasam=payasam|bonda|mysore bonda|bajji=bajji,mirchi bajji|masala vada|medu vada|rasa vada|sambar vada|dahi vada|sundal|murukku|thattai|seedai|adhirasam|kozhukattai=kozhukattai,modak|kolukattai|jangiri|mysore pak|coconut chutney|tomato chutney|mint chutney|idli podi|beetroot poriyal|cabbage poriyal=cabbage thoran|beans poriyal=beans poriyal,beans thoran|carrot poriyal|potato fry=potato roast india,urulai roast|raw banana fry=vazhakkai|ladies finger fry=bhindi fry,okra india|brinjal curry=ennai kathirikai,baingan curry|bitter gourd fry=karela fry,pavakka|drumstick sambar|appalam=papadum|banana leaf meal=sadya,banana leaf meal|tamil meals=south indian meals,south indian thali|kerala sadya|andhra meals|filter coffee|buttermilk=neer mor|ragi mudde|ragi kali|kanji=rice kanji,rice gruel|jackfruit curry|kadala curry|kerala beef fry|prawn masala=prawn curry,prawn masala|crab curry|squid fry|gobi 65|gobi manchurian|paneer 65|paneer tikka|chilli paneer|mushroom biryani|veg biryani|ghee rice|jeera rice|turmeric rice=turmeric rice,yellow rice|white rice=cooked rice|chapati|poori=puri food|dal tadka|sprouts salad|pumpkin seeds|raw onion slices=sliced onion|hot chips=banana chips,potato chips india|soya chunks|channa masala|fried rice|schezwan chicken|hakka noodles|kung pao chicken|sweet and sour chicken|mapo tofu|dim sum|xiaolongbao|lasagna|risotto|carbonara=spaghetti carbonara|gnocchi|minestrone|bruschetta'''
OUT='packs/wild2.part'; NOTES=open('packs/wild2.jsonl','w',encoding='utf8'); lock=threading.Lock(); U={'User-Agent':'photo-study/1.0'}; last=[0.]
def get(u,t=30):
    for k in range(4):
        with lock:
            w=.12-(time.time()-last[0]); time.sleep(max(0,w)); last[0]=time.time()
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=U),timeout=t).read()
        except Exception as e:
            if getattr(e,'code',0)==404: return None
            time.sleep(4*(k+1))
ask=threading.Lock()
def find(q):
    u='https://commons.wikimedia.org/w/api.php?'+urllib.parse.urlencode({'action':'query','format':'json','generator':'search','gsrsearch':q+' filetype:bitmap','gsrnamespace':6,'gsrlimit':90,'prop':'imageinfo','iiprop':'url|extmetadata','iiurlwidth':400,'iiextmetadatafilter':'LicenseShortName|Artist'})
    for k in range(25):
        with ask: r=json.loads(get(u) or '{"error":1}'); time.sleep(1.5 if 'error' not in r else 20)
        if 'error' not in r: break
    q=r.get('query') if isinstance(r,dict) else 0; P=q.get('pages',{}) if isinstance(q,dict) else {}; P=P.values() if isinstance(P,dict) else P
    X=lambda i,k:(((i.get('extmetadata') or {}).get(k) or {}).get('value') or '') if isinstance(i.get('extmetadata') or {},dict) else ''
    return [(p['title'],i['thumburl'],X(i,'LicenseShortName'),re.sub('<[^>]+>','',X(i,'Artist'))[:120].strip()) for p in P for i in (p.get('imageinfo') or []) if 'thumburl' in i]
z=zipfile.ZipFile(OUT,'w'); M=[]; seen=set()
jobs=[(d.split('=')[0].strip(),q) for d in D.split('|') for q in (d.split('=')[1].split(',') if '=' in d else [d.strip()])]
jobs=jobs[106:]+jobs[:106]
def one(j):
  try: return work(j)
  except Exception as e: return j[0],j[1],'trouble '+repr(e)[:80]
def work(j):
    d,q=j; n=0
    for t,u,l,a in find(q):
        with lock:
            if (d,t) in seen: continue
            seen.add((d,t))
        b=get(u)
        if b and b[:3] in (b'\xff\xd8\xff',b'\x89PN'):
            with lock: k=f'{d}/{len(M)}.jpg'; z.writestr(k,b); M.append([k,t,l,a]); n+=1; NOTES.write(json.dumps(M[-1])+'\n'); NOTES.flush()
    return d,q,n
with cf.ThreadPoolExecutor(3) as e:
    for i,(d,q,n) in enumerate(e.map(one,jobs)): print(i,len(jobs),q,n,flush=True)
z.writestr('sources.json',json.dumps(M)); z.close(); os.replace(OUT,'packs/wild2.zip'); print('done',len(M))
