"""Tamil hearing models on the same FLEURS sentences (CC-BY 4.0). tamil.py <speech folder> <name> <how many>"""
import sys, os, time, re, unicodedata, numpy as np, soundfile as sf
d, name, most = sys.argv[1], sys.argv[2], int(sys.argv[3]); seen, pick = set(), []
for r in (l.rstrip('\n').split('\t') for l in open(f'{d}/test.tsv', encoding='utf-8')):
    p = f'{d}/test/{r[1]}'
    if r[0] not in seen and os.path.exists(p): seen.add(r[0]); pick.append((p, r[2]))
    if len(pick) == most: break
norm = lambda s: re.sub(r'\s+', ' ', ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC', s).lower())).strip()
def dist(a, b):
    q = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        o, q[0] = q[0], i
        for j, y in enumerate(b, 1): o, q[j] = q[j], min(q[j] + 1, q[j - 1] + 1, o + (x != y))
    return q[-1]
if name == 'indicconformer':
    import onnx_asr; m = onnx_asr.load_model('nemo-conformer-ctc', 'model', quantization='int8'); hear = lambda p: m.recognize(sf.read(p, dtype='float32')[0], sample_rate=16000)
else:
    from faster_whisper import WhisperModel; m = WhisperModel('model', device='cpu', compute_type='int8', cpu_threads=4); hear = lambda p: ' '.join(s.text for s in m.transcribe(sf.read(p, dtype='float32')[0], language='ta', beam_size=1, condition_on_previous_text=False)[0])
rows, t = [], time.time()
for p, ref in pick: rows.append((norm(ref), norm(hear(p))))
t = (time.time() - t) / len(rows)
def rate(l): return ' | '.join(f'{100 * sum(dist(f(a), f(b)) for a, b in l) / sum(len(f(a)) for a, _ in l):.1f} %' for f in (str.split, list, lambda s: list(s.replace(' ', ''))))
plain = [r for r in rows if not any(c.isdigit() for c in r[0])]
out = '| Model | Sentences | Wrong words | Wrong letters | Letters, spaces ignored | Time |\n|---|---|---|---|---|---|\n' + ''.join(f'| {name}, {w} | {len(l)} | {rate(l)} | {t:.1f} s |\n' for w, l in (('first 60', rows[:60]), ('all', rows), ('without digits', plain)))
print(out); [print('REF', a, '\nGOT', b, '\n') for a, b in rows[:12]]; open(os.environ.get('GITHUB_STEP_SUMMARY', os.devnull), 'a').write(out)
