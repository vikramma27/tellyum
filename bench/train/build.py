"""Builds the training sets on a machine without a graphics card (Kaggle), in pieces, so that it can be stopped at any moment.
  build.py make <ta|en> --out <folder kept> --temp <folder> [--minutes 690] [--share 0/1] [--limit 0]    makes what is missing; the same command goes on
  build.py open <out> <folder of packs> [more folders]                                                   checks and unpacks for finetune.py
A piece is <name>.tar (flac, mono, 16 kHz) and <name>.jsonl. Pieces of an earlier session are looked for below /kaggle/input. --share 1/3 is the second of three
notebooks at the same time. --limit: a small sample to prove it. No sentence and no voice of a sealed set is ever made here."""
import argparse, collections, glob, hashlib, json, os, re, shutil, subprocess as sp, sys, tarfile, threading, time, zlib
import numpy as np, soundfile as sf
from concurrent.futures import ProcessPoolExecutor as Pool
from scipy.signal import fftconvolve, resample_poly
here = os.path.dirname(os.path.abspath(__file__)); BAD, SIZE, MILE = .22, 400, 13; began = time.time(); H = 'https://huggingface.co'
CREDIT = {'zonos': ('Food talk, written for Tellyum, spoken by synthetic voices of ZONOS3-Mini, Zyphra', 'Apache-2.0', 'huggingface.co/Zyphra/ZONOS3-Mini-hf at e39d30d'), 'fleurs-ta': ('FLEURS, Tamil, Google (Conneau et al. 2022)', 'CC BY 4.0', 'huggingface.co/datasets/google/fleurs at 70bb2e8, train and dev only'), 'fleurs-en': ('FLEURS, English (US), Google (Conneau et al. 2022)', 'CC BY 4.0', 'the same'),
          'mile': ('IISc-MILE Tamil ASR Corpus, Madhavaraj A., Bharathi Pilar, Ramakrishnan A. G., Indian Institute of Science, Bangalore', 'CC BY 2.0', 'openslr.org/127, read from huggingface.co/datasets/deepdml/iisc-mile-tamil-asr at 32f434a, train only'), 'globe': ('GLOBE V2, Wang, Song, Jha, from Mozilla Common Voice; speakers of India and South Asia only', 'CC0 1.0', 'huggingface.co/datasets/MushanW/GLOBE_V2 at ff1d667')}
def say(*x): print(f'{(time.time() - began) / 60:6.1f} min', *x, flush=True)
def run(c, **k): sp.run(list(map(str, c)), check=True, **k)
def sha(f):
    h = hashlib.sha256()
    with open(f, 'rb') as o:
        while b := o.read(1 << 24): h.update(b)
    return h.hexdigest()
def texts(d):
    """The rules of texts.py about test sentences: near() and norm()."""
    old = sys.argv; sys.argv = ['texts.py', d]; T = {}; exec(open(here + '/texts.py', encoding='utf-8').read().split('\ndef pair')[0].replace('os.path.abspath(__file__)', repr(here + '/texts.py')), T); sys.argv = old; assert set(T['tests']) == {'practice', 'sealed', 'sealed2'}; return T['near'], T['norm']

# --- How a phone might have heard it
def noises(folder):
    # The last fifth of every recording of a place is kept for the sealed set.
    x = {}
    for f in sorted(glob.glob(folder + '/*/ch01.wav')): w = sf.read(f, dtype='float32')[0]; x[os.path.basename(os.path.dirname(f))] = w[:len(w) * 4 // 5]
    return x
def room(r):
    """The echo of a room: what arrives straight, a few early walls, then a tail that dies away."""
    n = int(16000 * r.uniform(.15, .6)); h = r.standard_normal(n) * np.exp(-6.9 * np.arange(n) / n) * r.uniform(.02, .12)
    for _ in range(6): h[int(r.uniform(16, min(n, 900)))] += r.uniform(-.4, .4)
    h[0] = 1; return h.astype(np.float32)
def world(w, name, places):
    """The name decides, so that a second run makes the same."""
    r = np.random.default_rng(zlib.crc32(name.encode())); w = np.concatenate([np.zeros(int(r.uniform(.05, .6) * 16000), np.float32), w, np.zeros(int(r.uniform(.2, .8) * 16000), np.float32)]); how = []
    if r.random() < .4: w = fftconvolve(w, room(r))[:len(w)].astype(np.float32); how.append('room')
    if r.random() < .15: w = resample_poly(resample_poly(w, 1, 2), 2, 1)[:len(w)].astype(np.float32); how.append('phone')
    if r.random() > .35:
        p = r.choice(sorted(places)); n = places[p]; a = int(r.integers(0, len(n) - len(w))); n = n[a:a + len(w)]; loud = np.sqrt((w[np.abs(w) > .01] ** 2).mean()) if (np.abs(w) > .01).any() else .1; w = w + n * loud / max(1e-6, np.sqrt((n ** 2).mean())) * 10 ** (-r.uniform(5, 25) / 20); how.append(str(p))
    else: w = w + r.standard_normal(len(w)).astype(np.float32) * 2e-4
    return (w * 10 ** (-r.uniform(1, 14) / 20) / max(1e-3, np.abs(w).max())).astype(np.float32), '+'.join(how) or 'clean'
places = None
def dress(a):
    global places
    src, dst, j, folder = a
    if places is None: places = noises(folder)
    w, how = world(sf.read(src, dtype='float32')[0], j['id'] + j['voice'], places); sf.write(dst, w, 16000, 'PCM_16'); return {'id': j['id'], 'text': j['write'], 'l': j['l'], 'part': j['part'], 'source': 'zonos', 'voice': j['voice'], 'how': how, 's': round(len(w) / 16000, 2)}

PLACES = ('DKITCHEN', 'DLIVING', 'NFIELD', 'PCAFETER', 'PRESTO', 'TMETRO'); got = lambda: [p for p in PLACES if os.path.exists(f'noise/{p}/ch01.wav')]
def fetch_noises():
    """Beside the other work: Zenodo refuses many requests (429), so it is asked in turn for whatever is missing, twice a minute."""
    no = 0
    while len(got()) < len(PLACES) and no < 1200:
        for p in PLACES:
            if p in got(): continue
            z = f'noise-{p}.zip'
            if not sp.run(['curl', '-fsSL', '-o', z, f'https://zenodo.org/records/1227121/files/{p}_16k.zip?download=1'], stderr=sp.DEVNULL).returncode and not sp.run(['unzip', '-qo', z, '*/ch01.wav', '-d', 'noise-new']).returncode: os.makedirs('noise', exist_ok=True); os.replace(f'noise-new/{p}', f'noise/{p}'); say('noise:', p, f'after {no} refusals')
            else: no += 1; time.sleep(30)
            if os.path.exists(z): os.remove(z)

# --- Pieces
def pack(name, folder, rows, out):
    t = f'{out}/{name}.tar'
    with tarfile.open(t + '.part', 'w') as o:
        for j in rows: o.add(f"{folder}/{j['id']}.flac", f"{name}/{j['id']}.flac")
    os.replace(t + '.part', t); head = {'pack': name, 'sha256': sha(t), 'bytes': os.path.getsize(t)}
    # The list comes last: without it the piece does not count.
    with open(f'{out}/{name}.part', 'w', encoding='utf-8') as o: o.write(json.dumps(head) + '\n'); [o.write(json.dumps(j, ensure_ascii=False) + '\n') for j in rows]
    os.replace(f'{out}/{name}.part', f'{out}/{name}.jsonl'); say(f"{name}: {len(rows)} clips, {sum(j['s'] for j in rows) / 3600:.2f} h, {head['bytes'] / 1e6:.0f} MB, sha256 {head['sha256']}")
def make(a):
    out, temp = os.path.abspath(a.out), os.path.abspath(a.temp); os.makedirs(out, exist_ok=True); os.makedirs(temp, exist_ok=True); os.chdir(temp); mine, of = map(int, a.share.split('/')); end = began + 60 * a.minutes
    for f in glob.glob(out + '/*.part'): os.remove(f)
    for f in glob.glob('/kaggle/input/**/*.jsonl', recursive=True):
        n = os.path.basename(f)[:-6]
        if re.fullmatch(r'(food|people)-[a-z0-9-]+', n) and os.path.exists(f[:-6] + '.tar') and not os.path.exists(f'{out}/{n}.jsonl'): shutil.copy(f[:-6] + '.tar', out); shutil.copy(f, out); say('from an earlier session:', n)
    have = lambda n: os.path.exists(f'{out}/{n}.jsonl')
    say('free on the disk that is kept:', shutil.disk_usage(out).free // 10 ** 9, 'GB')
    threading.Thread(target=fetch_noises, daemon=True).start()
    # Real people, open to everybody. Only the first of several notebooks fetches them.
    people = [(f'people-fleurs-{a.lang}', f'fleurs-{a.lang}', '0/1')] + ([(f'people-mile-{i:02}', 'mile', f'{i}/{MILE}') for i in range(MILE)] if a.lang == 'ta' else [(f'people-globe-{i:02}', 'globe', f'{i}/10') for i in range(10)])
    if a.limit: people = people[-1:]
    for n, kind, p in people if mine == 0 else []:
        if have(n) or time.time() > end - 600: continue
        for t in range(3):
            shutil.rmtree('people', ignore_errors=True)
            if not sp.run([sys.executable, f'{here}/people.py', kind, p, 'people'], stdout=sp.DEVNULL).returncode: break
            say(n, 'could not be fetched, try', t + 1); time.sleep(60)
        else: continue
        rows = [json.loads(l) for l in open('people/rows.jsonl', encoding='utf-8')]; pack(n, 'people/flac', rows[:a.limit or None], out)
    shutil.rmtree('people', ignore_errors=True)
    # Food talk.
    run([sys.executable, f'{here}/texts.py', 'texts', 4000], stdout=sp.DEVNULL); shutil.copy('texts/overlap.txt', out); run([sys.executable, f'{here}/jobs.py', 'texts', 'all.jsonl', '0/1']); jobs = [j for j in map(json.loads, open('all.jsonl', encoding='utf-8')) if (j['l'] == 'en') == (a.lang == 'en')]
    # Mixed well, so that a part of it is already a fair set.
    jobs.sort(key=lambda j: zlib.crc32(j['id'].encode())); jobs = jobs[:a.limit or None]; packs = [(f'food-{a.lang}-{i // SIZE:03}', jobs[i:i + SIZE]) for i in range(0, len(jobs), SIZE)]; todo = [x for i, x in enumerate(packs) if i % of == mine and not have(x[0])]
    say(f'{len(packs)} pieces of food talk, {len(todo)} to make here')
    def food():
        from huggingface_hub import snapshot_download as get
        get('Zyphra/ZONOS3-Mini-hf', revision='e39d30df560125d9c434acd5cb0e83e4c2d64e0d', local_dir='zonos')
        def fetch(url, to, want=None):
            if not os.path.exists(to):
                for i in range(16):
                    if not sp.run(['curl', '-fsSL', '-o', to + '.part', url]).returncode: break
                    say('refused, waiting a minute:', url.split('/')[2]); time.sleep(60)
                else: sys.exit('Could not be fetched: ' + url + '. The same cell goes on later.')
                os.replace(to + '.part', to)
            assert want is None or sha(to) == want, to
        if a.lang == 'ta': os.makedirs('ears', exist_ok=True); R = f'{H}/OpenVoiceOS-Model-Exports/ai4bharat-indicconformer-ta-onnx/resolve/10e43940d12106763c3aebe1922b70d37fc0c6fd'; fetch(f'{R}/model.int8.onnx', 'ears/model.onnx', 'b96af48383b0bd4b31014cddf3810e253c89865776264562a88926bfec339b48'); fetch(f'{R}/vocab.txt', 'ears/vocab.txt')
        else: get('openai/whisper-small', revision='973afd24965f72e36ca33b3055d56a652f456b4d', local_dir='whisper', ignore_patterns=['*.msgpack', '*.h5', '*.bin'])
        long = 0
        for n, rows in todo:
            t = time.time()
            if t + 1.1 * long > end: say('no time for another piece'); break
            shutil.rmtree('raw', ignore_errors=True); shutil.rmtree('flac', ignore_errors=True); os.makedirs('flac'); open('jobs.jsonl', 'w', encoding='utf-8').write(''.join(json.dumps(j, ensure_ascii=False) + '\n' for j in rows))
            P = [sp.Popen([sys.executable, f'{here}/speak.py', 'zonos', 'jobs.jsonl', 'raw', f'{i}/{a.procs}'], stdout=open(f'speak-{i}.txt', 'w'), stderr=sp.STDOUT, env={**os.environ, 'THREADS': str(max(1, os.cpu_count() // a.procs))}) for i in range(a.procs)]
            if any([p.wait() for p in P]): print(''.join(open(f'speak-{i}.txt').read()[-1500:] for i in range(a.procs))); sys.exit('The voices failed; see above')
            spoken = time.time(); run([sys.executable, f'{here}/sift.py', 'jobs.jsonl', 'raw'], stdout=sp.DEVNULL); heard = {r[0]: float(r[2]) for r in (l.split('\t') for l in open('heard.tsv', encoding='utf-8'))}; keep = [j for j in rows if heard.get(j['id'], 1) <= BAD]
            for i in range(180):
                # All six places if at all possible; after an hour and a half four are enough.
                if len(got()) == len(PLACES) or i > 90 and len(got()) > 3: break
                if i % 10 == 0: say('waiting for the noises of Zenodo; there are', len(got()))
                time.sleep(60)
            else: sys.exit('Zenodo did not give the noises. The same cell goes on later.')
            with Pool(os.cpu_count()) as p: done = list(p.map(dress, [(f"raw/{j['id']}.wav", f"flac/{j['id']}.flac", j, 'noise') for j in keep], chunksize=20))
            for j in done: j['wrong'] = heard[j['id']]
            pack(n, 'flac', done, out); long = time.time() - t; left = len([x for x, _ in todo if not have(x)]); say(f'    {len(rows) - len(keep)} of {len(rows)} thrown away because other ears did not understand them; {spoken - t:.0f} s to speak, {long - (spoken - t):.0f} s for the rest; {left} pieces left, about {left * long / 3600:.1f} h')
    # A notebook that ends with an error may lose its output, so every fault is told and the finished pieces are kept.
    try:
        if todo: food()
    except (Exception, SystemExit) as e: say('STOPPED BY A FAULT:', type(e).__name__, str(e)[:500])
    miss = [n for n, _, _ in people if mine == 0 and not have(n)] + [n for i, (n, _) in enumerate(packs) if i % of == mine and not have(n)]
    index([out], out, ''); say('ALL PIECES OF THIS NOTEBOOK ARE THERE' if not miss else f'NOT FINISHED: {len(miss)} pieces are missing. Save this output, attach it to the next session and run the same cell.')
def index(folders, out, prefix):
    """The lists that finetune.py reads, and what is in them."""
    os.makedirs('texts', exist_ok=True); near, norm = texts('texts'); sets = collections.defaultdict(list); left = collections.Counter(); test = set(); sums = {}; made = collections.Counter()
    for l, d in (('ta', 'ta_in'), ('en', 'en_us')):
        # Looked at only to be sure that nobody trains on them.
        f = f'{out}/.fleurs-{l}'; run(['curl', '-fsSL', '--retry', 5, '-o', f, f'{H}/datasets/google/fleurs/resolve/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data/{d}/test.tsv']); test |= {norm(x.split('\t')[2]) for x in open(f, encoding='utf-8') if x.count('\t') > 2}; os.remove(f)
    for f in sorted({os.path.basename(f): f for d in folders for f in glob.glob(d + '/*.jsonl')}.values(), key=os.path.basename):
        n = os.path.basename(f)[:-6]
        if not os.path.exists(f[:-6] + '.tar'): continue
        L = [json.loads(l) for l in open(f, encoding='utf-8')]; sums[n] = L[0]
        for j in L[1:]:
            if near(j['text']): left['near a sentence of practice, sealed or sealed2'] += 1; continue
            if norm(j['text']) in test: left['a test sentence of FLEURS'] += 1; continue
            sets[('food-' if j['source'] == 'zonos' else 'people-') + j['l'], j['part']].append({**j, 'audio': f"{prefix}{n}/{j['id']}.flac"})
    assert all(re.sub(r'@.*', '', v) and not {'Leonor', 'Wyatt'} & set(re.split(r'[+@]', v)) for r in sets.values() for j in r if (v := j.get('voice', 'x'))), 'A voice of the sealed set'
    told = '# Training sets for TinyASR\n\nMono, 16 kHz, flac. Food talk was given pauses, rooms, noise and other loudness. Noise: DEMAND, Thiemann, Ito, Vincent, CC BY 4.0, zenodo.org/records/1227121 (the first four fifths of each recording).\n\n| Set | Part | Source | Clips | Hours | Licence |\n|---|---|---|---|---|---|\n'; S = {}
    for (name, part), rows in sorted(sets.items()):
        ids = [j['id'] for j in rows]; assert len(ids) == len(set(ids)), 'The same clip twice'; S[name, part] = {norm(j['text']) for j in rows}
        if prefix:
            with open(f'{out}/{name}-{part}.jsonl', 'w', encoding='utf-8') as o:
                for j in rows:
                    # In the Tamil pack a quotation mark at the end means "has finished speaking" (v5tok.py of the guide); the English pack has a head of its own for that.
                    t = j['text'].strip(); t = t if t[-1] in '.?!' else t.rstrip(',;:- ') + '.'; o.write(json.dumps({'id': j['id'], 'audio': j['audio'], 'text': t + ('' if j['l'] == 'en' else '"')}, ensure_ascii=False) + '\n')
        for s in sorted({j['source'] for j in rows}): x = [j for j in rows if j['source'] == s]; told += f"| {name} | {part} | {CREDIT[s][0]} | {len(x)} | {sum(j['s'] for j in x) / 3600:.2f} | {CREDIT[s][1]} |\n"
    used = {j['source'] for r in sets.values() for j in r}; told += '\nWhere from:\n' + ''.join(f'- {CREDIT[s][0]} ({CREDIT[s][1]}): {CREDIT[s][2]}\n' for s in sorted(used)) + '\nChecks:\n- 0 sentences the same as, inside of or sharing five words in a row with a sentence of practice, sealed or sealed2; 0 test sentences of FLEURS; no voice of the sealed set\n'
    for n in sorted({n for n, _ in S}): told += f"- {n}: {len(S.get((n, 'train'), set()))} different sentences in train, {len(S.get((n, 'valid'), set()))} in valid, {len(S.get((n, 'train'), set()) & S.get((n, 'valid'), set()))} in both\n"
    told += f'- left out at the end: {dict(left)}\n- food clips by voice: {dict(collections.Counter(j["voice"] for (n, _), r in sets.items() if n.startswith("food") for j in r).most_common())}\n'
    open(f'{out}/SOURCES.md', 'w', encoding='utf-8').write(told); open(f'{out}/SHA256SUMS', 'w').write(''.join(f"{h['sha256']}  {n}.tar\n" for n, h in sorted(sums.items()))); print('\n' + told); print(f"{len(sums)} pieces, {sum(h['bytes'] for h in sums.values()) / 1e9:.2f} GB, checksum of the checksums {sha(out + '/SHA256SUMS')}", flush=True); return sums
def unpack(out, folders):
    os.makedirs(out, exist_ok=True); folders = [os.path.dirname(f) for d in folders for f in glob.glob(d + '/**/SHA256SUMS', recursive=True)]; assert folders, 'No packs found'; seen = set(); os.chdir(out)
    for d in folders:
        for f in sorted(glob.glob(d + '/*.tar')):
            n = os.path.basename(f)[:-4]
            if n in seen or not os.path.exists(f'{d}/{n}.jsonl'): continue
            seen.add(n); want = json.loads(open(f'{d}/{n}.jsonl', encoding='utf-8').readline())['sha256']; assert sha(f) == want, ('broken', f)
            if os.path.exists(f'audio/{n}.ok'): continue
            with tarfile.open(f) as t: t.extractall('audio', filter='data')
            open(f'audio/{n}.ok', 'w').close()
    index(folders, out, 'audio/')
if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); q = p.add_subparsers(dest='what', required=True); m = q.add_parser('make'); m.add_argument('lang', choices=['ta', 'en']); m.add_argument('--out', required=True); m.add_argument('--temp', required=True); m.add_argument('--minutes', type=float, default=690); m.add_argument('--share', default='0/1'); m.add_argument('--limit', type=int, default=0); m.add_argument('--procs', type=int, default=1)
    m = q.add_parser('open'); m.add_argument('out'); m.add_argument('folders', nargs='+'); a = p.parse_args()
    make(a) if a.what == 'make' else unpack(os.path.abspath(a.out), list(map(os.path.abspath, a.folders)))
