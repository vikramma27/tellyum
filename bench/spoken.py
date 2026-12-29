"""What the Tamil hearing models make of spoken food sentences and of real recordings (FLEURS, CC-BY 4.0).
spoken.py <speech folder> <voice folder> <conformer folder>. Leaves out/heard.json and out/letters.npz for tuning.
The food sentences are spoken by the app's own two Tamil voices, so they are easier than people: good for comparing, not a promise."""
import sys, os, json, time, subprocess, numpy as np, soundfile as sf
if len(sys.argv) == 3:  # spoken.py <whisper-cli> <model>: the second hearing model over the same sounds
    d = json.load(open('out/heard.json', encoding='utf-8')); t = time.time(); todo = [o for o in d['rows'] if o['kind'] != 'people' or o['file'] <= 'people_060.wav']
    r = subprocess.run([sys.argv[1], '-m', sys.argv[2], '-l', 'ta', '-nt', '-np', '-t', '4', '-otxt'] + ['wav/' + o['file'] for o in todo], capture_output=True)
    if r.returncode: sys.exit(r.stderr.decode('utf-8', 'replace')[-2000:])
    for o in todo: o['whisper'] = ' '.join(open(f"wav/{o['file']}.txt", encoding='utf-8', errors='replace').read().split())
    json.dump(d, open('out/heard.json', 'w', encoding='utf-8'), ensure_ascii=False); print(f"whisper {(time.time() - t) / len(todo):.1f} s a sentence"); sys.exit()
speech, voice, ears = sys.argv[1:4]; sys.path.insert(0, voice); os.makedirs('out', exist_ok=True); os.makedirs('wav', exist_ok=True)
from scipy.signal import resample_poly
from indic_tiny_tts.export.onnx_infer import TinyTTSOnnx
import onnx_asr
rng = np.random.default_rng(7); items = []
tts = TinyTTSOnnx(voice, threads=4); names = list(tts.voices)
for i, x in enumerate(json.load(open('bench/spoken.json', encoding='utf-8'))):
    v = names[i % len(names)]; w = np.asarray(tts.synthesize(x['s'], voice=v), dtype=np.float32); w = resample_poly(w, 16000, tts.sample_rate).astype(np.float32); w *= .5 / max(1e-3, np.abs(w).max())
    # A kitchen: soft hiss with more low tones, 12 dB under the voice.
    n = np.cumsum(rng.standard_normal(len(w))); n = n - np.convolve(n, np.ones(400) / 400, 'same') + 3 * rng.standard_normal(len(w)); n *= np.sqrt((w ** 2).mean() / (n ** 2).mean()) * 10 ** (-12 / 20)
    for k, a in (('clean', w), ('noise', w + n)): p = f'wav/food_{k}_{i:03}.wav'; sf.write(p, a, 16000, 'PCM_16'); items.append((f'food_{k}', x['s'], p))
seen = set()
for r in (l.rstrip('\n').split('\t') for l in open(f'{speech}/test.tsv', encoding='utf-8')):
    p = f'{speech}/test/{r[1]}'
    if r[0] not in seen and os.path.exists(p) and len(seen) < 200: seen.add(r[0]); a, sr = sf.read(p, dtype='float32'); q = f'wav/people_{len(seen):03}.wav'; sf.write(q, a, sr, 'PCM_16'); items.append(('people', r[2], q))
m = onnx_asr.load_model('nemo-conformer-ctc', ears, quantization='int8').asr; letters = {}; out = []; t = time.time()
vocab = [m._vocab[i] for i in range(len(m._vocab))]; blank = m._blank_idx
for kind, ref, p in items:
    a = sf.read(p, dtype='float32')[0]; f, n = m._preprocessor(a[None], np.array([len(a)], dtype=np.int64)); lp, n = m._encode(f, n); lp = lp[0, :n[0]]; best = lp.argmax(1); text = ''.join(vocab[k] for j, k in enumerate(best) if k != blank and (j == 0 or best[j - 1] != k)).strip()
    letters[os.path.basename(p)] = lp.astype(np.float16); out.append({'kind': kind, 'file': os.path.basename(p), 'ref': ref, 'conformer': text})
print('conformer', (time.time() - t) / len(items), 's a sentence', vocab[:20], blank, letters[os.path.basename(items[0][2])].shape)
json.dump({'vocab': vocab, 'blank': int(blank), 'rows': out}, open('out/heard.json', 'w', encoding='utf-8'), ensure_ascii=False); np.savez_compressed('out/letters.npz', **letters)
for o in out[:260:26]: print(o)
