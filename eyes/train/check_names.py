# Searched photos come with many wrong names (a sambar is also a deer). Keep those whose food is among the ten best guesses of round one: python agree.py nets/name1.pt wild2 wild3 wild4
import sys,json,io,zipfile,numpy as np,torch,concurrent.futures as cf,time,os,collections
from PIL import Image
from dishmap import foods
from transformers import AutoModel
s=torch.load(sys.argv[1],map_location='cuda',weights_only=False); m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32).vision_model.cuda().eval(); m.load_state_dict(s['net'],strict=False); m.half(); W=s['W'].float(); B=s['b'].float(); ids=[str(i) for i in s['ids']]; at={k:i for i,k in enumerate(ids)}; out=[]; t=time.time()
def two(b):
    im=Image.open(io.BytesIO(b)).convert('RGB'); q=min(im.size); x,y=(im.width-q)//2,(im.height-q)//2; return [np.asarray(i.resize((224,224),Image.BICUBIC)) for i in (im,im.crop((x,y,x+q,y+q)))]
for P in sys.argv[2:]:
    z=zipfile.ZipFile(f'packs/{P}.zip'); L=[(k,[at[f] for f in (foods(k.split('/')[0]) or []) if f in at]) for k in z.namelist() if k.endswith(('.jpg','.png'))]; L=[l for l in L if l[1]]; n=0; c=collections.Counter(); a=collections.Counter()
    with torch.no_grad(),cf.ThreadPoolExecutor(3) as ex:
        for j in range(0,len(L),32):
            b=L[j:j+32]; v=np.stack([x for y in ex.map(two,[z.read(k) for k,_ in b]) for x in y]); e=torch.nn.functional.normalize(m(torch.from_numpy(v).cuda().permute(0,3,1,2).half()/127.5-1).pooler_output.float(),dim=1); e=torch.nn.functional.normalize(e[::2]+e[1::2],dim=1); T=(e@W.T*s['scale']+B).topk(10,1)[1].cpu().numpy()
            for (k,f),g in zip(b,T):
                f0=k.split('/')[0]; a[f0]+=1
                if set(f)&set(g.tolist()): out.append((P,k)); n+=1; c[f0]+=1
    print(P,n,'of',len(L),round(time.time()-t),'s'); print({k:f'{c[k]}/{a[k]}' for k in sorted(a,key=lambda k:c[k]/a[k])[:40]})
json.dump(out,open('agree.json','w'))
