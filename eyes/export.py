"""export.py <numbers.npz> <menu.bin> [scale lam]: learns from all photos and writes what the phone needs"""
import sys,struct,json,numpy as np
import learn as L
s,l=(float(sys.argv[3]),float(sys.argv[4])) if len(sys.argv)>4 else (80,1e-4)
W,b=L.fit(np.arange(len(L.X)),s,l); W=W-W.mean(1,keepdims=True); b=b-b.mean()
o=open(sys.argv[2],'wb'); o.write(struct.pack('>iii',0x4d454e55,W.shape[0],len(L.ids))); Q=np.zeros_like(W)
for k,i in enumerate(L.ids):
    w=W[:,k]; c=float(np.abs(w).max())/127; r=np.round(w/c).astype(np.int8); Q[:,k]=r*np.float32(c); n=str(i).encode(); o.write(struct.pack('>H',len(n))+n+struct.pack('>ff',float(b[k]),c)+r.tobytes())
o.close(); print('same first dish after rounding',float(((L.X@Q+b).argmax(1)==(L.X@W+b).argmax(1)).mean()))
