# Writes down which photos round one held back, so that every later round is scored on the same ones. Uses the lines of round one that picked them (train_names.py as it was then: the first eight photos of every food, in an order fixed by a seed).
import json,numpy as np,random,collections
s=open('train_name.py',encoding='utf8').read().split('\n'); ns={}
a=next(i for i,l in enumerate(s) if l.startswith('R=np.load')); b=next(i for i,l in enumerate(s) if l.startswith('V=set(val)'))
exec("import json,numpy as np,random,collections,zipfile,io\nfrom PIL import Image\nNOISY={'wild2','wild3','wild4','archana','sweets','recipes5000'}\n"+'\n'.join(s[a:b]).replace("'index.json'","'index1.json'"),ns)
json.dump([[p,a] for p,a,_ in ns['val']],open('held.json','w')); print(len(ns['val']),'held back')
