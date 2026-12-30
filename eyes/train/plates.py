# The whole reader on the 48 plates: find every food, name each, merge. python plate_eval.py <finder dir> <recogniser .pt|base> [sheet]
import sys,os,re,json,struct,numpy as np,torch
from PIL import Image,ImageOps,ImageDraw
SP='work/plates/'; DEV=os.environ.get('DEV','cpu'); torch.set_num_threads(4)
from transformers import DFineForObjectDetection,AutoModel
fin=DFineForObjectDetection.from_pretrained(sys.argv[1]).to(DEV).eval(); net=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32).vision_model.to(DEV).eval()
F={x['id']:x for x in json.load(open('foods.json',encoding='utf8'))['foods']}
if sys.argv[2] in ('base','ship'):
    b=open('ship/menu.bin' if sys.argv[2]=='ship' else SP+'../wt-next/app/src/main/assets/menu.bin','rb').read(); _,d,n=struct.unpack('>iii',b[:12]); p=12; ids=[];W=[];B=[]
    for _ in range(n):
        k=struct.unpack('>H',b[p:p+2])[0]; p+=2; ids.append(b[p:p+k].decode()); p+=k; q,c=struct.unpack('>ff',b[p:p+8]); p+=8; W.append(np.frombuffer(b[p:p+d],np.int8)*c); p+=d; B.append(q)
    W=np.array(W,np.float32);B=np.array(B,np.float32)
else:
    s=torch.load(sys.argv[2],map_location=DEV,weights_only=False); net.load_state_dict(s['net'],strict=False); W=(s['W']*s['scale']).float().cpu().numpy(); B=s['b'].float().cpu().numpy(); ids=s['ids']
S=640
@torch.no_grad()
def find(im,th=.25):
    f=S/max(im.size); q=im.resize((round(im.width*f),round(im.height*f)),Image.BILINEAR); c=Image.new('RGB',(S,S),(114,114,114)); x0,y0=(S-q.width)//2,(S-q.height)//2; c.paste(q,(x0,y0)); o=fin(pixel_values=torch.from_numpy(np.asarray(c).copy()).permute(2,0,1)[None].to(DEV).float()/255); p=o.logits[0].sigmoid().amax(1).cpu().numpy(); b=o.pred_boxes[0].cpu().numpy()*S; out=[]
    for i in np.argsort(-p):
        if p[i]<th or len(out)>=16: break
        a=np.array([b[i,0]-b[i,2]/2-x0,b[i,1]-b[i,3]/2-y0,b[i,0]+b[i,2]/2-x0,b[i,1]+b[i,3]/2-y0])/f; a=a.clip(0,[im.width,im.height]*2); A=(a[2]-a[0])*(a[3]-a[1])
        if A<=0: continue
        for (u,_) in out:
            I=max(0,min(a[2],u[2])-max(a[0],u[0]))*max(0,min(a[3],u[3])-max(a[1],u[1])); U=(u[2]-u[0])*(u[3]-u[1])
            if I/(A+U-I)>.55: break
        else: out.append((a,float(p[i])))
    return out
@torch.no_grad()
def look(ims):
    v=[]
    for im in ims:
        w,h=im.size; s=min(w,h); c=im.crop(((w-s)//2,(h-s)//2,(w-s)//2+s,(h-s)//2+s)); v+=[np.asarray(z.resize((224,224),Image.BILINEAR,reducing_gap=2)) for z in (im,c)]
    x=torch.from_numpy(np.stack(v)).permute(0,3,1,2).to(DEV).float()/127.5-1; e=torch.nn.functional.normalize(run(x).float(),dim=1).reshape(len(ims),2,-1).sum(1); return torch.nn.functional.normalize(e,dim=1).cpu().numpy()
def run(x):
    with torch.autocast(DEV,torch.bfloat16,enabled=DEV=='cuda'): return net(pixel_values=x).pooler_output
if sys.argv[2]=='ship':   # the very files the phone gets
    import onnxruntime as ort; _o=ort.SessionOptions(); _o.intra_op_num_threads=4; _e=ort.InferenceSession('ship/'+os.environ.get('EYES','eyes.onnx'),_o,providers=['CPUExecutionProvider'])
    def run(x): x=x.float().cpu().numpy(); return torch.from_numpy(np.concatenate([_e.run(None,{'pixel_values':x[i:i+1]})[0] for i in range(len(x))]))
def soft(s): s=s-s.max(1,keepdims=True); e=np.exp(s); return e/e.sum(1,keepdims=True)
def crop(im,a,m=.06): w,h=a[2]-a[0],a[3]-a[1]; return im.crop((int(max(0,a[0]-w*m)),int(max(0,a[1]-h*m)),int(min(im.width,a[2]+w*m))+1,int(min(im.height,a[3]+h*m))+1))
if __name__=='__main__':
    T={}
    for l in open(SP+'truth.txt',encoding='utf8'):
        if l[0]!='#':
            k,r=l.split('|',1); T[k.strip()]=[re.compile('|'.join(re.escape(w.strip()) for w in re.sub(r'=\d+$','',i.strip()).split('/')),re.I) for i in r.split(';')]
    FEAST={'14','18','20','21','22','23','24','25','26','50','2','5','7','8','9'}; nm=lambda d:(F[d]['en']+' '+' '.join(a for a in F[d]['alias'][:6] if a.isascii())).lower() if d in F else d
    P={}; import time,concurrent.futures as cf; t0=time.time(); tf=0
    def opn(k): im=ImageOps.exif_transpose(Image.open(SP+f'plates/pics/{k}.jpg')).convert('RGB'); im.thumbnail((1600,1600),Image.BICUBIC); return im
    IM=dict(zip(T,cf.ThreadPoolExecutor(4).map(opn,T)))
    for k in T:
        im=IM[k]; t=time.time(); X=find(im); tf+=time.time()-t; V=look([crop(im,a) for a,_ in X]+[im]); P[k]=(X,soft(V@W.T+B)); 
        if len(sys.argv)>3:
            d=ImageDraw.Draw(im); 
            for (a,q),r in zip(X,P[k][1]): 
                if q>.35: d.rectangle(list(a),outline=(255,0,60),width=max(2,im.width//200)); d.text((a[0]+4,a[1]+4),f'{ids[r.argmax()]} {r.max():.1f}',fill=(255,255,0),font_size=max(12,im.width//32),stroke_width=2,stroke_fill=(0,0,0))
            im.thumbnail((480,480)); im.save(f'out/{k}.jpg')
    import pickle; pickle.dump({k:([(list(map(float,a)),q) for a,q in X],[[(ids[i],float(r[i])) for i in np.argsort(-r)[:12]] for r in R]) for k,(X,R) in P.items()},open('plates.pkl','wb')); print('seconds a plate',round((time.time()-t0)/len(T),2),'finder',round(tf/len(T),2))
    def score(name,get):
        for g in ('everyday','feast'):
            h=a=c=e=n=0
            for k,t in T.items():
                if (k in FEAST)!=(g=='feast'): continue
                L=get(k); m=[any(x.search(y) for y in L) for x in t]; h+=sum(m); a+=len(m); c+=all(m); n+=1; e+=sum(not any(x.search(y) for x in t) for y in L)
            print(f'{name:30}{g:9} {100*h/a:.0f} % found, {c}/{n} complete, {e} extra')
    for th in (.3,.4,.5):
        for sure in (0,.2): score(f'boxes {th} sure {sure}',lambda k:list({ids[r.argmax()]:nm(ids[r.argmax()]) for (a,q),r in zip(*P[k]) if q>=th and r.max()>=sure}.values()))
    score('boxes .4, any of three',lambda k:[' '.join(nm(ids[i]) for i in np.argsort(-r)[:3]) for (a,q),r in zip(*P[k]) if q>=.4])
