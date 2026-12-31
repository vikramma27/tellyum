"""How well each made clip can be understood by other ears. sift.py <jobs.jsonl> <wav folder> -> heard.tsv: id, voice, share of wrong letters, what was heard"""
import sys, os, json, soundfile as sf
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); from ears import *
E = {}; n = bad = 0
with open('heard.tsv', 'w', encoding='utf-8') as out:
    for j in map(json.loads, open(sys.argv[1], encoding='utf-8')):
        f = f"{sys.argv[2]}/{j['id']}.wav"; k = 'en' if j['l'] == 'en' else 'ta'
        if not os.path.exists(f): continue
        if k not in E: E[k] = English() if k == 'en' else Tamil()
        got = E[k].hear(sf.read(f, dtype='float32')[0]); c = wrong(j['write'], got, k); n += 1; bad += c > .22; print(j['id'], j['voice'], f'{c:.3f}', got.replace('\t', ' ').replace('\n', ' '), sep='\t', file=out)
print(f'{n} heard, {bad} wrong in more than 22 % of the letters')
