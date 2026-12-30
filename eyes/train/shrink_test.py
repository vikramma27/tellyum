# Which way of making the recogniser small keeps its answers? Real cut-outs of the test plates, without looking at the right names. python shrink_test.py
import sys,os,pickle,struct,numpy as np,onnx,onnxruntime as ort,time,logging
logging.disable(logging.CRITICAL)
from PIL import Image,ImageOps
from onnxruntime.quantization.matmul_nbits_quantizer import MatMulNBitsQuantizer,DefaultWeightOnlyQuantConfig,HQQWeightOnlyQuantConfig
SP='work/plates/plates/pics/'; P=pickle.load(open('plates.pkl','rb')); V=[]
for k,(X,_) in list(P.items())[::3]:
    im=ImageOps.exif_transpose(Image.open(SP+k+'.jpg')).convert('RGB'); im.thumbnail((1600,1600))
    for a,q in X[:6]: V.append(np.asarray(im.crop(tuple(int(v) for v in a[:2])+tuple(int(v)+1 for v in a[2:])).resize((224,224),Image.BILINEAR,reducing_gap=2)))
V=np.stack(V)[:72].transpose(0,3,1,2).astype(np.float32)/127.5-1
b=open('ship/menu.bin','rb').read(); _,d,n=struct.unpack('>iii',b[:12]); p=12; W=[];B=[]
for _ in range(n): k=struct.unpack('>H',b[p:p+2])[0]; p+=2+k; q,c=struct.unpack('>ff',b[p:p+8]); p+=8; W.append(np.frombuffer(b[p:p+d],np.int8)*c); p+=d; B.append(q)
W=np.array(W,np.float32); B=np.array(B,np.float32)
def run(f):
    o=ort.SessionOptions(); o.intra_op_num_threads=4; s=ort.InferenceSession(f,o,providers=['CPUExecutionProvider']); t=time.time(); e=np.concatenate([s.run(None,{'pixel_values':V[i:i+1]})[0] for i in range(len(V))]); return e/np.linalg.norm(e,axis=1,keepdims=True),(time.time()-t)/len(V)
def soft(s): e=np.exp(s-s.max(1,keepdims=True)); return e/e.sum(1,keepdims=True)
ref,t=run('ship/eyes32.onnx'); R=soft(ref@W.T+B); print(len(V),'cut-outs, original',round(t,3),'s'); M=onnx.load('ship/eyes32.onnx'); names=[x.name for x in M.graph.node if x.op_type=='MatMul']; late=[x for x in names if any(f'/layers.{i}/' in x for i in (8,9,10,11)) or 'head' in x]; print(len(names),len(late))
def make(kind):
    M=onnx.load('ship/eyes32.onnx'); f=f'ship/t_{kind}.onnx'
    if kind=='4b32s': c=dict(block_size=32,is_symmetric=True,accuracy_level=4,bits=4)
    if kind=='4b32a': c=dict(block_size=32,is_symmetric=False,accuracy_level=4,bits=4)
    if kind=='4b16a': c=dict(block_size=16,is_symmetric=False,accuracy_level=4,bits=4)
    if kind=='8b32s': c=dict(block_size=32,is_symmetric=True,accuracy_level=4,bits=8)
    if kind=='4hqq': c=dict(algo_config=HQQWeightOnlyQuantConfig(block_size=32,bits=4))
    if kind=='mix': 
        q=MatMulNBitsQuantizer(M,block_size=32,is_symmetric=False,accuracy_level=4,bits=4,nodes_to_exclude=late); q.process(); M=q.model.model; c=dict(block_size=32,is_symmetric=True,accuracy_level=4,bits=8)
    q=MatMulNBitsQuantizer(M,**c); q.process(); q.model.save_model_to_file(f,use_external_data_format=False); return f
for kind in sys.argv[1:] or ('4b32s','4b32a','4b16a','mix','8b32s'):
    try:
        f=make(kind); e,t=run(f); Q=soft(e@W.T+B); print(f'{kind:6} {os.path.getsize(f)/1e6:6.1f} MB  {t:.3f} s  likeness {(e*ref).sum(1).mean():.4f} worst {(e*ref).sum(1).min():.3f}  same first answer {(Q.argmax(1)==R.argmax(1)).mean():.3f}  chance moved {np.abs(Q.max(1)-R.max(1)).mean():.3f}',flush=True); os.remove(f)
    except Exception as x: print(kind,'failed',str(x)[:200],flush=True)
