"""What is said in the training data, and proof that no test sentence is among it. texts.py <out folder> [sentences a language]
Leaves <l>-train.jsonl and <l>-valid.jsonl {"id","write","say","l"}, talk-<l>.txt (what food talk is made of, for the search) and overlap.txt.
A sentence is thrown away when it is a test sentence, holds one of four or more words, or shares any five words in a row with one."""
import sys, os, re, json, random, unicodedata, collections
out, N = sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 4000; here = os.path.dirname(os.path.abspath(__file__)); os.makedirs(out, exist_ok=True); rng = random.Random(27)
lines = lambda p: [l.rstrip('\r\n') for l in open(p, encoding='utf-8') if l.strip()]
norm = lambda s: tuple(re.sub(r'\s+', ' ', ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC', s).lower())).split())
RUN = 5; report = []
tests = {}
for name, p in (('practice', 'hearing/practice.json'), ('sealed', 'hearing/sealed.json'), ('sealed2', 'hearing/sealed2.json')):
    p = f'{here}/../{p}'
    if os.path.exists(p): tests[name] = {norm(s) for o in json.load(open(p, encoding='utf-8')) for s in (o['s'], o.get('say', o['s']))}
known = set().union(*tests.values()); short = {t for t in known if len(t) >= 4}; runs = {t[i:i + RUN] for t in known for i in range(len(t) - RUN + 1)}
def near(s):
    t = norm(s)
    if t in known: return 'the same'
    if any(t[i:i + RUN] in runs for i in range(len(t) - RUN + 1)): return 'five words in a row'
    return 'inside' if any(t[i:i + n] in short for n in range(4, min(len(t), 21) + 1) for i in range(len(t) - n + 1)) else ''
# The test sets against each other.
for a in tests:
    for b in tests:
        if a < b: r = {t[i:i + RUN] for t in tests[b] for i in range(len(t) - RUN + 1)}; report.append(f'{a} and {b}: {len(tests[a] & tests[b])} the same, {sum(any(t[i:i + RUN] in r for i in range(len(t) - RUN + 1)) for t in tests[a])} of {len(tests[a])} share five words in a row')
def pair(l): x = l.split('\t'); return (x[0], x[1] if len(x) > 1 else x[0])
for l in ('ta', 'en', 'mix'):
    d = f'{here}/text/{l}'; tsv = 'tsv' if l == 'mix' else 'txt'
    whole = [pair(x) for x in lines(f'{d}-sentences.{tsv}')]; frames = [pair(x) for x in lines(f'{d}-frames.{tsv}')]; foods = collections.defaultdict(list)
    for x in lines(f'{d}-phrases.tsv'): i, w = x.split('\t', 1); foods[i].append(pair(w))
    if l == 'ta': whole += [(x if x[-1] in '.?!' else x + '.',) * 2 for x in lines(f'{here}/../../core/src/main/resources/talk-ta.txt')]
    gone = collections.Counter(); kept = []; seen = set()
    for w, s in whole:
        n = near(w) or near(s)
        if n: gone['written: ' + n] += 1
        elif norm(w) not in seen: seen.add(norm(w)); kept.append((w, s))
    rng.shuffle(kept); rng.shuffle(frames); k = max(20, len(kept) // 16); f = len(frames) // 10; sets = {'valid': (kept[:k], frames[:f], N // 16), 'train': (kept[k:], frames[f:], N)}
    ids = sorted(foods); turn = []
    def food():
        # Every food comes up equally often.
        if not turn: turn.extend(rng.sample(ids, len(ids)))
        return rng.choice(foods[turn.pop()])
    talk = [w for w, _ in kept]
    for part, (a, b, n) in sets.items():
        rows = [(w, s) for w, s in a]
        while len(rows) < n:
            if rng.random() < .06: x = [food() for _ in range(rng.choice((1, 1, 2, 3)))]; w, s = (', '.join(y[i] for y in x) + '.' for i in (0, 1))
            else:
                w, s = rng.choice(b)
                for _ in range(w.count('{}')): y = food(); w, s = w.replace('{}', y[0], 1), s.replace('{}', y[1], 1)
            if l == 'en': w = s = w[0].upper() + w[1:]
            t = norm(w); q = near(w) or near(s)
            if q: gone['made: ' + q] += 1; continue
            if t in seen or len(t) > 24: continue
            seen.add(t); rows.append((w, s))
        rng.shuffle(rows)
        with open(f'{out}/{l}-{part}.jsonl', 'w', encoding='utf-8') as o:
            for i, (w, s) in enumerate(rows): o.write(json.dumps({'id': f'{l}-{part}-{i:05}', 'write': w, 'say': s, 'l': l}, ensure_ascii=False) + '\n')
        assert not any(near(w) or near(s) for w, s in rows); report.append(f'{l} {part}: {len(rows)} sentences ({len(a)} written whole, the rest from {len(b)} frames and {sum(map(len, foods.values()))} phrases of {len(foods)} foods), {sum(len(norm(w)) for w, _ in rows)} words, 0 near a test sentence')
        if part == 'train': talk += [w for w, _ in rows[:0]] + [w.replace('{}', ' ') for w, _ in b]
    talk += [w for v in foods.values() for w, _ in v]; open(f'{out}/talk-{l}.txt', 'w', encoding='utf-8').write('\n'.join(' '.join(re.sub(r'[.,?!]+', ' ', t).split()) for t in talk) + '\n'); report.append(f'{l} thrown away: {dict(gone)}')
open(f'{out}/overlap.txt', 'w', encoding='utf-8').write('\n'.join(report) + '\n'); print('\n'.join(report))
