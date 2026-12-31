"""Real people's open speech, so that TinyASR does not forget everything but food. people.py <fleurs-ta|fleurs-en|mile|globe> <part/parts> <out folder>
Leaves flac/*.flac (mono, 16 kHz) and rows.jsonl {"id","text","l","part","source","s"}. Only sources that need no login and no accepted terms.
The test parts of FLEURS and of the IISc-MILE corpus are never read."""
import sys, os, io, csv, json, tarfile, urllib.request as net, numpy as np, soundfile as sf
from scipy.signal import resample_poly
kind, out = sys.argv[1], sys.argv[3]; part, parts = map(int, sys.argv[2].split('/')); os.makedirs(out + '/flac', exist_ok=True); H = 'https://huggingface.co/datasets'; rows = open(out + '/rows.jsonl', 'w', encoding='utf-8'); total = {}
def put(i, w, sr, text, l, side):
    if w.ndim > 1: w = w.mean(1)
    if sr != 16000: g = np.gcd(sr, 16000); w = resample_poly(w, 16000 // g, sr // g)
    s = len(w) / 16000; text = ' '.join(text.split())
    if not .8 <= s <= 20 or not text or np.abs(w).max() < .01: return
    sf.write(f'{out}/flac/{i}.flac', np.clip(w, -1, 1), 16000, 'PCM_16'); rows.write(json.dumps({'id': i, 'text': text, 'l': l, 'part': side, 'source': kind, 's': round(s, 2)}, ensure_ascii=False) + '\n'); total[side] = total.get(side, 0) + s
def get(url, to): print(url, flush=True); net.urlretrieve(url, to)
if kind.startswith('fleurs'):
    l = kind[-2:]; b = f"{H}/google/fleurs/resolve/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data/{ {'ta': 'ta_in', 'en': 'en_us'}[l]}"
    for side, name in (('train', 'train'), ('valid', 'dev')):
        get(f'{b}/{name}.tsv', 'x.tsv'); get(f'{b}/audio/{name}.tar.gz', 'x.tgz'); text = {r[1]: r[2] for r in csv.reader(open('x.tsv', encoding='utf-8'), delimiter='\t', quoting=csv.QUOTE_NONE)}
        with tarfile.open('x.tgz') as t:
            for m in t:
                n = os.path.basename(m.name)
                if m.isfile() and n in text: w, sr = sf.read(io.BytesIO(t.extractfile(m).read()), dtype='float32'); put(f'fleurs-{l}-{name}-{n[:-4]}', w, sr, text[n], l, side)
else:
    import pyarrow.parquet as pq
    if kind == 'mile': files = [(f'data/train-{i:05}-of-00048.parquet', 'valid' if i == 47 else 'train') for i in (list(range(0, 47, 4)) + [47])]; base = f'{H}/deepdml/iisc-mile-tamil-asr/resolve/32f434a8e3fe6705304964fffd90dab3383ee6d1'
    else: files = [('data/val-*', 'valid')] + [(f'data/train-{i:05}-of-00164.parquet', 'train') for i in range(0, 164, 6)]; base = f'{H}/MushanW/GLOBE_V2/resolve/ff1d667d02492b92f6c019c2c35b2db04e61a077'
    if kind == 'globe':
        names = [x['path'] for x in json.load(net.urlopen(f'https://huggingface.co/api/datasets/MushanW/GLOBE_V2/tree/ff1d667d02492b92f6c019c2c35b2db04e61a077/data?limit=1000'))]; files = [(n, 'valid') for n in names if '/val-' in n] + files[1:]; people = {}
    for f, side in files[part::parts]:
        get(f'{base}/{f}', 'x.parquet'); n = 0
        for b in pq.ParquetFile('x.parquet').iter_batches(batch_size=64):
            for r in b.to_pylist():
                if kind == 'globe':
                    # Speakers of India and its neighbours, not too much of anybody.
                    if 'India' not in (r['accent'] or ''): continue
                    k = r['speaker_id']; people[k] = people.get(k, 0) + 1
                    if people[k] > 60: continue
                    text = r['transcript']; i = f"globe-{os.path.basename(f)[:11]}-{n:05}"
                else:
                    text = r['transcription']; i = 'mile-' + str(r['id']).replace('/', '_')
                    if side == 'valid' and n >= 250: break
                n += 1; w, sr = sf.read(io.BytesIO(r['audio']['bytes']), dtype='float32'); put(i, w, sr, text, 'en' if kind == 'globe' else 'ta', side)
        os.remove('x.parquet'); print(f, n, flush=True)
print(kind, sys.argv[2], {k: f'{v / 3600:.2f} h' for k, v in total.items()})
