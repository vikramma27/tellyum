"""Who says what in the training sets. jobs.py <texts folder> <out.jsonl> <part/parts>
Voices: those that come with ZONOS3-Mini, and mixtures of two of them, which are nobody. Two voices are kept for the sealed set (KEPT).
Measured on practice sentences (voices.yml): in Tamil Savannah and Wyatt cannot be understood, Ananya+Arjun badly; Chaitanya and Rodrigo are the clearest. Many Tamil
clips will be thrown away by join.py, so every Tamil and mixed sentence for training is said twice, by different voices."""
import sys, json, random, zlib
texts, out, p = sys.argv[1:4]; part, parts = map(int, p.split('/'))
KEPT = ('Leonor', 'Wyatt')
OWN = ['Ananya', 'Arjun', 'Chaitanya', 'Sravya']; REST = ['Savannah', 'Rodrigo']
MIX = [f'{a}+{b}@{k}' for i, a in enumerate(OWN) for b in OWN[i + 1:] for k in (.35, .5, .65)]; mix = {'en': MIX + [f'{a}+{b}@0.3' for a in OWN for b in REST], 'ta': [v for v in MIX if not v.startswith('Ananya+Arjun')] + [f'{a}+Rodrigo@{k}' for a in OWN for k in (.3, .5)]}; own = {'en': OWN + REST, 'ta': OWN + ['Rodrigo']}
rows = []
for l in ('ta', 'en', 'mix'):
    for side in ('train', 'valid'):
        for i, x in enumerate(open(f'{texts}/{l}-{side}.jsonl', encoding='utf-8')):
            j = json.loads(x); r = random.Random(zlib.crc32(j['id'].encode())); k = 'en' if l == 'en' else 'ta'; used = set()
            for take in 'ab' if k == 'ta' and side == 'train' else 'a':
                while (v := r.choice(own[k]) if r.random() < .4 else r.choice(mix[k])) in used: pass
                used.add(v); rows.append({**j, 'id': j['id'] + take, 'voice': v, 'seed': r.randrange(1 << 20), 'part': side})
assert not any(k in j['voice'] for j in rows for k in KEPT)
with open(out, 'w', encoding='utf-8') as o: [o.write(json.dumps(j, ensure_ascii=False) + '\n') for j in rows[part::parts]]
print(len(rows), '->', len(rows[part::parts]))
