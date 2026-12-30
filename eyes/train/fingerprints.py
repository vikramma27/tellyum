# A 128-bit fingerprint of every photo (rows and columns of brightness steps), so the same picture in two sets is noticed.
import sys,io,os,zipfile,glob,time,numpy as np,concurrent.futures as cf,threading
from PIL import Image
IMG=('.jpg','.jpeg','.png','.webp','.bmp','.jfif'); os.makedirs('hash',exist_ok=True)
def fp(b):
    try:
        im=Image.open(io.BytesIO(b)); im.draft('L',(64,64)); im=im.convert('L').resize((9,9),Image.BOX); a=np.asarray(im,np.int16); return np.packbits(np.concatenate([(a[:8,1:]>a[:8,:-1]).ravel(),(a[1:,:8]>a[:-1,:8]).ravel()]))
    except Exception: return np.zeros(16,np.uint8)
def run(p):
    o='hash/'+os.path.basename(p)[:-4]+'.npz'
    if os.path.exists(o) and os.path.getmtime(o)>os.path.getmtime(p): return
    z=zipfile.ZipFile(p); L=[a for a in z.namelist() if a.lower().endswith(IMG)]; t=time.time(); H=np.zeros((len(L),16),np.uint8)
    with cf.ThreadPoolExecutor(3) as ex:
        for k in range(0,len(L),2000):
            c=L[k:k+2000]
            for i,h in enumerate(ex.map(fp,[z.read(a) for a in c])): H[k+i]=h
    np.savez(o,h=H,names=np.array(L)); print(os.path.basename(p),len(L),round(time.time()-t),'s',flush=True)
if __name__=="__main__":
  for p in sorted(sys.argv[1:] or glob.glob('packs/*.zip'),key=os.path.getsize): run(p)
  print("done")
