"""Voices tried on practice sentences. try.py jobs <zonos|iitm> | try.py hear <jobs.jsonl> <wav folder>"""
import sys, os, json, time, collections, statistics as st
here = os.path.dirname(os.path.abspath(__file__))
if sys.argv[1] == 'jobs':
    said = json.load(open(here + '/../hearing/practice.json', encoding='utf-8')); R = ['Ananya', 'Arjun', 'Chaitanya', 'Sravya', 'Savannah', 'Wyatt', 'Leonor', 'Rodrigo']
    V = ['male', 'female'] if sys.argv[2] == 'iitm' else R + ['Ananya+Sravya@0.5', 'Arjun+Chaitanya@0.5', 'Ananya+Arjun@0.35', 'Sravya+Leonor@0.3', 'Chaitanya+Rodrigo@0.3']
    for l in ('ta', 'en'):
        s = [x['s'] for x in said if x['l'] == l and not any(c.isdigit() for c in x['s'])][:: 9][:12]
        for v in V:
            for i, x in enumerate(s): print(json.dumps({'id': f'{l}_{V.index(v):02}_{i:02}', 'say': x, 'write': x, 'voice': v, 'l': l, 'seed': i}, ensure_ascii=False))
else:
    import soundfile as sf; sys.path.insert(0, here); from ears import *
    E = {'ta': Tamil(), 'en': English()}; T = collections.defaultdict(list); out = open('heard.tsv', 'w', encoding='utf-8'); t0 = time.time(); n = 0
    for j in map(json.loads, open(sys.argv[2], encoding='utf-8')):
        f = f"{sys.argv[3]}/{j['id']}.wav"
        if not os.path.exists(f): continue
        w, _ = sf.read(f, dtype='float32'); got = E[j['l']].hear(w); c = wrong(j['write'], got, j['l']); T[j['l'], j['voice']].append((c, len(w) / 16000)); n += 1; print(j['id'], j['voice'], f'{c:.3f}', j['write'], got, sep='\t', file=out)
    print('| Language | Voice | Wrong letters, middle | mean | below 15 % | seconds a sentence |\n|---|---|---|---|---|---|')
    for (l, v), c in sorted(T.items()): x = [a for a, _ in c]; print(f'| {l} | {v} | {100 * st.median(x):.0f} % | {100 * st.mean(x):.0f} % | {sum(a < .15 for a in x)}/{len(x)} | {st.mean(b for _, b in c):.1f} |')
    print(f'\nHearing took {(time.time() - t0) / max(1, n):.2f} s a sentence')
