"""ours.py <ours.tsv>: counts the app's own reader by the same list and the same rule as ask.py."""
import re,sys
G={}
for l in open(sys.argv[1],encoding='utf8'):
    k,ms,a,o=l.rstrip('\n').split('\t'); G[k]=(int(ms),[(x.rsplit('~',1)[0],float(x.rsplit('~',1)[1])) for x in a.split('|') if x],[x for x in o.split('|') if x])
n=hit=one=al=whole=extra=said=ch=cn=0
for l in open('plates/truth.txt',encoding='utf8'):
    if l[0]=='#' or '|' not in l: continue
    k,rest=l.split('|',1); k=k.strip()
    if k not in G: continue
    ms,got,more=G[k]; used=set(); miss=[]; n+=1
    for it in rest.split(';'):
        it=it.strip(); c=None
        if re.search(r'=\d+$',it): it,c=it.rsplit('=',1)
        rx=re.compile('|'.join(re.escape(w.strip()) for w in it.split('/')),re.I); m=[i for i,g in enumerate(got) if rx.search(g[0])]; al+=1
        if m:
            hit+=1; one+=1; used|=set(m)
            if c: cn+=1; ch+=any(abs(got[i][1]-int(c))<.01 for i in m)
        else: miss.append(it.split('/')[0]); one+=any(rx.search(x) for x in more)
    whole+=not miss; said+=len(got); extra+=len(got)-len(used); print(f"{k}: {got} MISSED {miss} EXTRA {[g[0] for i,g in enumerate(got) if i not in used]}")
print(f"OURS: {n} plates, found {hit}/{al} foods = {100*hit/al:.1f} %, with one touch {one} = {100*one/al:.1f} %, nothing missed on {whole}, counts right {ch}/{cn}, not on my list {extra} of {said}, middle time {sorted(v[0] for v in G.values())[len(G)//2]} ms")
