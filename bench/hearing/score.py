"""Tables from what was heard. score.py <items-ta.json> <items-en.json> <heard folder> <meals.tsv>. Words are counted as in bench/spoken.py and bench/ears.py."""
import sys, os, re, json, glob, unicodedata, collections
items = {o['file']: o for f in sys.argv[1:3] for o in json.load(open(f, encoding='utf-8'))}; norm = lambda s: re.sub(r'\s+', ' ', ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC', s).lower())).strip()
def dist(a, b):
    q = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        o, q[0] = q[0], i
        for j, y in enumerate(b, 1): o, q[j] = q[j], min(q[j] + 1, q[j - 1] + 1, o + (x != y))
    return q[-1]
meals = {}; T = collections.defaultdict(lambda: [0] * 14); tell = []
for r in (l.rstrip('\n').split('\t') for l in open(sys.argv[4], encoding='utf-8')): meals[r[0], r[1]] = list(map(int, r[2:]))
for p in sorted(glob.glob(sys.argv[3] + '/*.tsv')):
    name = os.path.basename(p)[:-4]
    for r in (l.rstrip('\n').split('\t') for l in open(p, encoding='utf-8')):
        if name == 'tinylid': tell.append(r); continue
        o = items[r[0]]; a, b = norm(o['ref']), norm(r[2]); t = T[o['set'], o['l'], o['how'], name]; t[0] += dist(a.split(), b.split()); t[1] += len(a.split()); t[2] += dist(a, b); t[3] += len(a); t[4] += float(r[1]); t[5] += 1; t[13] += o['s']
        for i, v in enumerate(meals.get((name, r[0]), [])): t[6 + i] += v
out = ''; pc = lambda a, b: f'{100 * a / b:.1f} %' if b else '-'
for s in ('practice', 'sealed', 'sealed2', 'people'):
    out += f'\n### {s}\n| Language | Sound | Heard by | Wrong words | Wrong letters | Foods found | Extra foods | Amounts right | Foods all right | Meal fully right | ms a sentence | sentences | s of sound |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|\n'
    for (k, l, h, n), t in sorted(T.items(), key=lambda x: (x[0][1], x[0][2], x[1][0] / max(1, x[1][1]))):
        if k == s: out += f'| {l} | {h} | {n} | {pc(t[0], t[1])} | {pc(t[2], t[3])} | {pc(t[7], t[6])} | {t[8]} | {pc(t[10], t[9])} | {pc(t[11], t[5]) if s != "people" else "-"} | {pc(t[12], t[5]) if s != "people" else "-"} | {t[4] / t[5]:.0f} | {t[5]} | {t[13] / t[5]:.1f} |\n'
out += '\n### tinylid, Tamil or English\n| Set | Language | Sound | Sentences | Right | Right, first 1 s | 2 s | 3 s | Right, padded to 30 s | Right when sure (p > 0.9) | Sure | Nothing heard | ms |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|\n'; G = collections.defaultdict(list)
for r in tell: o = items[r[0]]; G[o['set'], o['l'], o['how']].append(('en' if o['l'] == 'en' else 'ta', r))
for k, v in sorted(G.items()):
    ok = lambda i: sum(r[i].split(' ')[0] == w for w, r in v); sure = [(w, r) for w, r in v if r[2] != '-' and float(r[2].split()[1]) > .9]
    out += f'| {" | ".join(k)} | {len(v)} | {pc(ok(2), len(v))} | {pc(ok(3), len(v))} | {pc(ok(4), len(v))} | {pc(ok(5), len(v))} | {pc(ok(6), len(v))} | {pc(sum(r[2].split()[0] == w for w, r in sure), len(sure))} | {len(sure)} | {sum(r[2] == "-" for _, r in v)} | {sum(float(r[1]) for _, r in v) / len(v):.0f} |\n'
print(out); open('hearing.md', 'w', encoding='utf-8').write(out)
if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8').write(out)
# Examples only from the practice sentences: nobody should tune towards the sealed ones.
for n in sorted(os.path.basename(p)[:-4] for p in glob.glob(sys.argv[3] + '/*.tsv')):
    if n == 'tinylid': continue
    L = [l.rstrip('\n').split('\t') for l in open(f'{sys.argv[3]}/{n}.tsv', encoding='utf-8')]; print('##', n); [print('   ', items[r[0]]['ref'], '=>', r[2]) for r in [r for r in L if r[0].startswith('practice') and '_clean_' in r[0]][:200:25]]
