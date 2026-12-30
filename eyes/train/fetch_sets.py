# Downloads one set at a time, shrinks its photos into packs/<name>.zip (labels kept), deletes the original.
import sys,os,io,time,json,shutil,zipfile,subprocess,threading,queue,urllib.request,concurrent.futures as cf
from PIL import Image,ImageOps
Image.MAX_IMAGE_PIXELS=60_000_000
IMG=('.jpg','.jpeg','.png','.webp','.bmp','.jfif'); LAB=('.txt','.csv','.json','.xml','.yaml','.yml','.md','.pbtxt','.record','.parquet','.names')
def small(a):
    b,side=a
    try:
        im=Image.open(io.BytesIO(b)); im.draft('RGB',(side*2,side*2)); im=ImageOps.exif_transpose(im).convert('RGB'); w,h=im.size
        if min(w,h)<48: return None
        f=side/(min(w,h) if side<400 else max(w,h))
        if f<1: im=im.resize((max(1,round(w*f)),max(1,round(h*f))),Image.BICUBIC)
        o=io.BytesIO(); im.save(o,'JPEG',quality=87); return o.getvalue()
    except Exception: return None
def pack(name,side,ex,src):
    z=zipfile.ZipFile(open(src,'rb',buffering=16<<20)); t=f'packs/{name}.part'; n=bad=0; L=sorted((i for i in z.infolist() if not i.is_dir()),key=lambda i:i.header_offset)
    with zipfile.ZipFile(t,'w',zipfile.ZIP_STORED) as o:
        P=[i for i in L if i.filename.lower().endswith(IMG) and i.file_size<40_000_000]
        for k in range(0,len(P),256):
            c=P[k:k+256]; B=[]
            for i in c:
                try: B.append((z.read(i),side))
                except Exception: B.append((b'',side))
            for i,r in zip(c,ex.map(small,B,chunksize=16)):
                if r is None: bad+=1
                else: o.writestr(i.filename,r); n+=1
        for i in L:
            if i.filename.lower().endswith(LAB) and i.file_size<900_000_000: o.writestr(i.filename,z.read(i),zipfile.ZIP_DEFLATED)
    z.fp.close(); os.replace(t,f'packs/{name}.zip'); print(time.strftime('%H:%M'),'packed',name,n,'photos',bad,'unusable',round(os.path.getsize(f'packs/{name}.zip')/1e9,2),'GB',flush=True)
    if n>0: os.remove(src)
def size(ref):
    try: return json.load(urllib.request.urlopen('https://www.kaggle.com/api/v1/datasets/view/'+ref,timeout=30)).get('totalBytesNullable') or 0
    except Exception: return 0
def down(q,Q):
    for name,ref,side in Q:
        if os.path.exists(f'packs/{name}.zip'): continue
        e='big/data/zips/'+name+'.zip'; p=e
        if not zipfile.is_zipfile(e):
            need=size(ref) or 3e9
            for _ in range(720):
                if shutil.disk_usage('.').free>need*1.3+7e9: p='zips/'+name+'.zip'; break
                if shutil.disk_usage('big').free>need+4e9: break
                time.sleep(10)
            else: print('no room',name,flush=True); continue
            print(time.strftime('%H:%M'),'fetching',name,round(need/1e9,2),'GB to',p[:2],flush=True)
        for _ in range(8):
            if zipfile.is_zipfile(p): break
            subprocess.run(['curl','-s','-f','-L','--retry','6','-C','-','-o',p,'https://www.kaggle.com/api/v1/datasets/download/'+ref],creationflags=0x08000000)
        if zipfile.is_zipfile(p): q.put((name,int(side),p))
        else: print('failed',name,flush=True)
    q.put(None)
if __name__=='__main__':
    Q=[l.split() for l in open(sys.argv[1]) if l.strip()]; q=queue.Queue(2); threading.Thread(target=down,args=(q,Q),daemon=True).start()
    with cf.ProcessPoolExecutor(2) as ex:
        while (j:=q.get()):
            try: pack(j[0],j[1],ex,j[2])
            except Exception as e: print('trouble',j,repr(e)[:200],flush=True)
    print('all done')
