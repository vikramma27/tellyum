"""Word and letter errors of whisper models on 60 sentences of FLEURS (CC-BY 4.0). ears.py <lang> <folder> <whisper-cli> <name=model>..."""
import sys,subprocess,unicodedata,os,time,re
lang,d,cli,models=sys.argv[1],sys.argv[2],sys.argv[3],sys.argv[4:]
rows=[l.rstrip('\n').split('\t') for l in open(f'{d}/test.tsv',encoding='utf-8')]; seen=set(); pick=[]
for r in rows:
    if r[0] in seen: continue
    p=f'{d}/test/{r[1]}'
    if os.path.exists(p): seen.add(r[0]); pick.append((p,r[2]))
    if len(pick)==60: break
def norm(s): s=unicodedata.normalize('NFC',s).lower(); return re.sub(r'\s+',' ',''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in s)).strip()
def dist(a,b):
    q=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        o,q[0]=q[0],i
        for j,y in enumerate(b,1): o,q[j]=q[j],min(q[j]+1,q[j-1]+1,o+(x!=y))
    return q[-1]
if len(pick)<30: sys.exit(f'only {len(pick)} recordings')
out='| Hearing model | Language | Wrong words | Wrong letters | Time a sentence |\n|---|---|---|---|---|\n'
for m in models:
    n,f=m.split('=',1); t=time.time(); r=subprocess.run([cli,'-m',f,'-l',lang.split('_')[0],'-nt','-np','-t','4','-otxt']+[p for p,_ in pick],capture_output=True); t=time.time()-t
    if r.returncode: sys.exit(r.stderr.decode('utf-8','replace')[-2000:])
    hyp=[]
    for p,_ in pick:
        with open(p+'.txt',encoding='utf-8',errors='replace') as h: hyp.append(h.read())
        os.remove(p+'.txt')
    we=wn=ce=cn=0
    for (p,ref),h in zip(pick,hyp): a,b=norm(ref),norm(h); we+=dist(a.split(),b.split()); wn+=len(a.split()); ce+=dist(a,b); cn+=len(a)
    out+=f'| {n} | {lang} | {we/wn:.1%} | {ce/cn:.1%} | {t/len(pick):.1f} s |\n'; print(n,'| REF',pick[0][1],'| GOT',hyp[0].strip(),flush=True)
print(out); open(f'ears-{lang}.md','w').write(out)
if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'],'a').write(out)
