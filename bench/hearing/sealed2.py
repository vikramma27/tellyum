"""The sounds of the second sealed set. sealed2.py jobs <iitm|zonos> > jobs.jsonl | sealed2.py wrap <jobs.jsonl> <raw wav folder> <noise folder>
Voices nobody trains or chooses with: IIT Madras (AI4Bharat Indic-TTS) and two voices of ZONOS3-Mini that jobs.py leaves out. Wyatt speaks only English: his Tamil cannot be understood. Each sentence once, clean and with
noise at 10 dB from the last fifth of DEMAND's kitchen, living room and cafeteria, which the training sets never use. Nobody reads or tunes towards these."""
import sys, os, json, zlib
here = os.path.dirname(os.path.abspath(__file__)); V = {'iitm': ['male', 'female'], 'zonos': ['Leonor', 'Wyatt']}
said = json.load(open(here + '/sealed2.json', encoding='utf-8')); n = {}
for x in said: x['i'] = n[x['l']] = n.get(x['l'], -1) + 1
if sys.argv[1] == 'jobs':
    # Two of three sentences by the voices of Madras, one by the held-out ones.
    for x in said:
        k = 'zonos' if x['i'] % 3 == 2 else 'iitm'
        if k == sys.argv[2]: print(json.dumps({'id': f"{x['l']}_{x['i']:03}", 'say': x.get('say', x['s']) if k == 'zonos' else x['s'], 'write': x['s'], 'voice': V[k][(x['i'] // 3 % 2 if x['l'] == 'en' else 0) if k == 'zonos' else (x['i'] + x['i'] // 3) % 2], 'l': x['l'], 'seed': 5000 + x['i']}, ensure_ascii=False))
else:
    import numpy as np, soundfile as sf
    by = {f"{x['l']}_{x['i']:03}": x for x in said}; os.makedirs('wav', exist_ok=True); items = []; places = {}
    for p in ('DKITCHEN', 'DLIVING', 'PCAFETER'): w = sf.read(f'{sys.argv[4]}/{p}/ch01.wav', dtype='float32')[0]; places[p] = w[len(w) * 4 // 5 + 16000:]
    for j in map(json.loads, open(sys.argv[2], encoding='utf-8')):
        w, _ = sf.read(f"{sys.argv[3]}/{j['id']}.wav", dtype='float32'); r = np.random.default_rng(zlib.crc32(('sealed2' + j['id']).encode())); w = np.concatenate([np.zeros(4800, np.float32), w, np.zeros(6400, np.float32)]); p = sorted(places)[r.integers(3)]; n = places[p]; a = int(r.integers(0, len(n) - len(w))); n = n[a:a + len(w)]
        n = n * np.sqrt((w ** 2).mean() / (n ** 2).mean()) * 10 ** (-10 / 20); x = by[j['id']]
        for how, y in (('clean', w), ('noise', w + n)): f = f"sealed2_{j['l']}_{how}_{x['i']:03}"; sf.write(f'wav/{f}.wav', np.clip(y, -1, 1), 16000, 'PCM_16'); items.append({'file': f, 'set': 'sealed2', 'l': j['l'], 'how': how, 'ref': x['s'], 's': len(y) / 16000, 'f': x['f'], 'n': x['n'], 'voice': j['voice'], **({'alt': x['alt']} if 'alt' in x else {})})
    for k, ls in (('ta', ('ta', 'mix')), ('en', ('en',))): json.dump([o for o in items if o['l'] in ls], open(f'items-{k}.json', 'w', encoding='utf-8'), ensure_ascii=False)
    print({(l, v): sum(o['l'] == l and o['voice'] == v for o in items) for l in ('ta', 'en', 'mix') for v in sorted({o['voice'] for o in items})}, f"{sum(o['s'] for o in items) / 60:.1f} min")
