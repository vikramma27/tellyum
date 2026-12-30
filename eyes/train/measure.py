# Final numbers of the recogniser alone, on photos it never saw: python measure.py nets/name2.pt
import sys,json,io,zipfile,numpy as np,torch,concurrent.futures as cf,os
from PIL import Image,ImageOps
from transformers import AutoModel
s=torch.load(sys.argv[1],map_location='cuda',weights_only=False); m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32).vision_model.cuda().eval(); m.load_state_dict(s['net'],strict=False); m.half(); W=s['W'].float(); B=s['b'].float(); ids=[str(i) for i in s['ids']]; at={k:i for i,k in enumerate(ids)}
SOUTH=set('''dosa masala_dosa ghee_roast rava_dosa onion_dosa uttapam idli puttu appam idiyappam upma aval_upma ven_pongal sweet_pongal curd_rice lemon_rice tamarind_rice sambar_rice rasam sambar rice_cooked mutton_kuzhambu fish_kuzhambu vatha_kuzhambu mor_kuzhambu paruppu coconut_chutney tomato_chutney mint_chutney avial kootu paniyaram sweet_paniyaram parotta kothu_parotta mysore_bonda potato_bonda bajji medu_vada masala_vada murukku paal_payasam semiya_payasam javvarisi_payasam paruppu_payasam wheat_payasam maa_laddu mysore_pak filter_coffee chicken_65 chettinad_chicken_curry pepper_chicken chicken_fry_masala appalam sundal banana_chips adhirasam kesari rava_kesari ragi_kali pesarattu adai fish_fry'''.split())
sp=json.load(open('split.json'))['test']; leak=set(json.load(open('leaked.json'))) if os.path.exists('leaked.json') else set(); T=[(p,f,w) for p,f,_,w in sp if p not in leak]; HELD=set(map(tuple,json.load(open('held.json')))); H=[(p+'|'+a,f,'held') for p,a,f in json.load(open('index1.json')) if (p,a) in HELD]; zz={k:zipfile.ZipFile(f'packs/{k}.zip') for k in {p.split('|')[0] for p,_,_ in H}}; import threading; lock=threading.Lock()
def load(q):
    p=q[0]
    if q[2]=='held':
        a,b=p.split('|',1)
        with lock: d=zz[a].read(b)
        im=Image.open(io.BytesIO(d))
    else: im=ImageOps.exif_transpose(Image.open(p))
    im=im.convert('RGB'); k=min(im.size); x,y=(im.width-k)//2,(im.height-k)//2; return [np.asarray(i.resize((224,224),Image.BICUBIC)) for i in (im,im.crop((x,y,x+k,y+k)))]
R=[]
with torch.no_grad(),cf.ThreadPoolExecutor(4) as ex:
    A=T+H
    for j in range(0,len(A),32):
        c=A[j:j+32]; v=np.stack([x for y in ex.map(load,c) for x in y]); e=torch.nn.functional.normalize(m(torch.from_numpy(v).cuda().permute(0,3,1,2).half()/127.5-1).pooler_output.float(),dim=1); e=torch.nn.functional.normalize(e[::2]+e[1::2],dim=1); p,i=(e@W.T*s['scale']+B).softmax(1).topk(6,1)
        for q,a,b in zip(c,p.cpu().numpy(),i.cpu().numpy()): R.append((q[2],set(q[1]),[ids[k] in q[1] for k in b],[ids[k] for k in b],a.tolist()))
def say(n,L):
    L=[r for r in L if r[1]&set(at)]
    if not L: return
    z=np.array([r[2] for r in L]); p=np.array([r[4][0] for r in L]); k=p>=.7; print(f'{n:28} {len(L):5}  first {z[:,0].mean():.3f}  of 3 {z[:,:3].any(1).mean():.3f}  of 6 {z.any(1).mean():.3f}  sure {k.mean():.2f} right {z[k,0].mean() if k.any() else 0:.3f}')
C=[r for r in R if r[0] not in ('alike','held')]; say('all everyday photos',C); say('South Indian',[r for r in C if r[1]&SOUTH]); say('everything else',[r for r in C if not r[1]&SOUTH]); say('look-alike chicken',[r for r in R if r[0]=='alike']); say('any chicken dish',[r for r in C+[r for r in R if r[0]=='alike'] if any('chicken' in f for f in r[1])]); say('held back, all sets',[r for r in R if r[0]=='held']); say('held back, South Indian',[r for r in R if r[0]=='held' and r[1]&SOUTH])
import collections
print('missed:',collections.Counter((sorted(r[1])[0],r[3][0]) for r in C if r[1]&SOUTH and not r[2][0]).most_common(25)); json.dump([[r[0],sorted(r[1]),r[3],r[4]] for r in R],open('measured.json','w'))
