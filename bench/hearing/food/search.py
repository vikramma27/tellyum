"""Finds the best weights on the practice sentences, then hears the sealed ones with the few that won. search.py <ta|mix|en> <model> <ta|en words>
Two rounds on practice: how strongly food talk counts, then what a word is worth. Leaves practice/, sealed/, food.md."""
import sys, os, re, json, glob, subprocess as sp, collections, unicodedata
from concurrent.futures import ThreadPoolExecutor as Pool
l, model, k = sys.argv[1:4]; items = {o['file']: o for o in json.load(open('items.json', encoding='utf-8'))}
norm = lambda s: re.sub(r'\s+', ' ', ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC', s).lower())).strip()
def dist(a, b):
    q = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        o, q[0] = q[0], i
        for j, y in enumerate(b, 1): o, q[j] = q[j], min(q[j] + 1, q[j - 1] + 1, o + (x != y))
    return q[-1]
talk = {'app': 'talk-app', 'full': 'talk-full', 'tam': 'talk-tam', 'en': 'talk-en'}
def hear(part, folder, settings):
    """settings: name, beam, table or -, weights, words or -, push"""
    os.makedirs(f'{folder}/heard', exist_ok=True); names = open(part + '.txt').read().split(); by = collections.defaultdict(list)
    for s in settings: by[s[2]].append(s)
    def one(i):
        d = f'{folder}/part{i}'; os.makedirs(d, exist_ok=True); open(d + '/list', 'w').write('\n'.join(names[i::4])); open(d + '/settings', 'w').write('\n'.join('\t'.join(map(str, (s[0], s[1], '-' if s[2] == '-' else f'tables/{s[2]}.txt', *s[3:]))) for s in settings))
        sp.run(['./tiny', 'food', f'models/{model}.tzf', 'models/silero_vad.onnx', k, '1', d + '/list', d, d + '/settings'], check=True, stdout=open(d + '/said', 'w'))
    with Pool(4) as p: list(p.map(one, range(4)))
    for t, ss in by.items():
        r = f'{folder}/readings-{t if t != "-" else "plain"}'; os.makedirs(r, exist_ok=True)
        for s in ss: open(f'{r}/{s[0]}.tsv', 'w', encoding='utf-8').write(''.join(open(f'{folder}/part{i}/{s[0]}.tsv', encoding='utf-8').read() for i in range(4)))
        # Searches without food words are weighed afterwards, with the same knowledge.
        sp.run(['judge/bin/hearing', 'choose', k, f'texts/{talk[t if t != "-" else base]}.txt', r, f'{folder}/heard'], check=True)
    return score(folder)
def score(folder):
    sp.run(['judge/bin/hearing', 'meals', 'items.json', f'{folder}/heard', f'{folder}/meals.tsv'], check=True); m = collections.defaultdict(lambda: [0] * 9)
    for r in (x.rstrip('\n').split('\t') for x in open(f'{folder}/meals.tsv', encoding='utf-8')):
        t = m[r[0], items[r[1]]['how']]
        for i, v in enumerate((1, r[2], r[3], r[4], r[8])): t[i] += int(v)
    for p in glob.glob(f'{folder}/heard/*.tsv'):
        n = os.path.basename(p)[:-4]
        for r in (x.rstrip('\n').split('\t') for x in open(p, encoding='utf-8')): o = items[r[0]]; t = m[n, o['how']]; a = norm(o['ref']).split(); t[5] += dist(a, norm(r[2]).split()); t[6] += len(a); t[7] += float(r[1])
    return m
# What counts is the diary: meals fully right, then foods found, then words; clean and noisy sentences alike.
def worth(m, n): a, b = m[n, 'clean'], m[n, 'noise']; return (a[4] + b[4]) / (a[0] + b[0]) + (a[2] + b[2]) / (a[1] + b[1]) - .5 * (a[3] + b[3]) / (a[1] + b[1]) - .5 * (a[5] + b[5]) / (a[6] + b[6])
def table(m, only=None):
    t = '| Search | wrong words, clean | noise | foods found | noise | extra foods | noise | meal fully right | noise | search, ms |\n|---|---|---|---|---|---|---|---|---|---|\n'; p = lambda a, b: f'{100 * a / max(1, b):.1f} %'
    for n in sorted({n for n, _ in m}, key=lambda n: -worth(m, n)):
        if only is None or n in only: a, b = m[n, 'clean'], m[n, 'noise']; t += f'| {n} | {p(a[5], a[6])} | {p(b[5], b[6])} | {p(a[2], a[1])} | {p(b[2], b[1])} | {a[3]} | {b[3]} | {p(a[4], a[0])} | {p(b[4], b[0])} | {(a[7] + b[7]) / (a[0] + b[0]):.0f} |\n'
    return t
W = lambda s, e=3.0: f'{.5 * s}:{e * s}:{3 * s}:{.5 * s}'; bases = {'ta': ['app', 'tam'], 'mix': ['app', 'tam'], 'en': ['en']}[l]; base = bases[-1]; words = f'words/{k}-all.txt'
if os.environ.get('WINS'):
    # Another set, with what was chosen before: search.py ... with WINS=<wins.json> SET=<name>.
    o = json.load(open(os.environ['WINS'])); q = os.environ['SET']; z = hear(q, q, o['settings']); r = f"## {l}, {q}\n{json.dumps(o['wins'])}\n\n" + table(z, set(o['wins'].values()) | {'full-' + w for w in o['wins'].values()}); print(r); open('food.md', 'w', encoding='utf-8').write(r)
    if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8').write(r)
    sys.exit()
first = [(f'plain-b{b}', b, '-', W(1), '-', 0) for b in (4, 12)] + [('words-b4', 4, '-', W(1), words, 1.3), ('words-b12', 12, '-', W(1), words, 1.3)]
first += [(f'food-{t}-s{s}-e{e}', 12, t, W(s, e), '-', 0) for t in bases for s in (.25, .5, .75, 1.0, 1.5) for e in (3.0, 4.5)]
m = hear('practice', 'practice', first); best = max({n for n, _ in m if n.startswith('food-')}, key=lambda n: worth(m, n)); print(best); t, s, e = re.match(r'food-(\w+)-s([\d.]+)-e([\d.]+)\+', best).groups(); s, e = float(s), float(e)
second = [(f'food2-{t}-s{s}-e{x}-b{b}', b, t, W(s, x), '-', 0) for x in (e - .75, e, e + .75, e + 1.5) for b in (8, 24)] + [(f'both-{t}-s{s}-e{e}-p{p}', 12, t, W(s, e), words, p) for p in (.5, 1.0)]
m = hear('practice', 'practice', second); every = first + second
def top(f): return max({n for n, _ in m if f(n)}, key=lambda n: worth(m, n))
wins = {'plain': 'plain-b4+first', 'words': 'words-b4+first', 'sorted afterwards': top(lambda n: 'late' in n), 'food in the search': top(lambda n: n.startswith(('food', 'both')) and n.endswith('+first')), 'food in the search, then the sensible one': top(lambda n: n.startswith(('food', 'both')) and 'pick' in n)}
report = f'## {l}\nChosen on practice: {json.dumps(wins)}\n\n### practice, all\n{table(m)}'
use = [x for x in every if any(w.startswith(x[0] + '+') for w in wins.values())]
# The practice sentences are among Talk's examples in the app; for the sealed ones the whole list may be used.
use += [('full-' + x[0], x[1], 'full', *x[3:]) for x in use if x[2] == 'app']
z = hear('sealed', 'sealed', use); keep = set(wins.values()) | {'full-' + w for w in wins.values()}
report += f'\n### sealed, only what practice chose\n{table(z, keep)}'
print(report); open('food.md', 'w', encoding='utf-8').write(report); open('wins.json', 'w').write(json.dumps({'wins': wins, 'settings': use}))
if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8').write(report)
