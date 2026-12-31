"""Who says what in the training sets. jobs.py <texts folder> <out.jsonl> <part/parts>
Voices: those that come with ZONOS3-Mini, and mixtures of two of them, which are nobody. Two voices are kept for the sealed set (KEPT)."""
import sys, json, random, zlib
texts, out, p = sys.argv[1:4]; part, parts = map(int, p.split('/'))
KEPT = ('Leonor', 'Wyatt')
OWN = ['Ananya', 'Arjun', 'Chaitanya', 'Sravya']; REST = ['Savannah', 'Rodrigo']
MIX = [f'{a}+{b}@{k}' for i, a in enumerate(OWN) for b in OWN[i + 1:] for k in (.35, .5, .65)] + [f'{a}+{b}@0.3' for a in OWN for b in REST]
rows = []
for l in ('ta', 'en', 'mix'):
    for side in ('train', 'valid'):
        for i, x in enumerate(open(f'{texts}/{l}-{side}.jsonl', encoding='utf-8')):
            j = json.loads(x); r = random.Random(zlib.crc32(j['id'].encode())); own = OWN + (REST if l == 'en' else [])
            j.update(voice=r.choice(own) if r.random() < .4 else r.choice(MIX), seed=r.randrange(1 << 20), part=side); rows.append(j)
assert not any(k in j['voice'] for j in rows for k in KEPT)
with open(out, 'w', encoding='utf-8') as o: [o.write(json.dumps(j, ensure_ascii=False) + '\n') for j in rows[part::parts]]
print(len(rows), '->', len(rows[part::parts]))
