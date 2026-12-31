# Runs the phone's files on a share of the practice plates and keeps what it saw. find.py <ship> <repo> <pics> <out> <part> <of>
import sys,os,struct,pickle,numpy as np,onnxruntime as ort
from PIL import Image,ImageOps
ship,repo,pics,out,k,n=sys.argv[1:7]; k=int(k);n=int(n)
o=ort.SessionOptions(); o.intra_op_num_threads=2
E=ort.InferenceSession(ship+'/eyes.onnx',o,providers=['CPUExecutionProvider']); Fi=ort.InferenceSession(ship+'/finder.onnx',o,providers=['CPUExecutionProvider'])
S=640
def find(im):
    f=S/max(im.size); q=im.resize((round(im.width*f),round(im.height*f)),Image.BILINEAR); c=Image.new('RGB',(S,S),(114,114,114)); x0,y0=(S-q.width)//2,(S-q.height)//2; c.paste(q,(x0,y0))
    pr,fr=Fi.run(None,{'pixel_values':(np.asarray(c,np.float32)/255).transpose(2,0,1)[None]}); r=[]
    for i in np.argsort(-pr[0]):
        if pr[0,i]<.3 or len(r)>=16: break
        x,y,w,h=fr[0,i]*S; a=np.array([x-w/2-x0,y-h/2-y0,x+w/2-x0,y+h/2-y0])/f; a=a.clip(0,[im.width,im.height]*2); A=(a[2]-a[0])*(a[3]-a[1])
        def same(u): I=max(0,min(a[2],u[2])-max(a[0],u[0]))*max(0,min(a[3],u[3])-max(a[1],u[1])); return I/(A+(u[2]-u[0])*(u[3]-u[1])-I)
        if A>0 and all(same(u)<=.55 for u,_ in r): r.append((a,float(pr[0,i])))
    return r
def vec(z):
    w,h=z.size; s=min(w,h); v=0
    for t in (z,z.crop(((w-s)//2,(h-s)//2,(w-s)//2+s,(h-s)//2+s))):
        e=E.run(None,{'pixel_values':(np.asarray(t.resize((224,224),Image.BILINEAR,reducing_gap=2),np.float32)/127.5-1).transpose(2,0,1)[None]})[0][0]; v=v+e/np.linalg.norm(e)
    return v/np.linalg.norm(v)
P={}
for f in sorted(os.listdir(pics))[k::n]:
    im=ImageOps.exif_transpose(Image.open(pics+'/'+f)).convert('RGB'); im.thumbnail((1600,1600),Image.BICUBIC); X=find(im); W,H=im.size
    cr=[im.crop((int(max(0,a[0]-(a[2]-a[0])*.06)),int(max(0,a[1]-(a[3]-a[1])*.06)),int(min(W,a[2]+(a[2]-a[0])*.06))+1,int(min(H,a[3]+(a[3]-a[1])*.06))+1)) for a,_ in X]
    P[f[:-4]]=([([float(a[0]/W),float(a[1]/H),float(a[2]/W),float(a[3]/H)],q) for a,q in X],np.stack([vec(z) for z in cr+[im]]))
pickle.dump(P,open(f'{out}/seen{k}.pkl','wb')); print(k,len(P))
