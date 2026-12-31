# Looks for the same picture (also cut or recoloured) in teaching and test photos: python leak.py
import json,torch,numpy as np,concurrent.futures as cf,time,os
from PIL import Image,ImageOps
from transformers import AutoModel
t=time.time(); s=json.load(open('split.json')); A=[p for p,*_ in s['test']]; B=[p for p,*_ in s['train']]
m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float16).vision_model.cuda().eval()
def pic(p):
    im=Image.open(p); im.draft('RGB',(448,448)); return np.asarray(ImageOps.exif_transpose(im).convert('RGB').resize((224,224),Image.BILINEAR))
@torch.no_grad()
def emb(L):
    o=[]
    with cf.ThreadPoolExecutor(3) as ex:
        for k in range(0,len(L),32): o.append(torch.nn.functional.normalize(m(torch.from_numpy(np.stack(list(ex.map(pic,L[k:k+32])))).cuda().permute(0,3,1,2).half()/127.5-1).pooler_output.float(),dim=1).cpu())
    return torch.cat(o)
a,b=emb(A),emb(B); S=a@b.T; v,i=S.max(1); print('seconds',round(time.time()-t)); print('nearest teaching photo, share of test photos above',{c:int((v>c).sum()) for c in (.9,.93,.95,.97,.98,.99)},'of',len(A))
o=v.argsort(descending=True)[:16]; W=Image.new('RGB',(8*200,4*200))
for n,k in enumerate(o.tolist()):
    for r,p in enumerate((A[k],B[i[k]])): W.paste(Image.fromarray(pic(p)).resize((196,196)),((n%8)*200,(n//8)*400+r*200))
    print(round(v[k].item(),3),s['test'][k][3] if len(s['test'][k])>3 else '')
W.save('out/leak.png'); json.dump([A[k] for k in range(len(A)) if v[k]>.95],open('leaked.json','w'))
