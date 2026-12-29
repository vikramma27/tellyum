"""embed.py <net> <side> <out>: numbers of every fetched photo, whole and middle; keeps what is done"""
import sys,json,os,numpy as np,onnxruntime as ort,time
from PIL import Image,ImageOps
net,side,out=sys.argv[1],int(sys.argv[2]),sys.argv[3]; old=dict(np.load(out)) if os.path.exists(out) else {'id':np.zeros(0,np.int64)}; done=set(old['id'].tolist()); first=not done
so=ort.SessionOptions(); so.intra_op_num_threads=3; n=ort.InferenceSession(f'nets/{net}.onnx',so,providers=['CPUExecutionProvider']); I=[];A=[];B=[]; t=time.time()
def v(im): a=np.asarray(im.resize((side,side),Image.BILINEAR),np.float32)/127.5-1; o=n.run(['pooler_output'],{'pixel_values':a.transpose(2,0,1)[None]})[0][0]; return o/np.linalg.norm(o)
L=json.load(open('sorted.json')); only=len(sys.argv)>4   # only sorted photos
for l in open('pics/list.jsonl',encoding='utf-8'):
    x=json.loads(l); i=x['id']
    if only and not L.get(str(i),x['dish'] if str(i) not in L else ''): continue
    if i in done or not os.path.exists(f'pics/{i}.jpg'): continue
    try: im=ImageOps.exif_transpose(Image.open(f'pics/{i}.jpg')).convert('RGB')
    except Exception: continue
    done.add(i)
    w,h=im.size; c=min(w,h); I.append(i); A.append(v(im)); B.append(v(im.crop(((w-c)//2,(h-c)//2,(w-c)//2+c,(h-c)//2+c))))
if I:
    new={'id':np.array(I),'whole':np.array(A),'middle':np.array(B)}; old=new if first else {k:np.concatenate([old[k],new[k]]) for k in new}; np.savez(out,**old)
print(len(I),'new',len(old['id']),'in all',round(time.time()-t),'s')
