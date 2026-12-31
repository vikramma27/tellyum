# Teaches the row "vadam" (fryums) of menu.bin from a few freely licensed photos; every other row stays as it is. The owner's photo is only looked at afterwards.
import sys,os,random,numpy as np,onnxruntime as ort
from rules_old import *
from PIL import Image,ImageEnhance
random.seed(4); o=ort.SessionOptions(); o.intra_op_num_threads=6; E=ort.InferenceSession(SC+'/ship/eyes.onnx',o,providers=['CPUExecutionProvider'])
def vec(z):
    w,h=z.size; s=min(w,h); v=0
    for t in (z,z.crop(((w-s)//2,(h-s)//2,(w-s)//2+s,(h-s)//2+s))): e=E.run(None,{'pixel_values':(np.asarray(t.resize((224,224),Image.BILINEAR,reducing_gap=2),np.float32)/127.5-1).transpose(2,0,1)[None]})[0][0]; v=v+e/np.linalg.norm(e)
    return v/np.linalg.norm(v)
C=SC+'/run/fryvec.npz'
if not os.path.exists(C):
    A=[];G=[]
    for n in (0,1,2,5,7):
        im=Image.open(f'{SC}/fry2/{n:03}.jpg').convert('RGB')
        for _ in range(26):
            k=random.uniform(.25,1)*min(im.size); w,h=k,k*random.uniform(.7,1); x,y=random.uniform(0,im.width-w),random.uniform(0,im.height-h); c=im.crop((int(x),int(y),int(x+w),int(y+h))); c=ImageEnhance.Brightness(c).enhance(random.uniform(.7,1.2)); c=ImageEnhance.Color(c).enhance(random.uniform(.5,1.1))
            if random.random()<.5: c=c.transpose(Image.FLIP_LEFT_RIGHT)
            A.append(vec(c)); G.append(n)
    np.savez(C,A=np.array(A,np.float32),G=np.array(G))
z=np.load(C); A,G=z['A'],z['G']; j=ids.index('vadam'); N=np.concatenate([P[k][1] for k in P if k!='user'])
def fit(A,reg):
    w=W[j].copy(); b=B[j]; w0,b0=w.copy(),b; oth=np.delete(np.arange(len(ids)),j); lse=lambda V:np.logaddexp.reduce(V@W[oth].T+B[oth],axis=1); la,ln=lse(A),lse(N)
    for it in range(3000):
        pa=1/(1+np.exp(la-A@w-b)); pn=1/(1+np.exp(ln-N@w-b)); g=A.T@(pa-1)/len(A)+4*N.T@pn/len(N)+reg*(w-w0); gb=(pa-1).mean()+4*pn.mean(); w-=20*g; b-=2*gb
    return w,b,la,ln
for reg in (1e-4,3e-4,1e-3,3e-3):
    r=[]
    for n in (0,5,7):   # each kind of photo once unseen
        tr=(G!=n) if n else (G>2); w,b,_,_=fit(A[tr],reg); te=(G==n) if n else (G<=2); V=A[te]; q=1/(1+np.exp(np.logaddexp.reduce(np.delete(V@W.T+B,j,1),axis=1)-V@w-b)); r.append(round(float((q>.35).mean()),2))
    w,b,la,ln=fit(A,reg); pn=1/(1+np.exp(ln-N@w-b)); X,U=P['user']; lu=np.logaddexp.reduce(np.delete(U@W.T+B,j,1),axis=1); pu=1/(1+np.exp(lu-U@w-b)); print('reg',reg,'unseen photo named',r,'| wrongly on plates: over .35',int((pn>.35).sum()),'over .15',int((pn>.15).sum()),'of',len(pn),'| owner',[round(float(x),2) for x in pu])
    np.savez(f'{SC}/run/row{reg}.npz',w=w,b=b)
