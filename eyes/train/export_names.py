# python export_name.py nets/name1.pt : eyes.onnx (8-bit; with 4 bits a third of the first answers changed, see shrink_test.py) and menu.bin for the app, and how far they are from the original
import sys,torch,struct,numpy as np,onnx,os,json
from transformers import AutoModel
s=torch.load(sys.argv[1],map_location='cpu',weights_only=False); m=AutoModel.from_pretrained('google/siglip2-base-patch16-224',dtype=torch.float32,attn_implementation='eager').vision_model.eval(); r=m.load_state_dict({k:v.float() for k,v in s['net'].items()},strict=False); assert not r.unexpected_keys
class V(torch.nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,pixel_values): return s.m(pixel_values=pixel_values).pooler_output
os.makedirs('ship',exist_ok=True); x=torch.randn(1,3,224,224)
with torch.no_grad(): torch.onnx.export(V(m),(x,),'ship/eyes32.onnx',input_names=['pixel_values'],output_names=['pooler_output'],opset_version=17,dynamo=False,do_constant_folding=True)
from onnxruntime.quantization.matmul_nbits_quantizer import MatMulNBitsQuantizer
q=MatMulNBitsQuantizer(onnx.load('ship/eyes32.onnx'),block_size=32,is_symmetric=True,accuracy_level=4,bits=8); q.process(); q.model.save_model_to_file('ship/eyes.onnx',use_external_data_format=False)
W=(s['W']*s['scale']).float().cpu().numpy().T; b=s['b'].float().cpu().numpy(); W=W-W.mean(1,keepdims=True); b=b-b.mean(); o=open('ship/menu.bin','wb'); o.write(struct.pack('>iii',0x4d454e55,W.shape[0],len(s['ids'])))
for k,i in enumerate(s['ids']):
    w=W[:,k]; c=float(np.abs(w).max())/127; n=str(i).encode(); o.write(struct.pack('>H',len(n))+n+struct.pack('>ff',float(b[k]),c)+np.round(w/c).astype(np.int8).tobytes())
o.close(); import onnxruntime as ort
for f in ('ship/eyes32.onnx','ship/eyes.onnx'):
    n=ort.InferenceSession(f,providers=['CPUExecutionProvider']); y=n.run(None,{'pixel_values':x.numpy()})[0]
    with torch.no_grad(): z=V(m)(x).numpy()
    print(f,round(os.path.getsize(f)/1e6,1),'MB, likeness',float((y*z).sum()/np.linalg.norm(y)/np.linalg.norm(z)))
print('menu',os.path.getsize('ship/menu.bin')/1e6)
