"""The sounds of the hearing test. sounds.py <voice folder> <ta|en> <FLEURS folder>
Food sentences spoken by the app's own two voices of that language, clean and with a kitchen behind them (12 dB), and real people reading
other sentences (FLEURS, CC BY 4.0). Leaves wav/*.wav and items-<language>.json. The voices are easier to hear than people."""
import sys, os, json, numpy as np, soundfile as sf
voice, lang, speech = sys.argv[1:4]; sys.path.insert(0, voice); os.makedirs('wav', exist_ok=True)
from scipy.signal import resample_poly
from indic_tiny_tts.export.onnx_infer import TinyTTSOnnx
here = os.path.dirname(os.path.abspath(__file__)); items = []; tts = TinyTTSOnnx(voice, threads=4); names = list(tts.voices); print(lang, names)
# Tanglish is written in Latin letters: the Tamil voice is told to read it as Tamil, with the English words in between.
latin = {**(tts.config.get('frontend') or {}), 'romanised': 'auto'} if lang == 'ta' else None
for kind, seed in (('practice', 7), ('sealed', 11)):
    said = json.load(open(f'{here}/{kind}.json', encoding='utf-8'))
    for l in ('ta', 'mix') if lang == 'ta' else ('en',):
        rng = np.random.default_rng(seed); tts.set_frontend(latin if l == 'mix' else None)
        for i, x in enumerate(x for x in said if x['l'] == l):
            w = np.asarray(tts.synthesize(x['s'], voice=names[i % len(names)], seed=i), dtype=np.float32); w = resample_poly(w, 16000, tts.sample_rate).astype(np.float32); w *= .5 / max(1e-3, np.abs(w).max())
            n = np.cumsum(rng.standard_normal(len(w))); n = n - np.convolve(n, np.ones(400) / 400, 'same') + 3 * rng.standard_normal(len(w)); n *= np.sqrt((w ** 2).mean() / (n ** 2).mean()) * 10 ** (-12 / 20)
            for k, a in (('clean', w), ('noise', w + n)):
                f = f'{kind}_{l}_{k}_{i:03}'; sf.write(f'wav/{f}.wav', a, 16000, 'PCM_16')
                # Tanglish has no fixed spelling, so what counts there is what the voice was told to say, in Tamil letters.
                items.append({'file': f, 'set': kind, 'l': l, 'how': k, 'ref': tts.normalize(x['s']) if l == 'mix' else x['s'], 's': len(w) / 16000, 'f': x['f'], 'n': x['n'], **({'alt': x['alt']} if 'alt' in x else {})})
seen = set()
for r in (l.rstrip('\n').split('\t') for l in open(f'{speech}/test.tsv', encoding='utf-8')):
    p = f'{speech}/test/{r[1]}'
    if r[0] in seen or not os.path.exists(p) or len(seen) == (200 if lang == 'ta' else 60): continue
    seen.add(r[0]); a, sr = sf.read(p, dtype='float32'); assert sr == 16000; f = f'people_{lang}_{len(seen):03}'; sf.write(f'wav/{f}.wav', a, sr, 'PCM_16'); items.append({'file': f, 'set': 'people', 'l': lang, 'how': 'clean', 'ref': r[2], 's': len(a) / sr})
json.dump(items, open(f'items-{lang}.json', 'w', encoding='utf-8'), ensure_ascii=False); print(len(items), 'sounds')
print([(o['ref']) for o in items if o['set'] == 'practice' and o['how'] == 'clean'][:400:40])
