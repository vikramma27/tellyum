"""Teaches TinyASR food talk, with the guide of its makers (train/README.md there), on one card of 16 GB. May be stopped at any moment: the
same command goes on from the last good checkpoint.
  python finetune.py ta --data data --work work            Tamil pack (Zapformer)
  python finetune.py en --data data --work work            en-ru-uk pack (Zipformer + TDT, the older recipe)
--data: the folder of the training sets (food-<l>-train.jsonl, people-<l>-train.jsonl, food-<l>-valid.jsonl, people-<l>-valid.jsonl).
--smoke: a few steps on the processor, only to see that everything fits together. Its model is worth nothing.
Needs: Python 3.12, PyTorch with torchaudio and k2 of the same version (setup.sh), git, 40 GB of disk."""
import argparse, glob, gzip, hashlib, json, os, re, shutil, subprocess as sp, sys, time
TINY, ICEFALL = '0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239', 'b7d623af542d6100cbe0e982bf69ca36dbc5fe83'
PACKS = {'ta': dict(pack='ta-te-kn-ml', langs='ta,te,kn,ml', recipe='zapformer_c6', sha='659c8db80998e4ba836fe290c72e25909d071d16c87775059fc07ad1c1b4c277', long=600),
         'en': dict(pack='en-ru-uk', langs='en,ru,uk', recipe='zipformer_tdt', sha='e5c47d158af0c31fe0dde7471876b967f6b0cadb99964caa9e2e3108dc72f461', long=300)}
p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); p.add_argument('lang', choices=PACKS); p.add_argument('--data', required=True); p.add_argument('--work', required=True)
p.add_argument('--steps', type=int, default=5000); p.add_argument('--cooldown', type=int, default=1500); p.add_argument('--qat-steps', type=int, default=1500); p.add_argument('--save-every', type=int, default=250)
p.add_argument('--max-duration', type=int, help='seconds of sound in a batch; halved by itself when the card is full'); p.add_argument('--lr-scale', type=float, default=.3); p.add_argument('--people', type=float, default=.5, help="share of real people's speech")
p.add_argument('--smoke', action='store_true'); a = p.parse_args(); P = PACKS[a.lang]; START = 1000
W = os.path.abspath(a.work); os.makedirs(W, exist_ok=True); D = os.path.abspath(a.data)
if a.smoke: a.steps, a.cooldown, a.qat_steps, a.save_every, a.max_duration = 6, 4, 4, 2, 12
import torch
card = torch.cuda.is_available()
if not card and not a.smoke: sys.exit('No NVIDIA card here. Training on the processor would take weeks; --smoke only checks the parts.')
def run(c, **k): print('+', ' '.join(map(str, c)), flush=True); sp.run(list(map(str, c)), check=True, **k)

# 1. The guide, the weights and icefall, each at a fixed revision.
G, I = f'{W}/tinyasr', f'{W}/icefall'; C = f'{G}/checkpoints/float32/{P["pack"]}'
if not os.path.exists(f'{W}/fetched'):
    from huggingface_hub import snapshot_download
    snapshot_download('TelegramMessenger/TinyASR', revision=TINY, local_dir=G, allow_patterns=['LICENSE', 'train/**', f'checkpoints/float32/{P["pack"]}/**'])
    assert 'Apache License' in open(f'{G}/LICENSE').read()
    if not os.path.exists(I): run(['git', 'init', '-q', I]); run(['git', '-C', I, 'fetch', '-q', '--depth', '1', 'https://github.com/k2-fsa/icefall', ICEFALL]); run(['git', '-C', I, 'checkout', '-q', 'FETCH_HEAD'])
    h = hashlib.sha256()
    with open(f'{C}/model.safetensors', 'rb') as f:
        while b := f.read(1 << 24): h.update(b)
    assert h.hexdigest() == P['sha'], 'The weights are not the ones expected'
    open(f'{W}/fetched', 'w').close()

# 2. The sets as the guide wants them. Tamil and mixed talk are both "ta": one tongue, one script.
M = f'{W}/cuts'
if not os.path.exists(f'{M}/mix.json'):
    shutil.rmtree(M, ignore_errors=True); os.makedirs(M); mix = {}; kinds = {'ta': [('food-ta', .3), ('food-mix', .2), ('people-ta', None)], 'en': [('food-en', .5), ('people-en', None)]}[a.lang]; valid = []
    for name, share in kinds:
        for part in ('train', 'valid'):
            src = f'{D}/{name}-{part}.jsonl'
            if not os.path.exists(src): print('not there:', src); continue
            run([sys.executable, f'{G}/train/prepare_cuts.py', '--input', src, '--lang', a.lang, '--out-cuts', f'{M}/{name}-{part}.jsonl.gz', '--max-duration', 20])
            if part == 'train': mix[f'{M}/{name}-train.jsonl.gz'] = a.people if share is None else share * (1 - a.people) / .5
            else: valid.append(f'{M}/{name}-valid.jsonl.gz')
    with gzip.open(f'{M}/valid.jsonl.gz', 'wt', encoding='utf-8') as o: [o.write(gzip.open(v, 'rt', encoding='utf-8').read()) for v in valid]
    assert mix and valid, 'No training sets found'; json.dump(mix, open(f'{M}/mix.json', 'w'), indent=1)

# 3. Settings of this card: bf16 only where the card can do it by itself (a T4 cannot).
bf16 = card and torch.cuda.is_bf16_supported(including_emulation=False); recipe = json.load(open(f'{G}/train/recipes/{P["recipe"]}.json'))
recipe['args'].update({'use-bf16': int(bf16), 'use-fp16': int(card and not bf16), 'keep-last-k': 8, 'average-period': min(100, a.save_every), 'num-workers': 2 if a.smoke else 4})
# The fast loss exists only for NVIDIA cards; the smoke run takes the slow one in plain PyTorch that is meant to be equal.
if not card: recipe['args'].pop('tdt-prune-range', None); recipe['args']['num-buckets'] = 2
json.dump(recipe, open(f'{G}/train/recipes/here.json', 'w'), indent=1)
base = {**os.environ, 'V9_SPEED': '0.9,1.1:0.5', 'ICEFALL_ROOT': I}
def good(d):
    """The newest checkpoint that can be read; a broken one (stopped while writing) is put aside."""
    for f in sorted(glob.glob(f'{d}/checkpoint-*.pt'), key=lambda f: -int(re.search(r'-(\d+)\.pt', f)[1])):
        try: torch.load(f, map_location='cpu', weights_only=False, mmap=True)['model']; return int(re.search(r'-(\d+)\.pt', f)[1])
        except Exception as e: print('broken:', f, repr(e)[:100]); os.replace(f, f + '.broken')
def teach(d, init, start, end, cool, extra=(), scale=a.lr_scale, env={}):
    size_file = f'{W}/max-duration'; size = int(open(size_file).read()) if os.path.exists(size_file) else a.max_duration or P['long']; tries = 0
    while (at := good(d)) != end:
        if at is None or not os.path.exists(f'{d}/launch.json'):
            shutil.rmtree(d, ignore_errors=True)
            c = [sys.executable, f'{G}/train/run.py', '--icefall-root', I, '--config', f'{G}/train/recipes/here.json', '--exp-dir', d, '--init', init, '--tok-dir', f'{C}/tokenizer', '--mix', f'{M}/mix.json', '--dev', f'{M}/valid.jsonl.gz', '--langs', P['langs'], '--start-step', start, '--end-step', end, '--cooldown', cool, '--lr-scale', scale, '--save-every', a.save_every, '--max-duration', size, *extra]; e = {**base, **env}; here = None
        else:
            # run.py always starts afresh, but the trainer itself keeps its optimizer in every checkpoint. The sets begin in another order.
            j = json.load(open(f'{d}/launch.json')); c = j['command']; put = {'--start-batch': at, '--max-duration': size, '--seed': 42 + at}
            for k, v in put.items():
                if k in c: c[c.index(k) + 1] = str(v)
                else: c += [k, str(v)]
            S = f'{G}/train/support'; e = {**base, **env, **j['environment'], 'TRAINING_ROOT': S, 'PYTHONPATH': os.pathsep.join([I, S, S + '/tdt']), 'LHOTSE_DUR_TOL': '30.0', 'OMP_NUM_THREADS': '1'}; here = f'{G}/train'; print(f'going on from step {at}', flush=True)
        c = list(map(str, c)); print('+', ' '.join(c), flush=True); r = sp.run(c, env=e, cwd=here, stderr=sp.PIPE if card else None, text=True)
        if r.returncode:
            if r.stderr: sys.stderr.write(r.stderr[-6000:])
            tries += 1
            if card and 'out of memory' in (r.stderr or '') and size > 100: size = size // 2; open(size_file, 'w').write(str(size)); print('The card was full: batches of', size, 's from now on'); continue
            if tries >= 3 or not card: sys.exit('Training stopped with an error; see above. The same command goes on from the last checkpoint.')
    return d
F, Q = f'{W}/float', f'{W}/qat'; end = START + a.steps
teach(F, f'{C}/model.safetensors', START, end, a.cooldown)

# 4. The last few checkpoints averaged, then a while with rounded weights, as they will be on the phone.
tail = [s for s in sorted(int(re.search(r'-(\d+)\.pt', f)[1]) for f in glob.glob(f'{F}/checkpoint-*.pt')) if s > end - a.cooldown][-4:]; soup = f'{W}/average.pt'
if not os.path.exists(soup): run([sys.executable, f'{G}/train/checkpoint.py', *(f'{F}/checkpoint-{s}.pt' for s in tail), '--output', soup, '--step', end])
teach(Q, soup, end, end + a.qat_steps, a.qat_steps, ['--qat'], .105, {'V5_FREEZE_DEC_JOIN': '1'})

# 5. The file for the phone: plain (only to compare) and with the rounded training.
os.makedirs(f'{W}/out', exist_ok=True)
def export(src, name):
    out = f'{W}/out/{name}.tzf'; e = {**os.environ, 'V5_LANGS': P['langs'], 'MODEL_LANGS': P['langs'], 'V5_TOK_SIZE': '1024', 'V5_OWN_PIECES': P['langs'], 'PYTHONPATH': f'{G}/train/support'}
    if a.lang == 'ta': run([sys.executable, f'{G}/train/export_tzf_zapformer.py', src, f'{C}/tokenizer', out, '--int4', 1, '--int8', 0], env=e)
    else:
        # The little head that knows when somebody has finished is not trained again.
        from safetensors.torch import load_file
        torch.save(load_file(f'{C}/eou_head.dequantized.safetensors'), f'{W}/head.pt'); run([sys.executable, f'{G}/train/support/export_tzf2.py', src, f'{C}/tokenizer', out, 'all=4g64,join=8,dec=8,embed=8'], env={**e, 'HEAD': f'{W}/head.pt'})
    print(out, os.path.getsize(out), hashlib.sha256(open(out, 'rb').read()).hexdigest())
export(f'{C}/model.safetensors', f'{a.lang}-untouched'); export(f'{Q}/checkpoint-{end + a.qat_steps}.pt', f'{a.lang}-food')
print('Done. Judge it with .github/workflows/hearing.yml before believing in it.')
