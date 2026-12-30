# Teaches a small finder (D-FINE nano) one thing: "here is one food". Boxes come from boxes/<set>.zip: <n>.jpg + index.json {n:[w,h,[[x0,y0,x1,y1]..]]}
import collections,concurrent.futures as cf,sys,io,json,zipfile,random,time,math,os,torch,numpy as np
from PIL import Image,ImageEnhance
from torch.utils.data import Dataset,DataLoader
S=640; torch.backends.cudnn.benchmark=True
class Boxed(Dataset):
    def __init__(s,sets,train):
        s.train=train; s.z={}; s.L=[]
        for name,times in sets:
            idx=json.loads(zipfile.ZipFile(f'boxes/{name}.zip').read('index.json'))
            for k,(w,h,b) in idx.items():
                held=(int(__import__('hashlib').md5((name+k).encode()).hexdigest(),16)%20==0)
                if held!=train: s.L+=[(name,k,b)]*(times if train else 1)
    def __len__(s): return len(s.L)
    def pic(s,i):
        n,k,b=s.L[i]
        if n not in s.z: s.z[n]=zipfile.ZipFile(f'boxes/{n}.zip')
        return Image.open(io.BytesIO(s.z[n].read(k+'.jpg'))).convert('RGB'),np.array(b,dtype=np.float32).reshape(-1,4)
    def fit(s,im,b,size,big=(1,1)):
        f=size/max(im.size)*random.uniform(*big); w,h=max(8,round(im.width*f)),max(8,round(im.height*f)); im=im.resize((w,h),Image.BILINEAR); b=b*f
        c=Image.new('RGB',(size,size),(114,114,114)); x=(size-w)/2 if not s.train else random.uniform(min(0,size-w),max(0,size-w)); y=(size-h)/2 if not s.train else random.uniform(min(0,size-h),max(0,size-h)); x,y=round(x),round(y); c.paste(im,(x,y)); b=b+[x,y,x,y]; a=(b[:,2]-b[:,0])*(b[:,3]-b[:,1]); q=b.clip(0,size); r=(q[:,2]-q[:,0])*(q[:,3]-q[:,1]); return c,q[r>a*.35]
    def __getitem__(s,i):
        im,b=s.pic(i)
        if s.train:
            if random.random()<.5: im=im.transpose(Image.FLIP_LEFT_RIGHT); b=np.stack([im.width-b[:,2],b[:,1],im.width-b[:,0],b[:,3]],1)
            t=random.choice((0,0,0,90,180,270))
            for _ in range(t//90): im,b=im.transpose(Image.ROTATE_90),np.stack([b[:,1],im.width-b[:,2],b[:,3],im.width-b[:,0]],1)
            if random.random()<.3: # four plates on one table: many foods, and small ones
                c=Image.new('RGB',(S,S)); B=[]
                for q,(x,y) in enumerate(((0,0),(S//2,0),(0,S//2),(S//2,S//2))):
                    p,g=(im,b) if q==0 else s.pic(random.randrange(len(s.L))); p,g=s.fit(p,g,S//2,(.9,1.3)); c.paste(p,(x,y)); B.append(g+[x,y,x,y])
                im,b=c,np.concatenate(B)
            else: im,b=s.fit(im,b,S,(.6,1.5))
            for E in (ImageEnhance.Brightness,ImageEnhance.Contrast,ImageEnhance.Color): im=E(im).enhance(random.uniform(.65,1.35))
        else: im,b=s.fit(im,b,S)
        x=torch.from_numpy(np.asarray(im).copy()).permute(2,0,1); b=np.array(b,dtype=np.float32).reshape(-1,4); q=np.stack([(b[:,0]+b[:,2])/2,(b[:,1]+b[:,3])/2,b[:,2]-b[:,0],b[:,3]-b[:,1]],1)/S
        return x,{'class_labels':torch.zeros(len(q),dtype=torch.long),'boxes':torch.from_numpy(q.astype(np.float32))}
def col(B): return torch.stack([b[0] for b in B]),[b[1] for b in B]
class Feed: # batches made by threads, not processes: one copy of everything in memory
    def __init__(s,D,B,threads=5,ahead=6): s.D,s.B,s.ahead=D,B,ahead; s.ex=cf.ThreadPoolExecutor(threads)
    def __len__(s): return len(s.D)//s.B
    def __iter__(s):
        o=random.sample(range(len(s.D)),len(s.D)); Q=collections.deque()
        for k in range(len(s)):
            Q.append([s.ex.submit(s.D.__getitem__,i) for i in o[k*s.B:k*s.B+s.B]])
            if len(Q)>s.ahead: yield col([f.result() for f in Q.popleft()])
        while Q: yield col([f.result() for f in Q.popleft()])
def iou(a,b):
    l=torch.max(a[:,None,:2],b[None,:,:2]); r=torch.min(a[:,None,2:],b[None,:,2:]); i=(r-l).clamp(0).prod(2); A=(a[:,2:]-a[:,:2]).prod(1); C=(b[:,2:]-b[:,:2]).prod(1); return i/(A[:,None]+C-i+1e-6)
xy=lambda b: torch.cat([b[:,:2]-b[:,2:]/2,b[:,:2]+b[:,2:]/2],1)
@torch.no_grad()
def score(m,D,at=(.3,.4,.5)):
    m.eval(); R={t:[0,0,0] for t in at}
    for x,y in D:
        o=m(pixel_values=x.cuda().float()/255); p=o.logits.float().sigmoid().amax(2).cpu(); q=o.pred_boxes.float().cpu()
        for i in range(len(y)):
            g=xy(y[i]['boxes'])
            k=p[i].topk(60)[1]; k=k[p[i][k]>min(at)]; b=xy(q[i][k]); c=p[i][k]; M=iou(b,b).numpy() if len(k) else np.zeros((0,0)); keep=[]
            for j in range(len(k)):
                if not keep or M[j,keep].max()<.55: keep.append(j)
            I=iou(b[keep],g).numpy() if keep and len(g) else np.zeros((len(keep),len(g)))
            for t in at:
                used=set(); hit=0; n=0
                for r,j in enumerate(keep):
                    if c[j]<=t: continue
                    n+=1; v,w=max(((I[r,w],w) for w in range(len(g)) if w not in used),default=(0,-1))
                    if v>=.5: used.add(w); hit+=1
                R[t][0]+=hit; R[t][1]+=len(g); R[t][2]+=n
    m.train(); return {t:f'found {a/max(1,b):.3f} right {a/max(1,c):.3f}' for t,(a,b,c) in R.items()}
if __name__=='__main__':
    from transformers import DFineForObjectDetection
    sets=[(a.split(':')[0],int(a.split(':')[1])) for a in sys.argv[2:]]; hours=float(sys.argv[1]); B=8
    m=DFineForObjectDetection.from_pretrained('nets/last' if os.path.exists('nets/last') else 'ustc-community/dfine-nano-coco',num_labels=1,id2label={0:'food'},label2id={'food':0},ignore_mismatched_sizes=True).cuda().train()
    tr=Feed(Boxed(sets,True),B); V=[(n,DataLoader(torch.utils.data.Subset(d,random.Random(1).sample(range(len(d)),min(250,len(d)))),B,collate_fn=col)) for n,_ in sets for d in [Boxed([(n,1)],False)]]
    bb=[p for n,p in m.named_parameters() if 'backbone' in n and p.requires_grad]; rest=[p for n,p in m.named_parameters() if 'backbone' not in n and p.requires_grad]; opt=torch.optim.AdamW([{'params':bb,'lr':2e-4},{'params':rest,'lr':4e-4}],weight_decay=1e-4); top=[g['lr'] for g in opt.param_groups]; ema={k:v.clone() for k,v in m.state_dict().items()}; t0=time.time(); st=0; l=0; best=0; print(len(tr),'steps an epoch',flush=True)
    def check():
        global best
        keep={k:v.clone() for k,v in m.state_dict().items()}; m.load_state_dict(ema); m.save_pretrained('nets/last'); r={n:score(m,d) for n,d in V}; print(time.strftime('%H:%M'),st,json.dumps(r),flush=True); m.load_state_dict(keep)
    while (f:=(time.time()-t0)/3600/hours)<1:
        for x,y in tr:
            f=(time.time()-t0)/3600/hours
            if f>=1: break
            for g,a in zip(opt.param_groups,top): g['lr']=a*float(os.environ.get('RATE','1'))*min(1,(st+1)/200)*(.5*(1+math.cos(math.pi*f))*.98+.02)
            y=[{k:v.cuda(non_blocking=True) for k,v in q.items()} for q in y]
            with torch.autocast('cuda',torch.float16 if not torch.cuda.is_bf16_supported() else torch.bfloat16): o=m(pixel_values=x.cuda(non_blocking=True).float()/255,labels=y)
            if not torch.isfinite(o.loss): opt.zero_grad(); print('skipped a step'); continue
            o.loss.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),.1); opt.step(); opt.zero_grad(set_to_none=True); st+=1; l+=o.loss.item()
            with torch.no_grad():
                d=min(.997,1-1/(st+10))
                for k,v in m.state_dict().items(): ema[k].mul_(d).add_(v,alpha=1-d) if v.dtype.is_floating_point else ema[k].copy_(v)
            if st%200==0: print(time.strftime('%H:%M:%S'),st,round(l/200,3),f'{f:.2f}',flush=True); l=0
            if st%1500==0: check()
    check()
