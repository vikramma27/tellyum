# Teaches the last layers of the app's own seeing model the dishes, and one row of numbers per food. python train_name.py <hours> [out]
import sys,io,json,zipfile,random,time,math,os,collections,concurrent.futures as cf,torch,numpy as np,torch.nn.functional as Fn
from PIL import Image,ImageEnhance
SP='work/'; torch.backends.cudnn.benchmark=True
hours=float(sys.argv[1]); OUT=sys.argv[2] if len(sys.argv)>2 else 'name1'; B=64; LAST=int(os.environ.get('LAST','4')); NOISY={'wild2','wild3','wild4','archana','sweets','recipes5000'}; BEST={'own':6.,'hand':4.}
R=np.load('rows.npz'); ids=list(R['ids']); at={k:i for i,k in enumerate(ids)}; RT={a:i for i,a in enumerate(R['recipes'])}
I=json.load(open('index.json')); D=[]
for p,a,f in I:
    k=[at[x] for x in f if x in at]
    if k or (p=='archana' and a in RT): D.append((p,a,tuple(k)))
zz={}
def pic(p,a):
    if p=='own': return Image.open(a).convert('RGB')
    z=zz.get(p) or zz.setdefault(p,zipfile.ZipFile(f'packs/{p}.zip')); return Image.open(io.BytesIO(z.read(a))).convert('RGB')
rnd=random.Random(5); rnd.shuffle(D); HELD=set(map(tuple,json.load(open('held.json')))); val=[d for d in D if d[:2] in HELD]   # the same photos in every round
V=set(val); D=[d for d in D if d not in V]; cnt=collections.Counter((d[2] or ('r',)) for d in D); SET=collections.Counter(d[0] for d in D)
# What lies on nearly every South Indian plate, and what few sets have
SIDES={at[k] for k in 'rice_cooked appalam raita curd mango_pickle lemon_pickle mixed_pickle rasam sambar kootu mixed_kootu avial beans_poriyal cabbage_poriyal mixed_veg_poriyal carrot_poriyal beetroot_poriyal coconut_chutney tomato_chutney mint_chutney paruppu vatha_kuzhambu mor_kuzhambu lemon onion egg_boiled chicken_lollipop chicken_manchurian dragon_chicken schezwan_chicken garlic_chicken chilli_chicken chicken_65 pepper_chicken chicken_fry_masala butter_chicken chicken_tikka_masala chicken_kurma chicken_stew'.split() if k in at}
w=np.array([cnt[d[2] or ('r',)]**-.6*(.5 if d[0] in NOISY and d[2] else 1)*(3 if not d[2] else 1)*BEST.get(d[0],1)*(2.5 if any(k in SIDES for k in d[2]) else 1) for d in D]); w/=w.sum(); print(len(D),'to learn',len(val),'held back',len(cnt),'labels',SET.most_common(5),flush=True)
S=224
def aug(d):
    try:
        im=pic(d[0],d[1]); W,H=im.size; r=random.random()
        if r<.75:
            s=random.uniform(.45,1)*W*H; q=math.exp(random.uniform(-.35,.35)); cw,ch=min(W,int((s*q)**.5)),min(H,int((s/q)**.5)); x,y=random.randint(0,W-cw),random.randint(0,H-ch); im=im.crop((x,y,x+cw,y+ch))
        im=im.resize((S,S),Image.BILINEAR if random.random()<.6 else Image.BICUBIC)
        if random.random()<.5: im=im.transpose(Image.FLIP_LEFT_RIGHT)
        if random.random()<.25: im=im.transpose(random.choice((Image.ROTATE_90,Image.ROTATE_180,Image.ROTATE_270)))
        for E in (ImageEnhance.Brightness,ImageEnhance.Contrast,ImageEnhance.Color): im=E(im).enhance(random.uniform(.7,1.3))
        if random.random()<.15: k=random.choice((96,128,160)); im=im.resize((k,k),Image.BILINEAR).resize((S,S),Image.BILINEAR)
        return np.asarray(im)
    except Exception: return None
def two(im): w,h=im.size; s=min(w,h); c=im.crop(((w-s)//2,(h-s)//2,(w-s)//2+s,(h-s)//2+s)); return np.stack([np.asarray(x.resize((S,S),Image.BILINEAR)) for x in (im,c)])
def x(a): return torch.from_numpy(a).cuda(non_blocking=True).permute(0,3,1,2).float()/127.5-1
if __name__=='__main__':
    from transformers import AutoModel
    m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32).vision_model.cuda(); L=m.encoder.layers
    for p in m.parameters(): p.requires_grad_(False)
    body=[p for l in L[-LAST:] for p in l.parameters()]+list(m.post_layernorm.parameters())+list(m.head.parameters())
    for p in body: p.requires_grad_(True)
    for l in L[:-LAST]: l.half()
    m.embeddings.half(); T=torch.from_numpy(R['T']).cuda(); W=torch.nn.Parameter(T.clone()); b=torch.nn.Parameter(torch.zeros(len(ids),device='cuda')); scale=torch.nn.Parameter(torch.tensor(math.log(40.),device='cuda')); RE=torch.from_numpy(R['RT']).cuda()
    INIT=os.environ.get('INIT'); K=float(os.environ.get('RATE','1'))
    if INIT:
        q0=torch.load(INIT,map_location='cuda',weights_only=False); assert q0['ids']==ids; P0=dict(m.named_parameters())
        with torch.no_grad(): [P0[n].copy_(v) for n,v in q0['net'].items()]; W.copy_(q0['W']); b.copy_(q0['b']); scale.fill_(math.log(q0['scale']))
    opt=torch.optim.AdamW([{'params':body,'lr':3e-5*K,'weight_decay':.02},{'params':[W],'lr':4e-4*K,'weight_decay':0},{'params':[b,scale],'lr':2e-3*K,'weight_decay':0}]); top=[g['lr'] for g in opt.param_groups]; P=dict((n,p) for n,p in m.named_parameters() if p.requires_grad); ema={n:p.detach().clone() for n,p in P.items()}; eW,eb=W.detach().clone(),b.detach().clone()
    def see(a):
        with torch.autocast('cuda',torch.bfloat16 if torch.cuda.is_bf16_supported() else torch.float16):
            with torch.no_grad():
                h=m.embeddings(a.half())
                for l in L[:-LAST]: h=l(h,None); h=h[0] if isinstance(h,tuple) else h
            h=h.float()
            for l in L[-LAST:]: h=l(h,None); h=h[0] if isinstance(h,tuple) else h
            return Fn.normalize(m.head(m.post_layernorm(h)).float(),dim=1)
    ex=cf.ThreadPoolExecutor(6)
    # test sets: our Commons photos (photographers no set shares), look-alike chicken, held-back photos of every set
    C=[];K=[]
    for p,f,_,w0 in json.load(open('split.json'))['test']:
        k=tuple(at[x] for x in f if x in at)
        if k: (K if w0=='alike' else C).append((p,k))
    rnd.shuffle(val); SETS={'commons':C,'chicken':K,'held':val[:1500]}
    def load(q):
        try: return two(pic(q[0],q[1]) if len(q)==3 else Image.open(q[0]).convert('RGB'))
        except Exception: return np.zeros((2,S,S,3),np.uint8)
    @torch.no_grad()
    def score():
        keep={n:p.detach().clone() for n,p in P.items()}; [p.copy_(ema[n]) for n,p in P.items()]; m.eval(); r={}
        for name,Q in SETS.items():
            h=np.zeros(6); n=0
            for i in range(0,len(Q),32):
                c=Q[i:i+32]; a=np.concatenate(list(ex.map(load,c))); v=see(x(a)).reshape(len(c),2,-1).sum(1); v=Fn.normalize(v,dim=1); o=(v@eW.T*scale.exp()+eb).topk(6,1)[1].cpu().numpy()
                for j,q in enumerate(c): z=[k in q[-1] for k in o[j]]; h+=np.maximum.accumulate(z); n+=1
            r[name]=[round(100*h[k]/max(1,n),1) for k in(0,2,5)]
        [p.copy_(keep[n]) for n,p in P.items()]; return r
    print('start',json.dumps({k:len(v) for k,v in SETS.items()}),json.dumps(score()),flush=True)
    N=len(ids); t0=time.time(); st=0; l=0; order=[]; Q=collections.deque(); best=0
    def more():
        global order
        if len(order)<B: order=list(np.random.choice(len(D),64000,p=w))
        c=order[:B]; order=order[B:]; Q.append(([D[i] for i in c],[ex.submit(aug,D[i]) for i in c]))
    for _ in range(5): more()
    while (f:=(time.time()-t0)/3600/hours)<1:
        c,j=Q.popleft(); more(); a=[(d,k.result()) for d,k in zip(c,j)]; a=[z for z in a if z[1] is not None]; c=[z[0] for z in a]
        for g,q in zip(opt.param_groups,top): g['lr']=q*min(1,(st+1)/300)*(.5*(1+math.cos(math.pi*f))*.98+.02)
        v=see(x(np.stack([z[1] for z in a]))); s=v@W.T*scale.exp()+b; G=torch.zeros(len(c),N,device='cuda',dtype=torch.bool); real=torch.tensor([bool(d[2]) for d in c],device='cuda'); noisy=torch.tensor([d[0] in NOISY for d in c],device='cuda')
        for i,d in enumerate(c):
            if d[2]: G[i,list(d[2])]=True
        lp=Fn.log_softmax(s,1); loss=0.
        if real.any():
            pr=torch.logsumexp(lp.masked_fill(~G,-1e4),1)[real]; e=-pr; e=torch.where(noisy[real],(1-(pr*.6).exp())/.6,e); smooth=-lp[real].mean(1); loss=(e*.95+smooth*.02).sum()/len(c)
        ra=[i for i,d in enumerate(c) if d[0]=='archana']
        if ra: # recipe photos: their own name among all recipe names
            y=torch.tensor([RT[c[i][1]] for i in ra],device='cuda'); q=v[ra]@RE.T*30; loss=loss+.5*Fn.cross_entropy(q,y,label_smoothing=.1)*len(ra)/len(c)
        loss=loss+30*((W-T)**2).sum(1).mean()*.02
        if not torch.isfinite(loss): opt.zero_grad(); continue
        loss.backward(); torch.nn.utils.clip_grad_norm_(body,1.); opt.step(); opt.zero_grad(set_to_none=True); st+=1; l+=loss.item()
        with torch.no_grad():
            d=min(.9995,1-1/(st+10)); [ema[n].mul_(d).add_(p,alpha=1-d) for n,p in P.items()]; eW.mul_(d).add_(W,alpha=1-d); eb.mul_(d).add_(b,alpha=1-d)
        if st%200==0: print(time.strftime('%H:%M:%S'),st,round(l/200,3),f'{f:.2f}',flush=True); l=0
        if st==200 or st%3000==0:
            print('checked',json.dumps(score()),flush=True); torch.save({'net':ema,'W':eW,'b':eb,'scale':scale.exp().item(),'ids':ids},f'nets/{OUT}.pt')
    print('final',st,json.dumps(score()),flush=True); torch.save({'net':ema,'W':eW,'b':eb,'scale':scale.exp().item(),'ids':ids},f'nets/{OUT}.pt')
