"""One share of the dishes: fetch freely licensed photos from Wikimedia Commons and turn each into numbers. see.py <share> <shares>"""
import sys, json, io, time, random, urllib.request, urllib.parse, os, numpy as np, onnxruntime as ort
from PIL import Image, ImageOps
share, shares = int(sys.argv[1]), int(sys.argv[2]); random.seed(7); H = {'User-Agent': 'tellyum-bench/1.0'}
def get(u):
    for k in range(5):
        try: return urllib.request.urlopen(urllib.request.Request(u, headers=H), timeout=40).read()
        except Exception as e: err = e; time.sleep(3 * (k + 1))
    print('lost', u[:120], err); return None
nets = {m: ort.InferenceSession(m + '.onnx', providers=['CPUExecutionProvider']) for m in ('p224', 'p384')}
def numbers(im, m, side):
    a = np.asarray(im.resize((side, side), Image.BILINEAR), np.float32) / 127.5 - 1; n = nets[m]; o = n.run(['pooler_output'], {n.get_inputs()[0].name: a.transpose(2, 0, 1)[None]})[0][0]; return o / np.linalg.norm(o)
rows, spent, thumbs = [], {'p224': [], 'p384': []}, 'thumbs'; os.makedirs(thumbs, exist_ok=True); start = time.time()
for i, dish in enumerate(json.load(open('eyes/dishes.json'))):
    if i % shares != share: continue
    if time.time() - start > 1500: print('out of time before', dish, flush=True); break    # what is there is kept
    q = {'action': 'query', 'format': 'json', 'generator': 'categorymembers', 'gcmtype': 'file', 'gcmlimit': 200, 'gcmtitle': 'Category:' + dish, 'prop': 'imageinfo', 'iiprop': 'url|mime|extmetadata', 'iiurlwidth': 640, 'iiextmetadatafilter': 'LicenseShortName|Artist'}
    b = get('https://commons.wikimedia.org/w/api.php?' + urllib.parse.urlencode(q)); l = [p for p in (json.loads(b).get('query', {}).get('pages', {}) if b else {}).values() if p.get('imageinfo') and p['imageinfo'][0].get('mime') == 'image/jpeg']; random.shuffle(l); n = 0; per = {}
    for p in l:
        if n >= 45 or time.time() - start > 1500: break
        x = p['imageinfo'][0]; who = x.get('extmetadata', {}).get('Artist', {}).get('value', '?')[:200]
        if per.get(who, 0) >= 6: continue    # one busy photographer must not decide a dish
        d = get(x.get('thumburl') or x['url'])
        if not d: continue
        try: im = ImageOps.exif_transpose(Image.open(io.BytesIO(d))).convert('RGB')
        except Exception: continue
        e = {}
        for m, s in (('p224', 224), ('p384', 384)): t = time.time(); e[m] = numbers(im, m, s); spent[m].append(time.time() - t)
        w, h = im.size; c = min(w, h); sq = im.crop(((w - c) // 2, (h - c) // 2, (w + c) // 2, (h + c) // 2)); e['crop'] = numbers(sq, 'p224', 224)
        f = f'{share}_{len(rows)}.jpg'; sm = im.copy(); sm.thumbnail((150, 150)); sm.save(f'{thumbs}/{f}', quality=70); rows.append((dish, who, p['title'], f, x.get('extmetadata', {}).get('LicenseShortName', {}).get('value', '?'), e)); n += 1; per[who] = per.get(who, 0) + 1; time.sleep(.15)
    print(dish, n, round(time.time() - start), 's', flush=True)
np.savez_compressed(f'eyes_{share}.npz', meta=np.array([json.dumps(r[:5]) for r in rows]), **{k: np.array([r[5][k] for r in rows], np.float32) for k in ('p224', 'p384', 'crop')})
print({k: round(1000 * float(np.median(v))) for k, v in spent.items()}, 'ms a photo')
