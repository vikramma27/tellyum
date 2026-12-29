"""How often is the right dish first, among three, among five? Photographers never appear on both sides. judge.py"""
import json, glob, hashlib, numpy as np, onnxruntime as ort, os
from tokenizers import Tokenizer
D = json.load(open('eyes/dishes.json')); foods = json.load(open('core/src/main/resources/foods.json'))['foods']; names = {f['id']: f for f in foods}
meta, X = [], {}
for f in sorted(glob.glob('eyes_*.npz')):
    z = np.load(f); meta += [json.loads(m) for m in z['meta']]
    for k in ('p224', 'p384', 'crop'): X.setdefault(k, []).append(z[k])
X = {k: np.concatenate(v) for k, v in X.items()}; X['both'] = X['p224'] + X['crop']; X['both'] /= np.linalg.norm(X['both'], axis=1, keepdims=True)
fold = np.array([int(hashlib.md5(m[1].encode()).hexdigest(), 16) % 5 for m in meta]); print(len(meta), 'photos,', len({m[1] for m in meta}), 'photographers')
# Things nobody photographs as a meal: raw stores, spices, oils.
seen = [f['id'] for f in foods if not (f['cat'] in ('oil', 'grain') or f['id'].endswith('_raw') or f.get('state') == 'raw' and f['cat'] in ('meat', 'fish', 'legume') or f['cat'] == 'condiment' and 'chutney' not in f['id'] and f['id'] not in ('lemon_pickle', 'tomato_thokku'))]
WAYS = ['a photo of {}.', 'a photo of {}, a type of food.', '{} served on a plate.', 'homemade {}, indian food.']
def texts(m):
    t = Tokenizer.from_file(f'{m}.json'); t.enable_truncation(64); n = ort.InferenceSession(f'{m}_text.onnx', providers=['CPUExecutionProvider']); out = []
    for i in seen:
        f = names[i]; l = [f['en']] + [a for a in f['alias'] if a.isascii()][:3]; v = []
        for a in l:
            for w in WAYS: k = t.encode(w.format(a.lower())).ids[:64]; k += [0] * (64 - len(k)); e = n.run(['pooler_output'], {'input_ids': np.array([k], np.int64)})[0][0]; v.append((e / np.linalg.norm(e)) * (1 if a == f['en'] else .4))
        s = np.sum(v, 0); out.append(s / np.linalg.norm(s))
    return np.array(out, np.float32)
T = {'p224': texts('p224')}; T['crop'] = T['both'] = T['p224']; T['p384'] = texts('p384'); np.savez_compressed('texts.npz', ids=np.array(seen), **{k: T[k] for k in ('p224', 'p384')})
right = [set(D[m[0]]) for m in meta]; at = {s: i for i, s in enumerate(seen)}
def score(S, ids, idx, keep=None):
    r = [];
    for row, j in zip(S, idx):
        o = np.argsort(-row)[:5]; r.append(next((k for k, q in enumerate(o) if ids[q] in right[j]), 9))
    r = np.array(r); return [round(100 * float((r < k).mean()), 1) for k in (1, 3, 5)]
def heads(E, tr, y, C, lam):   # ridge regression on one-hot answers: closed form, nothing random
    A = E[tr]; Y = np.eye(C)[y[tr]] - 1 / C; w = np.bincount(y[tr], minlength=C)[y[tr]].astype(float) ** -.5; G = (A * w[:, None]).T @ A + lam * np.eye(A.shape[1]); return np.linalg.solve(G, (A * w[:, None]).T @ Y)
dishes = list(D); y = np.array([dishes.index(m[0]) for m in meta]); out = {}
print('| Picture model | Way | First | Among 3 | Among 5 |\n|---|---|---|---|---|'); best = None
for m in ('p224', 'both', 'p384'):
    Z = X[m] @ T[m].T; print(f'| {m} | names only, {len(seen)} foods |', ' | '.join(map(str, score(Z, seen, range(len(meta))))), '|')
    for lam in (.3, 1, 3):
        for mix in (0, .5, 1, 2):
            P = np.zeros((len(meta), len(seen)))
            for k in range(5):
                tr, te = np.where(fold != k)[0], np.where(fold == k)[0]; W = heads(X[m], tr, y, len(dishes), lam); L = X[m][te] @ W
                z = Z[te]; z = (z - z.mean(1, keepdims=True)) / z.std(1, keepdims=True); Q = mix * z * .1
                for d, dish in enumerate(dishes):
                    for i in D[dish]: Q[:, at[i]] = np.maximum(Q[:, at[i]], mix * z[:, at[i]] * .1 + L[:, d] * 1.0)
                P[te] = Q
            s = score(P, seen, range(len(meta)));
            if best is None or s[0] + s[1] > best[0]: best = (s[0] + s[1], m, lam, mix, P); print(f'| {m} | learned, unseen photographers, {lam}/{mix} |', ' | '.join(map(str, s)), '|')
_, m, lam, mix, P = best; srt = np.sort(P, 1); gap = srt[:, -1] - srt[:, -2]; top = P.argmax(1); ok = np.array([seen[t] in r for t, r in zip(top, right)])
print('\nWhen it may say "not sure" (surest photos first):\n| Share answered | Right |\n|---|---|')
o = np.argsort(-gap)
for q in (.2, .3, .4, .5, .6, .7, .8, .9, 1): n = int(len(o) * q); print(f'| {int(q*100)} % | {100*ok[o[:n]].mean():.1f} % |')
print('\n| Dish | Photos | First | Among 5 | Mostly taken for |\n|---|---|---|---|---|'); bad = []
for d in dishes:
    j = [i for i, x in enumerate(meta) if x[0] == d]
    if not j: print('|', d, '| 0 |'); continue
    s = score(P[j], seen, j); w = [seen[top[i]] for i in j if not ok[i]]; c = max(set(w), key=w.count) if w else ''; print(f'| {d} | {len(j)} | {s[0]} | {s[2]} | {c} |')
json.dump([{'dish': x[0], 'file': x[3], 'title': x[2], 'got': [seen[k] for k in np.argsort(-P[i])[:5]], 'ok': bool(ok[i]), 'gap': float(gap[i])} for i, x in enumerate(meta)], open('judged.json', 'w'))
