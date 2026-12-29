import json,collections,numpy as np
import learn as L
z=np.load('last.npz'); top=z['top']; ok=z['ok']; id=z['id']; at={int(i):k for k,i in enumerate(id)}; lab=json.load(open('sorted.json')); c=collections.Counter(); n=collections.Counter(); g=collections.Counter()
for k,i in enumerate(id):
    r=lab.get(str(int(i))) or L.D[L.M[int(i)]['dish']]; r=r if isinstance(r,list) else L.D.get(r,[r]); n[r[0]]+=1; g[r[0]]+=bool(ok[k])
    if not ok[k]: c[(r[0],L.ids[top[k]])]+=1
print(c.most_common(70)); print(sorted([(round(g[d]/n[d],2),n[d],d) for d in n]))
print({k:v for k,v in L.D.items() if k in('Biryani','Chicken biryani','Mutton curry','Chicken curries','Fish curries','Naan','Chapati','Dal','Samosas','Bonda (snack)','Pakora','Grilled chicken','Tandoori chicken','Fried rice','Cooked rice','Boiled eggs')})
