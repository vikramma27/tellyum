# Every food's name(s) as numbers from the text half of the same model; recipe names too.
import json,torch,numpy as np,time,os
from transformers import AutoModel,AutoTokenizer
torch.set_num_threads(4); A='work/alike/say.json'
F=json.load(open('foods.json',encoding='utf8'))['foods']; say=json.load(open(A))
RAWOK={'fruit','vegetable','nut'}
S=[f for f in F if not (f['cat'] in('oil','grain') and f['state']=='raw' or f['state']=='raw' and f['cat'] not in RAWOK or f['cat']=='oil' or f['id']=='breast_milk')]
T=AutoTokenizer.from_pretrained('google/siglip2-base-patch16-224'); m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float16).text_model.cuda().eval()
W=['a photo of {}, a type of food.','homemade {}, indian food.']; J=[]
for k,f in enumerate(S):
    for j,a in enumerate([f['en']]+[a for a in f.get('alias',[]) if a.isascii()][:3]):
        for w in W: J.append((k,1. if j==0 else .4,w.format(a.lower())))
    for s in say.get(f['id'],[]): J.append((k,1.,s))
R=json.load(open('archana.json'))['name']; N=list(R); import re
clean=lambda s:re.sub(r'\s+',' ',re.sub(r'[^\x00-\x7f]+|\(Recipe In Hindi\)|Recipes?|\|',' ',s,flags=re.I)).strip(' -')
@torch.no_grad()
def enc(X):
    o=[]; t=time.time()
    for i in range(0,len(X),128):
        q=T(X[i:i+128],padding='max_length',max_length=64,truncation=True,return_tensors='pt'); o.append(torch.nn.functional.normalize(m(input_ids=q['input_ids'].cuda()).pooler_output.float(),dim=1).cpu().numpy())
        if i%2560==0: print(i,len(X),round(time.time()-t),flush=True)
    return np.concatenate(o)
E=enc([j[2] for j in J]+[f'a photo of {clean(R[a]).lower()}, a type of food.' for a in N]); V=np.zeros((len(S),768),np.float32)
for (k,w,_),e in zip(J,E): V[k]+=w*e
V/=np.linalg.norm(V,axis=1,keepdims=True); np.savez('rows.npz',ids=np.array([f['id'] for f in S]),T=V,recipes=np.array(N),RT=E[len(J):]); print('done',len(S),len(N))
