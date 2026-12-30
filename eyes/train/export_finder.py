import sys,torch,os,numpy as np,onnx
from transformers import DFineForObjectDetection
m=DFineForObjectDetection.from_pretrained(sys.argv[1]).eval()
class V(torch.nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,pixel_values): o=s.m(pixel_values=pixel_values); return o.logits.sigmoid().amax(-1),o.pred_boxes
os.makedirs('ship',exist_ok=True); x=torch.rand(1,3,640,640)
with torch.no_grad(): torch.onnx.export(V(m),(x,),'ship/finder.onnx',input_names=['pixel_values'],output_names=['sure','frames'],opset_version=17,dynamo=False,do_constant_folding=True)
import onnxruntime as ort,time
n=ort.InferenceSession('ship/finder.onnx',providers=['CPUExecutionProvider']); t=time.time(); y=n.run(None,{'pixel_values':x.numpy()}); print(round(time.time()-t,2),'s',round(os.path.getsize('ship/finder.onnx')/1e6,1),'MB'); 
with torch.no_grad(): z=V(m)(x)
print(np.abs(y[0]-z[0].numpy()).max(),np.abs(y[1]-z[1].numpy()).max(),y[0].shape,y[1].shape)
