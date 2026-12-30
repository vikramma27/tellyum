# The app's engine (ONNX Runtime 1.28) has no cosine for 64-bit numbers. What never changes is worked out here once and kept in the file.
import onnxruntime as o,shutil,os,onnx,collections
shutil.copy('ship/finder.onnx','ship/finder_raw.onnx') if not os.path.exists('ship/finder_raw.onnx') else None
q=o.SessionOptions(); q.graph_optimization_level=o.GraphOptimizationLevel.ORT_ENABLE_BASIC; q.optimized_model_filepath='ship/finder.onnx'; o.InferenceSession('ship/finder_raw.onnx',q,providers=['CPUExecutionProvider'])
m=onnx.load('ship/finder.onnx'); print(os.path.getsize('ship/finder.onnx')/1e6,'MB',m.ir_version,[(x.domain,x.version) for x in m.opset_import],{k:v for k,v in collections.Counter((n.domain,n.op_type) for n in m.graph.node).items() if k[0] or k[1] in('Cos','Sin')})
