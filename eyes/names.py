import json,numpy as np,onnxruntime as ort,time
from tokenizers import Tokenizer
foods=json.load(open('../core/src/main/resources/foods.json',encoding='utf-8'))['foods']
seen=[f for f in foods if not (f['cat'] in('oil','grain') or f['id'].endswith('_raw') or f.get('state')=='raw' and f['cat'] in('meat','fish','legume') or f['cat']=='condiment' and 'chutney' not in f['id'] and f['id'] not in('lemon_pickle','tomato_thokku'))]
W=['a photo of {}, a type of food.','homemade {}, indian food.']; t=Tokenizer.from_file('nets/p224.json'); t.enable_truncation(64); so=ort.SessionOptions(); so.intra_op_num_threads=3; n=ort.InferenceSession('nets/text.onnx',so,providers=['CPUExecutionProvider']); V=[]; b=time.time(); jobs=[]
for k,f in enumerate(seen):
    for j,a in enumerate([f['en']]+[a for a in f['alias'] if a.isascii()][:3]):
        for w in W: i=t.encode(w.format(a.lower())).ids[:64]; jobs.append((k,1 if j==0 else .4,i+[0]*(64-len(i))))
S=np.zeros((len(seen),768),np.float32); print(len(seen),'foods',len(jobs),'texts',flush=True)
for s in range(0,len(jobs),16):
    c=jobs[s:s+16]; e=n.run(['pooler_output'],{'input_ids':np.array([x[2] for x in c],np.int64)})[0]; e/=np.linalg.norm(e,axis=1,keepdims=True)
    for x,v in zip(c,e): S[x[0]]+=x[1]*v
S/=np.linalg.norm(S,axis=1,keepdims=True); np.savez('names.npz',ids=np.array([f['id'] for f in seen]),T=S); print(round(time.time()-b),'s')
