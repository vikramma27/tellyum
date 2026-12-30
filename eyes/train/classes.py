import zipfile,glob,os,collections,re,json,sys
IMG=('.jpg','.jpeg','.png','.webp','.bmp','.jfif')
F=json.load(open('foods.json',encoding='utf8'))['foods']; n=lambda s:re.sub(r'[^a-z0-9]+',' ',s.lower()).strip()
X={}
for f in F:
    for k,a in enumerate([f['en']]+f.get('alias',[])): X.setdefault(n(a),[]).append((f['state']=='raw',k,f['id']))
def hit(c):
    c=n(c)
    for v in (c,c+'s',re.sub(r's$','',c),c.replace('kabab','kebab')):
        if v in X: return sorted(X[v])[0][2]
if __name__=='__main__':
    print(len(F),F[0])
    for p in sorted(glob.glob('packs/*.zip')):
        L=[a for a in zipfile.ZipFile(p).namelist() if a.lower().endswith(IMG)]; c=collections.Counter(a.split('/')[-2] if '/' in a else '-' for a in L); b=os.path.basename(p)[:-4]
        print(f'## {b} {len(L)} photos {len(c)} classes'); 
        if len(c)<8 : print(L[:3])
        if b not in('india239','ashish','southcarb'): print('  HIT',' '.join(f'{k}>{hit(k)}' if n(k)!=n((hit(k) or '')) else k for k in c if hit(k))[:2600]); print('  MISS',[k for k in c if not hit(k)][:140])
