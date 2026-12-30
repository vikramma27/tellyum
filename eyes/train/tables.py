import pyarrow.parquet as pq,glob,json,io,zipfile,sys,time,os,concurrent.futures as cf
from PIL import Image
D='big/data/'
def small(b):
    try:
        im=Image.open(io.BytesIO(b)).convert('RGB'); f=256/min(im.size)
        if f>=1 and b[:3]==b'\xff\xd8\xff' and len(b)<40000: return b
        if f<1: im=im.resize((round(im.width*f),round(im.height*f)),Image.BICUBIC)
        o=io.BytesIO(); im.save(o,'JPEG',quality=87); return o.getvalue()
    except Exception: return None
for d,o,names in (('Food121-224','world121',None),('indian','sohl43','info')):
    fs=sorted(glob.glob(D+d+'/**/*.parquet',recursive=True)); L=None; n=0; z=zipfile.ZipFile(f'packs/{o}.part','w'); t=time.time()
    for f in fs:
        p=pq.ParquetFile(f); m=json.loads(p.schema_arrow.metadata.get(b'huggingface',b'{}')); L=(m.get('info',{}).get('features',{}).get('label',{}) or {}).get('names') or L
        if L is None and names: J=json.load(open(D+d+'/info.json')); q=next(x for x in (J.get('id2label'),J.get('label_names'),J.get('classes'),J.get('class_names'),J.get('labels')) if x); L={int(k):v for k,v in q.items()} if isinstance(q,dict) else q
        with cf.ThreadPoolExecutor(3) as ex:
            for b in p.iter_batches(200,columns=['image','label']):
                R=b.to_pylist()
                for r,x in zip(R,ex.map(lambda r:small(r['image']['bytes']),R)):
                    if x: z.writestr(f"{L[r['label']] if not isinstance(r['label'],str) else r['label']}/{n}.jpg",x); n+=1
        print(o,n,round(time.time()-t),flush=True)
    z.close(); os.replace(f'packs/{o}.part',f'packs/{o}.zip')
