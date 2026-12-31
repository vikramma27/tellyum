# Cuts every food out of collected photos and sorts the cuts by what the recogniser thinks, for a person to look at: python cuts.py wild2 nets/try.pt
import sys,json,io,zipfile,re,numpy as np,torch,onnxruntime as ort,os,glob,concurrent.futures as cf,time
from PIL import Image,ImageOps,ImageDraw
from hashes import fp
from transformers import AutoModel
P=sys.argv[1]; SP='work/'; t0=time.time(); ONLY=set(sys.argv[3].split(',')) if len(sys.argv)>3 else None
SPL=json.load(open('split.json')); TW=set(SPL['who']); who=lambda s:re.sub(r'\W+','',s or '').lower()
A={}
for l in open(f'packs/{P}.jsonl',encoding='utf8'): q=json.loads(l); A[q[0]]=q
z=zipfile.ZipFile(f'packs/{P}.zip'); T=[fp(open(p,'rb').read()) for p,*_ in SPL['test']]
for g in ('plates/plates/pics/*','plates/exam/**/*.jpg'):
    for f in glob.glob(SP+g,recursive=True):
        try: T.append(fp(open(f,'rb').read()))
        except Exception: pass
T=np.array(T); pop=np.unpackbits(np.arange(256,dtype=np.uint8)[:,None],1).sum(1); seen=set(); L=[]
for k,q in A.items():
    if ONLY and k.split('/')[0] not in ONLY: continue
    if who(q[3]) in TW or q[1] in seen: continue
    b=z.read(k); h=fp(b)
    if pop[T^h].sum(1).min()<=10: continue
    seen.add(q[1]); L.append((k,b))
print(len(A),'photos',len(L),'usable',round(time.time()-t0),'s',flush=True)
o=ort.SessionOptions(); o.intra_op_num_threads=2; F=ort.InferenceSession('ship/finder.onnx',o,providers=['CPUExecutionProvider'])
s=torch.load(sys.argv[2],map_location='cuda',weights_only=False); m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32).vision_model.cuda().eval(); m.load_state_dict(s['net'],strict=False); m.half(); W=s['W'].float(); B=s['b'].float(); ids=s['ids']
def boxes(b):
    im=ImageOps.exif_transpose(Image.open(io.BytesIO(b))).convert('RGB'); f=640/max(im.size); w,h=round(im.width*f),round(im.height*f); c=Image.new('RGB',(640,640),(114,)*3); x0,y0=(640-w)//2,(640-h)//2; c.paste(im.resize((w,h),Image.BILINEAR),(x0,y0)); p,q=F.run(None,{'pixel_values':np.asarray(c).transpose(2,0,1)[None].astype(np.float32)/255}); p=p[0].reshape(300,-1).max(1); K=[]
    for i in np.argsort(-p)[:40]:
        if p[i]<.35: break
        cx,cy,bw,bh=q[0][i]*640; r=((cx-bw/2-x0)/f,(cy-bh/2-y0)/f,(cx+bw/2-x0)/f,(cy+bh/2-y0)/f)
        if min(r[2]-r[0],r[3]-r[1])<48: continue
        if all(max(0,min(r[2],a[2])-max(r[0],a[0]))*max(0,min(r[3],a[3])-max(r[1],a[1]))<.6*min((r[2]-r[0])*(r[3]-r[1]),(a[2]-a[0])*(a[3]-a[1])) for a in K): K.append(r)
    return im,K
M=[];PR=[];IX=[];Z=zipfile.ZipFile(f'cuts_{P}.zip','w'); C=[]
@torch.no_grad()
def flush():
    if not C: return
    v=m(torch.from_numpy(np.stack(C)).cuda().permute(0,3,1,2).half()/127.5-1).pooler_output.float(); a=((torch.nn.functional.normalize(v,dim=1)@W.T)*s['scale']+B).softmax(1).topk(6,1); PR.append(a[0].cpu().numpy()); IX.append(a[1].cpu().numpy()); C.clear()
def work(x):
    im,K=boxes(x[1]); o=[]
    for r in K[:14]:
        e=.06*max(r[2]-r[0],r[3]-r[1]); c=im.crop((max(0,int(r[0]-e)),max(0,int(r[1]-e)),min(im.width,int(r[2]+e)),min(im.height,int(r[3]+e)))); f=io.BytesIO(); c.save(f,'JPEG',quality=90); o.append((r,f.getvalue(),np.asarray(c.resize((224,224),Image.BICUBIC))))
    return x[0],o
with cf.ThreadPoolExecutor(2) as ex:
    for j in range(0,len(L),64):
        for k,o in ex.map(work,L[j:j+64]):
            for r,b,a in o:
                Z.writestr(f'{len(M)}.jpg',b); M.append((k,[round(v) for v in r])); C.append(a)
                if len(C)==32: flush()
        L[j:j+64]=[(k,None) for k,_ in L[j:j+64]]
        if j%640==0: print(j,len(M),round(time.time()-t0),'s',flush=True)
flush(); Z.close(); np.savez(f'cuts_{P}.npz',k=np.array([a for a,_ in M]),r=np.array([b for _,b in M]),p=np.concatenate(PR),i=np.array(ids)[np.concatenate(IX)]); print('done',len(M),round(time.time()-t0),'s')
