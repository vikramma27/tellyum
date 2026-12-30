# Boxed sets into one shape. python boxes_make.py fr22|sohl|<yolo pack>
import sys,io,json,zipfile,os,glob
from PIL import Image
def out(name,it,least=.0006):
    os.makedirs('boxes',exist_ok=True); I={}; n=0
    with zipfile.ZipFile(f'boxes/{name}.part','w') as z:
        for b,B in it:
            try: im=Image.open(io.BytesIO(b)).convert('RGB')
            except Exception: continue
            w,h=im.size; B=B(w,h) if callable(B) else B; f=min(1,720/max(w,h)); q=[[max(0,x0)*f,max(0,y0)*f,min(w,x1)*f,min(h,y1)*f] for x0,y0,x1,y1 in B if (x1-x0)*(y1-y0)>least*w*h and x1-x0>4 and y1-y0>4]
            if not q: continue
            if f<1: im=im.resize((round(w*f),round(h*f)),Image.BICUBIC)
            o=io.BytesIO(); im.save(o,'JPEG',quality=88); z.writestr(f'{n}.jpg',o.getvalue()); I[str(n)]=[im.width,im.height,[[round(a,1) for a in r] for r in q]]; n+=1
        z.writestr('index.json',json.dumps(I))
    os.replace(f'boxes/{name}.part',f'boxes/{name}.zip'); print(name,n,'photos',sum(len(v[2]) for v in I.values()),'foods')
def fr22():
    import pyarrow.parquet as pq
    for p in sorted(glob.glob('data/food_recognition_2022_processed/*.parquet')):
        for g in pq.ParquetFile(p).iter_batches(64,columns=['image','objects']):
            for r in g.to_pylist():
                o=r['objects']; B=o['bbox'] if isinstance(o,dict) else [a['bbox'] for a in o]; yield r["image"]["bytes"],[[x,y,x+w,y+h] for y,x,h,w in B]
def outlines():
    import ast,collections
    z=zipfile.ZipFile('zips/fr22raw.zip')
    for r in ('public_training_set_release_2.0','public_validation_set_2.0'):
        d=json.loads(z.read(r+'/annotations.json')); A=collections.defaultdict(list)
        for a in d['annotations']:
            g=a['segmentation']; g=ast.literal_eval(g) if isinstance(g,str) else g; X=[v for p in g for v in p[::2]]; Y=[v for p in g for v in p[1::2]]
            if X: A[str(a['image_id'])].append([min(X),min(Y),max(X),max(Y)])
        for i in d['images']:
            if str(i['id']) in A: yield z.read(f"{r}/images/{i['file_name']}"),A[str(i['id'])]
def yolo(pics,read):
    for p,lab in pics:
        try: t=read(lab).decode('utf8','ignore').split('\n')
        except Exception: continue
        L=[[float(v) for v in l.split()[1:]] for l in t if len(l.split())>=5]
        def B(w,h,L=L): return [[(v[0]-v[2]/2)*w,(v[1]-v[3]/2)*h,(v[0]+v[2]/2)*w,(v[1]+v[3]/2)*h] if len(v)<6 else [min(v[::2])*w,min(v[1::2])*h,max(v[::2])*w,max(v[1::2])*h] for v in L]
        yield read(p),B
if __name__=='__main__':
    for a in sys.argv[1:]:
        if a=='fr22': out(a,outlines())
        elif a=='sohl':
            L=[(p,os.path.splitext(p.replace('images','labels'))[0]+'.txt') for p in glob.glob('data/sohl/**/*.*',recursive=True) if p.lower().endswith(('.jpg','.png','.jpeg'))]; out(a,yolo(L,lambda p:open(p,'rb').read()))
        else:
            z=zipfile.ZipFile(f'packs/{a}.zip'); N=set(z.namelist()); L=[(p,os.path.splitext(p.replace('images','labels'))[0]+'.txt') for p in N if p.lower().endswith(('.jpg','.png','.jpeg'))]; L=[(p,q if q in N else os.path.splitext(p)[0]+'.txt') for p,q in L]; out(a,yolo([(p,q) for p,q in L if q in N],z.read))
