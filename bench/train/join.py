"""Puts the training sets together. join.py <parts folder> <texts folder> <noise folder> <out folder>
parts/food-*/: wav + heard.tsv of speak.py and try.py; parts/people-*/: flac + rows.jsonl of people.py. Leaves <out>/<set>-<train|valid>.jsonl as the guide of
TinyASR wants them, audio/, SOURCES.md (counts, hours, licences) and overlap.txt."""
import sys, os, re, json, glob, collections, unicodedata, zlib, numpy as np, soundfile as sf
from scipy.signal import fftconvolve, resample_poly
from concurrent.futures import ProcessPoolExecutor as Pool
src, texts, noise, out = sys.argv[1:5]; here = os.path.dirname(os.path.abspath(__file__)); BAD = .22
CREDIT = {'zonos': ('synthetic voices of ZONOS3-Mini, Zyphra', 'Apache-2.0', 'huggingface.co/Zyphra/ZONOS3-Mini-hf at e39d30d'), 'fleurs-ta': ('FLEURS, Tamil, Google (Conneau et al. 2022)', 'CC BY 4.0', 'huggingface.co/datasets/google/fleurs at 70bb2e8, train and dev'), 'fleurs-en': ('FLEURS, English (US), Google (Conneau et al. 2022)', 'CC BY 4.0', 'the same'),
          'mile': ('IISc-MILE Tamil ASR Corpus, Madhavaraj A., Bharathi Pilar, Ramakrishnan A. G., Indian Institute of Science, Bangalore', 'CC BY 2.0', 'openslr.org/127, read from huggingface.co/datasets/deepdml/iisc-mile-tamil-asr at 32f434a, train only'), 'globe': ('GLOBE V2, Wang, Song, Jha, from Mozilla Common Voice; speakers of India and South Asia only', 'CC0 1.0', 'huggingface.co/datasets/MushanW/GLOBE_V2 at ff1d667')}
def noises(test=False):
    # The last fifth of every recording of a place is kept for the sealed set.
    x = {}
    for f in sorted(glob.glob(noise + '/*/ch01.wav')): w = sf.read(f, dtype='float32')[0]; k = len(w) * 4 // 5; x[os.path.basename(os.path.dirname(f))] = w[k:] if test else w[:k]
    return x
def room(r, size):
    """The echo of a room: what arrives straight, a few early walls, then a tail that dies away."""
    t60 = r.uniform(.15, .6) * size; n = int(16000 * t60); h = r.standard_normal(n) * np.exp(-6.9 * np.arange(n) / n) * r.uniform(.02, .12)
    for _ in range(6): h[int(r.uniform(16, min(n, 900)))] += r.uniform(-.4, .4)
    h[0] = 1; return h.astype(np.float32)
def world(w, name, places, snr=(5, 25), clean=.35):
    """How a phone might have heard it. The name decides, so that a second run makes the same."""
    r = np.random.default_rng(zlib.crc32(name.encode())); w = np.concatenate([np.zeros(int(r.uniform(.05, .6) * 16000), np.float32), w, np.zeros(int(r.uniform(.2, .8) * 16000), np.float32)]); how = []
    if r.random() < .4: w = fftconvolve(w, room(r, 1))[:len(w)].astype(np.float32); how.append('room')
    if r.random() < .15: w = resample_poly(resample_poly(w, 1, 2), 2, 1)[:len(w)].astype(np.float32); how.append('phone')
    if r.random() > clean:
        p = r.choice(sorted(places)); n = places[p]; a = int(r.integers(0, len(n) - len(w))); n = n[a:a + len(w)]; loud = np.sqrt((w[np.abs(w) > .01] ** 2).mean()) if (np.abs(w) > .01).any() else .1; w = w + n * loud / max(1e-6, np.sqrt((n ** 2).mean())) * 10 ** (-r.uniform(*snr) / 20); how.append(p)
    else: w = w + r.standard_normal(len(w)).astype(np.float32) * 2e-4
    return (w * 10 ** (-r.uniform(1, 14) / 20) / max(1e-3, np.abs(w).max())).astype(np.float32), '+'.join(how) or 'clean'
places = None
def food(a):
    global places
    if places is None: places = noises()
    f, j = a; w, _ = sf.read(f, dtype='float32'); w, how = world(w, j['id'] + j['voice'], places); o = f"audio/food/{j['id']}.flac"; sf.write(f'{out}/{o}', w, 16000, 'PCM_16'); return {**j, 'audio': o, 's': len(w) / 16000, 'how': how}
def main():
    os.makedirs(out + '/audio/food', exist_ok=True); os.makedirs(out + '/audio/people', exist_ok=True); sys.argv = ['texts.py', texts]; T = {}; exec(open(here + '/texts.py', encoding='utf-8').read().split('\ndef pair')[0].replace('os.path.abspath(__file__)', repr(here + '/texts.py')), T); near = T['near']; norm = T['norm']
    # Real people never read the test sentences either; the test sentences of FLEURS are looked at only for this.
    people_test = {norm(l.split('\t')[2]) for f in glob.glob(src + '/fleurs-test-*.tsv') for l in open(f, encoding='utf-8') if l.count('\t') > 2}
    sets = collections.defaultdict(list); left = collections.Counter(); todo = []
    for h in glob.glob(src + '/food-*/heard.tsv'):
        d = os.path.dirname(h); jobs = {j['id']: j for j in map(json.loads, open(d + '/jobs.jsonl', encoding='utf-8'))}
        for r in (l.rstrip('\n').split('\t') for l in open(h, encoding='utf-8')):
            if float(r[2]) > BAD: left[f"spoken wrongly, {jobs[r[0]]['l']}"] += 1
            else: todo.append((f'{d}/wav/{r[0]}.wav', jobs[r[0]]))
    with Pool(os.cpu_count()) as p:
        for j in p.map(food, todo, chunksize=50): sets[f"food-{j['l']}", j['part']].append({**j, 'text': j['write'], 'source': 'zonos'})
    for h in glob.glob(src + '/people-*/rows.jsonl'):
        for j in map(json.loads, open(h, encoding='utf-8')):
            t = norm(j['text'])
            if near(j['text']): left['people, near a food test sentence'] += 1; continue
            if t in people_test: left['people, a test sentence of FLEURS'] += 1; continue
            j['audio'] = f"audio/people/{j['id']}.flac"; os.replace(f"{os.path.dirname(h)}/flac/{j['id']}.flac", f"{out}/{j['audio']}"); sets[f"people-{j['l']}", j['part']].append(j)
    told = '# Training sets for TinyASR\n\nAudio is mono, 16 kHz. Food talk: written for Tellyum, spoken by synthetic voices, then given rooms, noise and pauses. Noise: DEMAND, Thiemann, Ito, Vincent, CC BY 4.0, zenodo.org/records/1227121 (the first four fifths of each recording).\n\n| Set | Part | Source | Clips | Hours | Licence |\n|---|---|---|---|---|---|\n'; report = []; tr = {}
    for (name, part), rows in sorted(sets.items()):
        rows.sort(key=lambda j: zlib.crc32(j['id'].encode()))
        with open(f'{out}/{name}-{part}.jsonl', 'w', encoding='utf-8') as o:
            for j in rows:
                # In the Tamil pack a quotation mark at the end means "has finished speaking" (v5tok.py of the guide); the English pack has a head of its own for that.
                t = j['text'].strip(); t = t if t[-1] in '.?!' else t.rstrip(',;:-') + '.'; o.write(json.dumps({'id': j['id'], 'audio': j['audio'], 'text': t + ('"' if name[-2:] != 'en' else '')}, ensure_ascii=False) + '\n')
        for s in sorted({j['source'] for j in rows}): x = [j for j in rows if j['source'] == s]; told += f"| {name} | {part} | {CREDIT[s][0]} | {len(x)} | {sum(j['s'] for j in x) / 3600:.2f} | {CREDIT[s][1]} |\n"
        tr[name, part] = {norm(j['text']) for j in rows}; report.append(f'{name} {part}: {len(rows)} clips, {len(tr[name, part])} different sentences, {sum(bool(near(j["text"])) for j in rows)} near a sentence of practice, sealed or sealed2, {len(tr[name, part] & people_test)} among the test sentences of FLEURS')
    for n in sorted({n for n, _ in tr}): report.append(f'{n}: {len(tr.get((n, "train"), set()) & tr.get((n, "valid"), set()))} sentences both in train and valid')
    voices = collections.Counter(j['voice'] for (n, p), r in sets.items() if n.startswith('food') for j in r); report += [f'voices of the food talk: {len(voices)}: ' + ', '.join(f'{v} {k}' for v, k in voices.most_common()), 'surroundings: ' + str(dict(collections.Counter(j['how'] for (n, p), r in sets.items() if n.startswith('food') for j in r).most_common(12))), f'left out: {dict(left)}']
    told += '\nWhere from:\n' + ''.join(f'- {a} ({b}): {c}\n' for a, b, c in CREDIT.values()) + '\n' + '\n'.join('- ' + r for r in report) + '\n'; open(out + '/SOURCES.md', 'w', encoding='utf-8').write(told); print(told)
    assert not any(near(j['text']) for r in sets.values() for j in r)
if __name__ == '__main__': main()
