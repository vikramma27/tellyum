# Foods round one had fewer than 40 photos of cannot be judged by it. For those the original model, which knows them by name only, decides: python agree2.py   (adds to agree.json)
import json,io,zipfile,numpy as np,torch,concurrent.futures as cf,time,collections,onnxruntime as ort
from PIL import Image,ImageDraw
from dishmap import foods
from transformers import AutoModel
R=np.load('rows.npz'); ids=[str(i) for i in R['ids']]; at={k:i for i,k in enumerate(ids)}; W=torch.from_numpy(R['T']).cuda().float(); W=torch.nn.functional.normalize(W,dim=1); I=json.load(open('index1.json')); n=collections.Counter(x for _,_,f in I for x in f); t=time.time()
m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float16).vision_model.cuda().eval()
def two(b):
    im=Image.open(io.BytesIO(b)).convert('RGB'); q=min(im.size); x,y=(im.width-q)//2,(im.height-q)//2; return [np.asarray(i.resize((224,224),Image.BICUBIC)) for i in (im,im.crop((x,y,x+q,y+q)))]
o=ort.SessionOptions(); o.intra_op_num_threads=1; F=ort.InferenceSession('ship/finder.onnx',o,providers=['CPUExecutionProvider'])
def food(b):
    im=Image.open(io.BytesIO(b)).convert('RGB'); f=640/max(im.size); w,h=round(im.width*f),round(im.height*f); c=Image.new('RGB',(640,640),(114,)*3); c.paste(im.resize((w,h),Image.BILINEAR),((640-w)//2,(640-h)//2)); return float(F.run(None,{'pixel_values':np.asarray(c).transpose(2,0,1)[None].astype(np.float32)/255})[0].max())
A={tuple(x) for x in json.load(open('agree.json'))}; new=[]; a=collections.Counter(); c=collections.Counter(); show=collections.defaultdict(list)
with torch.no_grad(),cf.ThreadPoolExecutor(4) as ex:
    for P in ('wild2','wild3','wild4'):
        z=zipfile.ZipFile(f'packs/{P}.zip'); L=[(k,[at[f] for f in (foods(k.split('/')[0]) or []) if f in at]) for k in z.namelist() if k.endswith(('.jpg','.png'))]; L=[l for l in L if l[1] and max(n[ids[f]] for f in l[1])<40]
        for j in range(0,len(L),32):
            b=L[j:j+32]; D=[z.read(k) for k,_ in b]; v=np.stack([x for y in ex.map(two,D) for x in y]); e=torch.nn.functional.normalize(m(torch.from_numpy(v).cuda().permute(0,3,1,2).half()/127.5-1).pooler_output.float(),dim=1); e=torch.nn.functional.normalize(e[::2]+e[1::2],dim=1); T=(e@W.T).topk(12,1)[1].cpu().numpy(); hit=[bool(set(f)&set(g.tolist())) for (k,f),g in zip(b,T)]; p=dict(zip([i for i,h in enumerate(hit) if h],ex.map(food,[D[i] for i,h in enumerate(hit) if h])))
            for i,(k,f) in enumerate(b):
                g=k.split('/')[0]; a[g]+=1; A.discard((P,k))
                if p.get(i,0)>=.5: new.append((P,k)); c[g]+=1; show[g].append(D[i])
print(round(time.time()-t),'s',{k:f'{c[k]}/{a[k]}' for k in sorted(a)}); json.dump(sorted(A|set(new)),open('agree.json','w')); print(len(A)+len(new),'searched photos accepted')
K=sorted(k for k in show); S=84; Q=Image.new('RGB',(22*S,-(-len(K)//2)*S)); d=ImageDraw.Draw(Q)
for i,k in enumerate(K):
    x,y=i%2*11*S,i//2*S
    for q,b in enumerate(show[k][:10]): Q.paste(Image.open(io.BytesIO(b)).convert('RGB').resize((S-2,S-2)),(x+q*S,y))
    d.rectangle((x,y,x+7*len(k)+4,y+12),fill='navy'); d.text((x+2,y),k,fill='white')
Q.save('out/rare.jpg',quality=88)
