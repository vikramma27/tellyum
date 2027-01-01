# After export_name.py and export_find.py: writes the new entry of voice/models.json, the test numbers and menu.bin into the app. python pack_app.py <repo> <release tag>
import sys,json,hashlib,os,shutil,re,numpy as np,onnxruntime as ort
R,tag=sys.argv[1:3]; U=f'https://github.com/<owner>/<repo>/releases/download/{tag}/'
p=R+'/voice/models.json'; s=json.load(open(p,encoding='utf8')); F=[]
for f,l,a in (('eyes.onnx','CC BY-NC-SA 4.0','SigLIP 2 base by Google (Apache-2.0), further trained for Tellyum on the photo collections named in the notices, some of which allow only non-commercial use'),('finder.onnx','CC BY-NC-SA 4.0','D-FINE nano by Peng and others (Apache-2.0), further trained for Tellyum on the photo collections named in the notices, some of which allow only non-commercial use')):
    b=open('ship/'+f,'rb').read(); F.append({'path':f,'url':U+f,'bytes':len(b),'sha256':hashlib.sha256(b).hexdigest(),'licence':l,'attribution':a})
s['eyes']={'folder':'eyes','bytes':sum(x['bytes'] for x in F),'files':F}; json.dump(s,open(p,'w',encoding='utf8',newline='\n'),indent=2,ensure_ascii=False); open(p,'a',newline='\n').write('\n')
shutil.copy('ship/menu.bin',R+'/app/src/main/assets/menu.bin')
i=np.arange(224*224); x,y=i%224,i//224; c=np.where((x-112)**2+(y-112)**2<3600,0xF0EBDC,((x*255//223)<<16)|((y*255//223)<<8)|((x+y)%256)); im=np.stack([(c>>16)&255,(c>>8)&255,c&255]).reshape(1,3,224,224).astype(np.float32)/127.5-1
o=ort.SessionOptions(); o.intra_op_num_threads=2; e=ort.InferenceSession('ship/eyes.onnx',o,providers=['CPUExecutionProvider']).run(None,{'pixel_values':im})[0][0]; e/=np.linalg.norm(e); v=', '.join(f'{float(z):.4f}f' for z in e[::48])
q=R+'/voice/src/test/kotlin/tellyum/voice/ModelsTest.kt'; t=open(q,encoding='utf8').read(); t,n=re.subn(r'val should = floatArrayOf\([^)]*\)',f'val should = floatArrayOf({v})',t,count=1); assert n==1; open(q,'w',encoding='utf8',newline='\n').write(t); print(json.dumps(s['eyes'],indent=1)); print(v)

# The same drawn plate as in the test of the finder.
i=np.arange(640*640); x,y=i%640,i//640; c=np.where((x-200)**2+(y-320)**2<10000,0xF0EBDC,np.where((x-450)**2+(y-320)**2<8100,0xB4641E,((110+x%7)<<16)|((90+y%5)<<8)|70)); im=np.stack([(c>>16)&255,(c>>8)&255,c&255]).reshape(1,3,640,640).astype(np.float32)/255
p,f=ort.InferenceSession('ship/finder.onnx',o,providers=['CPUExecutionProvider']).run(None,{'pixel_values':im}); out=[]
for k in np.argsort(-p[0]):
    if p[0,k]<.3 or len(out)>=16: break
    a,b,w,h=f[0,k]; u=np.clip([a-w/2,b-h/2,a+w/2,b+h/2],0,1); A=(u[2]-u[0])*(u[3]-u[1])
    def same(v): q=max(0,min(u[2],v[2])-max(u[0],v[0]))*max(0,min(u[3],v[3])-max(u[1],v[1])); return q/(A+(v[2]-v[0])*(v[3]-v[1])-q)
    if A>.0005 and all(same(v[1])<=.55 for v in out): out.append((float(p[0,k]),u))
n=[z for s_,u in out for z in (s_,*u)]; assert out,'the finder sees nothing in the drawn plate'
t=open(q,encoding='utf8').read(); j=t.index('finderMatchesTheOriginal'); head,tail=t[:j],t[j:]; tail,m=re.subn(r'val should = floatArrayOf\([^)]*\)','val should = floatArrayOf('+', '.join(f'{z:.4f}f' for z in n)+')',tail,count=1); assert m==1; open(q,'w',encoding='utf8',newline='\n').write(head+tail); print(n)
