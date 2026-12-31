# Cuts from wild2 named by eye from the contact sheets. Anything unclear is left out.
import json,zipfile,numpy as np
d=np.load('cuts_wild2.npz'); g=d['i'][:,0]; p=d['p'][:,0]
def top(n,k=10**6): return sorted(np.where(g==n)[0].tolist(),key=lambda i:-p[i])[:k]
def less(l,s): x=set(map(int,s.split())); return [i for i in l if i not in x]
N=lambda s:list(map(int,s.split()))
H={
'rice_cooked':less(top('rice_cooked',153),'1908 168 3196 3191 3185 3195 3206 3213 1946 1286 2563 1036 3302 1961 3439 1968 1567 989 1912 1913 1858 1854 1100 1945 2599 317 3452 3001 3002 3289 3339 2574 1909 1970 2161 3388 1974 1973 647 1871 851 494 2069 1018')+N('2445 2304 888 950 1028 1167 862 867 873 654 1528 593 1037'),
'curd_rice':N('2448 2475 2476 2456 2460 2464 2441 2482 2567 2570 1033 2465 2495 2483 2452 2435 1611 2496 2578 2564 2430 2569 2511'),
'sambar':less(top('sambar'),'374 460 2615 2202 2223 2798 2728 511 761 1464 2372 1375 1480 2801 1023 1492 1398 2488 2489 1551 2523 1369 567 685 1532 2366 469 470 1456 2395 3109 3273 2353 2855 2199 2184 2424 1093 1366 1397 1367 1236'),
'rasam':N('2553 956 2377 2351 1314 2558 2528 965 1377 1290 2305 1063 448 2333'),
'dal_tadka':N('1845 1879 1877 1940 1883 1880 1860 1868 1878 1838 1874 1893 932'),
'appalam':less(top('appalam'),'697 695 556 554 551 553 552 550 812 1716 841 1239 2544 687 565 1539 198')+N('594 628 1059'),
'curd':N('1246 533 1417 958 964 1473 1094 1490 1428 1459 1544 2534 1542 367 1802'),
'raita':N('2529 613 2382 2899'),
'coconut_chutney':N('88 118 87 2794 86 75 101 99 84 2436 325 357 421 2346 80 323 320 322 310 193 2652'),
'mint_chutney':N('699 280 795 368 349 343 336 337 625 282 1832 303 136 241 2383'),
'avial':N('2741 2754 2830 2829 2729 2748 2765 1153 2771 2809 2720 2827 2744 2745 2793 2821 2721 656 1055 1041 871 2764 585 1207 2590 1196'),
'mixed_pickle':N('881 1296 884 887 335'),'mixed_veg_poriyal':N('439 436'),'vendakkai_poriyal':N('2626 646'),
'keerai_poriyal':N('2847 2595 1334 1391 2593 2526'),
'chicken_65':N('2882 2883 2889 2890 2892 2895 2906 2912 2914 2916 2919 2907'),
'chilli_chicken':N('3003 3007 3008 3033 3035 3039 3041 3029 3050 3052 3060 3000 3049'),
'chicken_lollipop':N('3073 3088 3113 3129 3140 3170 3172 3138 3130'),
'chicken_fry_masala':N('3249 3254 3255 3256 3232 3248 3247'),
'chettinad_chicken_curry':N('3209 3214 3217 3220 3221 3222 3226 3229'),
'butter_chicken':N('3281 3288 3291 3293 3305 3307 3330 3350 3349 3374 3418 3512'),
'chicken_kurma':N('3377 3383 3384 3391 3400 3402 3446 3450 3451 3453 3461'),
'onion':N('2522 702 974 1575 3322 3323 2629 1751 3321 1576 1748 2628 2033 3028 3445 2026 3362 3415 1577 2871 3056 561 2898')}
ids=set(d['i'].ravel().tolist()); z=zipfile.ZipFile('cuts_wild2.zip'); seen={}
with zipfile.ZipFile('packs/hand.zip','w') as o, open('packs/hand.jsonl','w',encoding='utf8') as j:
    for f,l in H.items():
        for i in l:
            assert i not in seen,(i,f,seen[i]); seen[i]=f; o.writestr(f'{f}/{i}.jpg',z.read(f'{i}.jpg')); j.write(json.dumps([f'{f}/{i}.jpg',str(d['k'][i])])+'\n')
# The same from the later searches
MORE={'wild4':{
'chicken_manchurian':'99 101 104 111 108','kung_pao_chicken':'681 682 684 685 686 691','schezwan_chicken':'438 439 687 693',
'chicken_fry_masala':'623 626 629 630 632 644 828 608','butter_chicken':'742 812 829 806 814 795',
'chicken_tikka_masala':'947 949 950 954 965 969 973 974 979 989 992 996 997 998'},'wild3':{}}
import os
if os.path.exists('more.json'): MORE.update(json.load(open('more.json')))
W2={json.loads(l)[0]:json.loads(l)[1] for l in open('packs/wild2.jsonl',encoding='utf8')}; taken={W2[str(d['k'][i])] for i in seen}
with zipfile.ZipFile('packs/hand.zip','a') as o, open('packs/hand.jsonl','a',encoding='utf8') as j:
    for w,M in MORE.items():
        if not M: continue
        e=np.load(f'cuts_{w}.npz'); y=zipfile.ZipFile(f'cuts_{w}.zip'); A={json.loads(l)[0]:json.loads(l)[1] for l in open(f'packs/{w}.jsonl',encoding='utf8')}
        for f,l in M.items():
            for i in N(l):
                k=str(e['k'][i])
                if w=='wild4' and A[k] in taken: continue
                o.writestr(f'{f}/{w}-{i}.jpg',y.read(f'{i}.jpg')); j.write(json.dumps([f'{f}/{w}-{i}.jpg',k,w])+'\n'); H.setdefault(f,[]).append(i)
print({k:len(v) for k,v in H.items()},sum(map(len,H.values())),'not among guesses:',[f for f in H if f not in ids])
