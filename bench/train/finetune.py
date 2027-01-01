"""Teaches TinyASR food talk, with the guide of its makers (train/README.md there). Written for Kaggle: two T4 cards of 16 GB, sessions that end.
The same command always goes on from the last good checkpoint.
  python finetune.py ta --data data --work /kaggle/temp/tellyum --keep /kaggle/working/tellyum-ta     Tamil pack (Zapformer)
  python finetune.py en ...                                                                            en-ru-uk pack (Zipformer + TDT, the older recipe)
--data     the folder of the training sets (food-<l>-train.jsonl, people-<l>-train.jsonl, food-<l>-valid.jsonl, people-<l>-valid.jsonl)
--keep     checkpoints and the finished files; when it is empty, an earlier one below /kaggle/input is copied first
--minutes  stop by itself after the last checkpoint that fits
--measure  only a few steps, in fp16 and in float32: do they agree, how fast, how much memory? Trains nothing worth keeping
--smoke    the same parts on a processor, for GitHub. Its model is worth nothing
Needs setup.sh first."""
import argparse, collections, glob, gzip, hashlib, json, os, re, shutil, signal, statistics, subprocess as sp, sys, threading, time
TINY, ICEFALL = '0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239', 'b7d623af542d6100cbe0e982bf69ca36dbc5fe83'
PACKS = {'ta': dict(pack='ta-te-kn-ml', langs='ta,te,kn,ml', recipe='zapformer_c6', sha='659c8db80998e4ba836fe290c72e25909d071d16c87775059fc07ad1c1b4c277', long=150),
         'en': dict(pack='en-ru-uk', langs='en,ru,uk', recipe='zipformer_tdt', sha='e5c47d158af0c31fe0dde7471876b967f6b0cadb99964caa9e2e3108dc72f461', long=150)}
p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); p.add_argument('lang', choices=PACKS); p.add_argument('--data', required=True); p.add_argument('--work', required=True); p.add_argument('--keep'); p.add_argument('--gpus', default='all'); p.add_argument('--precision', default='auto', choices=['auto', 'bf16', 'fp16', 'float32']); p.add_argument('--minutes', type=float, default=1e6); p.add_argument('--measure', action='store_true')
p.add_argument('--steps', type=int, default=4800, help='at most; it ends earlier when the held-out sentences get worse'); p.add_argument('--cooldown', type=int, default=800); p.add_argument('--qat-steps', type=int, default=800); p.add_argument('--save-every', type=int, default=200)
p.add_argument('--max-duration', type=int, help='seconds of sound on a card at once; halved by itself when the card is full'); p.add_argument('--step-seconds', type=int, default=600, help='seconds of sound for one step of learning, gathered from as many batches as it takes'); p.add_argument('--lr-scale', type=float, default=.3); p.add_argument('--people', type=float, default=.5, help="share of real people's speech")
p.add_argument('--blend', type=float, help='no first part: this share of an already taught model, the rest as shipped'); p.add_argument('--taught', help='its average.pt; else searched below /kaggle/input'); p.add_argument('--patience', type=int, default=3, help='so many checks in a row without a better one end the first part'); p.add_argument('--smoke', action='store_true'); a = p.parse_args(); P = PACKS[a.lang]; START = 1000; began = time.time()
W = os.path.abspath(a.work); os.makedirs(W, exist_ok=True); D = os.path.abspath(a.data); K = os.path.abspath(a.keep or f'{W}/keep')
if a.smoke: a.steps, a.cooldown, a.qat_steps, a.save_every, a.max_duration, a.step_seconds = 8, 4, 4, 2, 12, 24
import torch
card = torch.cuda.is_available(); gpus = ','.join(map(str, range(torch.cuda.device_count()))) if a.gpus == 'all' else a.gpus
if not card and not a.smoke: sys.exit('No NVIDIA card here. Training on the processor would take weeks; --smoke only checks the parts.')
def run(c, **k): print('+', ' '.join(map(str, c)), flush=True); sp.run(list(map(str, c)), check=True, **k)

def in_lots(x):
    """The trainer of the guide learns from one batch a step and knows no other way; a T4 holds only a sixth of the batch it was made for. So one step gathers the gradients of LOTS batches."""
    def put(a, b):
        nonlocal x
        assert len(re.findall(a, x)) == 1, a; x = re.sub(a, lambda m: m.expand(b), x)
    put(r'    for batch_idx, batch in enumerate\((.*)\):\n(?=        _t_data|        if params\.)', r'''    import contextlib
    _lots = max(1, int(os.environ.get("LOTS", "1")))
    def _in_lots(loader):
        lot = []
        for b in loader:
            lot.append(b)
            if len(lot) == _lots:
                yield lot
                lot = []
    for batch_idx, (batch, *_more) in enumerate(_in_lots(\1)):
''')
    put(r'(        try:\n)(            with torch_autocast\(enabled=params\.use_autocast, dtype=params\.dtype\):\n                loss, loss_info = compute_loss\(\n(?:.*\n){1,8}?                \)\n)(            # summary stats\n)', r'''\1            _told = None
            for _b in _more:
                with model.no_sync() if isinstance(model, DDP) else contextlib.nullcontext():
                    with torch_autocast(enabled=params.use_autocast, dtype=params.dtype):
                        _l, _i = compute_loss(params=params, model=model, sp=sp, batch=_b, is_training=True, spec_augment=spec_augment)
                    scaler.scale(_l).backward()
                _told = _i if _told is None else _told + _i
                del _l
\2            if _told is not None: loss_info = loss_info + _told
\3''')
    # The held-out sets are read at every checkpoint, each by itself.
    put(r'        if batch_idx % params\.valid_interval == 0 and not', r'        if (batch_idx == 0 or params.batch_idx_train % int(os.environ["CHECK_EVERY"]) == 0) and not')
    put(r'( +)logging\.info\(f"Epoch \{params\.cur_epoch\}, validation: \{valid_info\}"\)\n', r'''\1logging.info(f"Epoch {params.cur_epoch}, validation: {valid_info}")
\1for _n, _d in valid_dl.sets.items():
\1    model.eval(); _v = compute_validation_loss(params=params, model=model, sp=sp, valid_dl=_d, world_size=world_size)
\1    logging.info(f"held-out step={params.batch_idx_train} set={_n} {_v}")
\1model.train()
''')
    put(r'    valid_dl = librispeech\.valid_dataloaders\(valid_cuts\)\n', r'''    from lhotse import CutSet as _VS
    _sets = {k: librispeech.valid_dataloaders(_VS.from_file(f).to_eager()) for k, f in (x.split("=", 1) for x in os.environ["HELD_OUT"].split("|"))}
    # The first set stands where the trainer expects one; the others are read after it.
    valid_dl = _sets[next(iter(_sets))]; valid_dl.sets = _sets
''')
    put(r'            scaler\.step\(optimizer\)\n            scaler\.update\(\)\n            optimizer\.zero_grad\(\)\n', r'''            _old = scaler.get_scale(); scaler.step(optimizer)
            scaler.update()
            optimizer.zero_grad()
            if scaler.get_scale() < _old and rank == 0: logging.info(f"fp16 overflow at step {params.batch_idx_train}: scale {_old} -> {scaler.get_scale()}, this step is left out")
''')
    return x

# 1. The guide, the weights and icefall, each at a fixed revision.
G, I = f'{W}/tinyasr', f'{W}/icefall'; C = f'{G}/checkpoints/float32/{P["pack"]}'
if not os.path.exists(f'{W}/fetched'):
    from huggingface_hub import snapshot_download
    snapshot_download('TelegramMessenger/TinyASR', revision=TINY, local_dir=G, allow_patterns=['LICENSE', 'train/**', f'checkpoints/float32/{P["pack"]}/**'])
    assert 'Apache License' in open(f'{G}/LICENSE').read()
    if not os.path.exists(I): run(['git', 'init', '-q', I]); run(['git', '-C', I, 'fetch', '-q', '--depth', '1', 'https://github.com/k2-fsa/icefall', ICEFALL]); run(['git', '-C', I, 'checkout', '-q', 'FETCH_HEAD'])
    # Lhotse 2 cannot save where a mixture of sets stands, and the trainer never reads it for one: leave it out of the checkpoints.
    t = f'{I}/icefall/checkpoint.py'; x = open(t).read(); y = '"sampler": sampler.state_dict() if sampler is not None else None'; assert y in x; open(t, 'w').write(x.replace(y, '"sampler": None'))
    h = hashlib.sha256()
    with open(f'{C}/model.safetensors', 'rb') as f:
        while b := f.read(1 << 24): h.update(b)
    assert h.hexdigest() == P['sha'], 'The weights are not the ones expected'
    for t in glob.glob(f'{G}/train/z*/train.py'): x = open(t).read(); x = in_lots(x); open(t, 'w').write(x if re.search(r'^import os$', x, re.M) else x.replace('\nimport argparse\n', '\nimport argparse\nimport os\n', 1))  # the older trainer forgets to import os
    t = f'{G}/train/support/export_tzf.py'; x = open(t).read(); open(t, 'w').write(x.replace('\nimport struct\n', '\nimport os\nimport struct\n', 1))  # forgotten there too
    # The exporter of the guide asks model_io.py for a function that is not in it: weights by name, without the wrapping of the rounded training.
    open(f'{G}/train/model_io.py', 'a').write('''

def load_model_state(path):
    import torch
    if str(path).endswith('.safetensors'):
        from safetensors.torch import load_file
        return load_file(str(path))
    c = torch.load(path, map_location='cpu', weights_only=False); out = {}
    for k, v in c.get('model', c).items():
        k = k.removeprefix('module.')
        if '.parametrizations.' in k:
            if not k.endswith('.parametrizations.weight.original'): continue
            k = k.replace('.parametrizations.weight.original', '.weight')
        out[k] = v
    return out
''')
    open(f'{W}/fetched', 'w').close()

# 2. The sets as the guide wants them. Tamil and mixed talk are both "ta": one tongue, one script.
M = f'{W}/cuts'
if not os.path.exists(f'{M}/mix.json'):
    shutil.rmtree(M, ignore_errors=True); os.makedirs(M); mix = {}; kinds = {'ta': [('food-ta', .3), ('food-mix', .2), ('people-ta', None)], 'en': [('food-en', .5), ('people-en', None)]}[a.lang]; valid = []
    for name, share in kinds:
        for part in ('train', 'valid'):
            src = f'{D}/{name}-{part}.jsonl'
            if not os.path.exists(src): print('not there:', src); continue
            run([sys.executable, f'{G}/train/prepare_cuts.py', '--input', src, '--lang', a.lang, '--out-cuts', f'{M}/{name}-{part}.jsonl.gz', '--max-duration', 30])
            if part == 'train': mix[f'{M}/{name}-train.jsonl.gz'] = a.people if share is None else share * (1 - a.people) / .5
            else: valid.append(f'{M}/{name}-valid.jsonl.gz')
    with gzip.open(f'{M}/valid.jsonl.gz', 'wt', encoding='utf-8') as o: [o.write(gzip.open(v, 'rt', encoding='utf-8').read()) for v in valid]
    assert mix and valid, 'No training sets found'; json.dump(mix, open(f'{M}/mix.json', 'w'), indent=1)

# 3. Settings of this card: bf16 only where the card can do it by itself (a T4 cannot).
def settings(kind, ref=600):
    recipe = json.load(open(f'{G}/train/recipes/{P["recipe"]}.json')); f = f'{G}/train/recipes/here-{kind}.json'
    recipe['args'].update({'use-bf16': int(kind == 'bf16'), 'use-fp16': int(kind == 'fp16'), 'keep-last-k': a.patience + 3, 'average-period': min(100, a.save_every), 'num-workers': 2, 'ref-duration': ref})
    # The fast loss exists only for NVIDIA cards; the smoke run takes the slow one in plain PyTorch that is meant to be equal.
    if not card: recipe['args'].pop('tdt-prune-range', None); recipe['args']['num-buckets'] = 2
    json.dump(recipe, open(f, 'w'), indent=1); return f
kind = a.precision if a.precision != 'auto' else 'float32' if not card else 'bf16' if torch.cuda.is_bf16_supported(including_emulation=False) else 'fp16'
base = {**os.environ, 'V9_SPEED': '0.9,1.1:0.5', 'ICEFALL_ROOT': I, 'PYTHONUNBUFFERED': '1', 'PYTORCH_ALLOC_CONF': 'expandable_segments:True', 'PYTORCH_CUDA_ALLOC_CONF': 'expandable_segments:True'}; number = lambda f: int(re.search(r'-(\d+)\.pt', f)[1])
def good(d):
    """The newest checkpoint that can be read; a broken one (stopped while writing) is put aside."""
    for f in sorted(glob.glob(f'{d}/checkpoint-*.pt'), key=lambda f: -number(f)):
        try: torch.load(f, map_location='cpu', weights_only=False, mmap=True)['model']; return number(f)
        except Exception as e: print('broken:', f, repr(e)[:100]); os.remove(f)
def start(c, e, here, log, heard=None):
    """Runs the trainer: everything into the log, what matters onto the screen. -> exit code, last lines, was it stopped because time is over"""
    print('+', ' '.join(c), flush=True); tail = collections.deque(maxlen=60); saves = [time.time()]; over = []; told = []
    p = sp.Popen(c, env=e, cwd=here, stdout=sp.PIPE, stderr=sp.STDOUT, text=True, errors='replace', start_new_session=True)
    def stop(wait): time.sleep(wait); over.append(1); os.killpg(p.pid, signal.SIGKILL)
    end = threading.Timer(max(1, began + 60 * a.minutes - time.time()), stop, [0]); end.daemon = True; end.start()
    with open(log, 'a', encoding='utf-8') as o:
        for x in p.stdout:
            o.write(x); o.flush(); tail.append(x)
            if m := re.search(r'batch (\d+), loss\[loss=([\d.]+).*?tot_loss\[loss=([\d.]+).*?lr: (\S+?),(?: grad_scale: (\S+))?', x): print(f'{(time.time() - began) / 60:6.1f} min, {m[1]} steps in this part, loss {m[2]}, lately {m[3]}, rate {m[4]}, fp16 scale {m[5] or "-"}', flush=True)
            elif m := re.search(r'held-out step=(\d+) set=(\S+) loss=([\w.+-]+)', x):
                print(f'    step {m[1]}, held-out {m[2]}: {m[3]}', flush=True)
                if heard and heard(int(m[1]), m[2], float(m[3])): told.append(1); os.killpg(p.pid, signal.SIGKILL)
            elif re.search(r'fp16 overflow|Maximum memory|Grad scale is small|Using dtype|rror|lang_mix|Tried to allocate', x): print('   ', x.strip()[-300:], flush=True)
            if 'Saving checkpoint to' in x:
                saves.append(time.time()); print('    checkpoint', x.strip().split('/')[-1], flush=True)
                if time.time() + 1.15 * (saves[-1] - saves[-2]) > began + 60 * a.minutes: print('No time for another one: stopping.', flush=True); threading.Thread(target=stop, args=[90], daemon=True).start()
    p.wait(); end.cancel(); return 0 if told else p.returncode, ''.join(tail), bool(over)
cards = lambda gpu: len(gpu.split(',')) if card else 1
lots = lambda size, gpu: max(1, round(a.step_seconds / (size * cards(gpu))))
# Inside the model, dropping and skipping fade with a count of steps that small batches would turn back to the beginning. This model has long finished learning: at step START the count stands at 20,000, where all of it has faded.
ref = lambda size, gpu: START * size * cards(gpu) / 20000
def command(d, init, first, last, cool, extra, scale, size, gpu, kind): return [sys.executable, f'{G}/train/run.py', '--icefall-root', I, '--config', settings(kind, ref(size, gpu)), '--exp-dir', d, '--init', init, '--tok-dir', f'{C}/tokenizer', '--mix', f'{M}/mix.json', '--dev', f'{M}/valid.jsonl.gz', '--langs', P['langs'], '--start-step', first, '--end-step', last, '--cooldown', cool, '--lr-scale', scale, '--save-every', a.save_every, '--max-duration', size, '--gpus', gpu, *extra]
def held_out(): return {os.path.basename(f)[:-15]: f for f in sorted(glob.glob(f'{M}/*-valid.jsonl.gz'))}
def score(x, zero):
    """Lower is better: food counts 70 %, other talk 30 %, each against what the shipped model made of it."""
    mean = lambda y, k: statistics.mean([v for n, v in y.items() if n.startswith(k)]) if any(n.startswith(k) for n in y) else 1
    return .7 * mean(x, 'food') / mean(zero, 'food') + .3 * mean(x, 'people') / mean(zero, 'people')
def teach(d, init, first, last, cool, extra=(), scale=a.lr_scale, early=False):
    """Learns until step last; the rate falls during the last cool steps. early: when the held-out sets get worse, back to the best checkpoint and let the rate fall from there. -> scores by step"""
    size_file = f'{K}/max-duration'; size = int(open(size_file).read()) if os.path.exists(size_file) else a.max_duration or P['long']; tries = 0
    book = f'{K}/{os.path.basename(d)}-checks.json'; B = json.load(open(book)) if os.path.exists(book) and good(d) else {'zero': {}, 'checks': {}, 'fall': None}; sets = held_out(); base['CHECK_EVERY'] = str(a.save_every); base['HELD_OUT'] = '|'.join(f'{k}={v}' for k, v in sets.items())
    def scores(upto=1e9): return {int(k): score(v, B['zero']) for k, v in B['checks'].items() if len(v) == len(sets) and int(k) <= upto}
    def heard(step, name, loss):
        """-> True: stop here, it only gets worse"""
        if loss != loss: loss = 1e9
        if step == first + 1: B['zero'][name] = loss
        elif step % a.save_every == 0: B['checks'].setdefault(str(step), {})[name] = loss
        else: return False
        json.dump(B, open(book, 'w'), indent=1); x = scores()
        if step not in x: return False
        best = min(x, key=x.get); print(f'    step {step}: score {x[step]:.4f} (1 = as shipped), best {x[best]:.4f} at step {best}', flush=True)
        if not early or B['fall'] is not None or step > last - cool: return False
        if (step - best) // a.save_every < a.patience and not (a.smoke and step == first + 4): return False
        if a.smoke: best = first + 2
        B['fall'] = best; B['left'] = {k: v for k, v in B['checks'].items() if int(k) > best}; B['checks'] = {k: v for k, v in B['checks'].items() if int(k) <= best}; json.dump(B, open(book, 'w'), indent=1)
        print(f'It gets no better: back to step {best}, and from there the rate falls.', flush=True); return True
    while True:
        if B['fall'] is not None:
            last = B['fall'] + cool
            for f in glob.glob(f'{d}/checkpoint-*.pt'):
                # What was learnt after the best step, before the rate began to fall. A mark tells the old ones from the new.
                if not B.get('cut') and number(f) > B['fall']: os.remove(f)
            B['cut'] = True; json.dump(B, open(book, 'w'), indent=1)
        at = good(d)
        if at == last: return scores()
        base['LOTS'] = str(lots(size, gpus)); print(f'{size} s on each of {cards(gpus)} card(s), {lots(size, gpus)} times for one step', flush=True)
        print(f'{(time.time() - began) / 60:.1f} min: {os.path.basename(d)}, step {(at or first) - first} of at most {last - first}', flush=True)
        if at is None or not os.path.exists(f'{d}/launch.json'): shutil.rmtree(d, ignore_errors=True); c = command(d, init, first, last, cool, extra, scale, size, gpus if card else '0', kind); e = base; here = None
        else:
            # run.py always starts afresh, but the trainer itself keeps its optimizer in every checkpoint. The sets begin in another order.
            j = json.load(open(f'{d}/launch.json')); c = j['command']; put = {'--start-batch': at, '--max-duration': size, '--ref-duration': ref(size, gpus), '--seed': 42 + at, '--world-size': len(gpus.split(',')) if card else 1, '--use-fp16': int(kind == 'fp16'), '--use-bf16': int(kind == 'bf16'), '--v5-max-steps': last, '--v5-cooldown': f'{last - cool},{cool},1e-5'}
            for k, v in put.items():
                if k in c: c[c.index(k) + 1] = str(v)
                else: c += [k, str(v)]
            S = f'{G}/train/support'; e = {**base, **j['environment'], 'CUDA_VISIBLE_DEVICES': gpus, 'TRAINING_ROOT': S, 'PYTHONPATH': os.pathsep.join([I, S, S + '/tdt']), 'LHOTSE_DUR_TOL': '30.0', 'NCCL_NVLS_ENABLE': '0', 'OMP_NUM_THREADS': '1'}; here = f'{G}/train'; print(f'going on from step {at}', flush=True)
        falling = B['fall']; code, said, over = start(list(map(str, c)), e, here, f'{K}/{os.path.basename(d)}.txt', heard)
        for f in glob.glob(f'{d}/epoch-*.pt') + glob.glob(f'{d}/best-*.pt') + glob.glob(f'{d}/bad-model*.pt') + glob.glob(f'{d}/batch-*.pt'): os.remove(f)
        if B['fall'] != falling: continue
        if over: print(f'Time is over at step {good(d)}. Save this output, attach it to the next session and run the same command.'); sys.exit(0)
        if code or good(d) == at:
            print(said[-5000:]); tries += 1
            if 'out of memory' in said and size > 40: size //= 2; open(size_file, 'w').write(str(size)); print('The card was full: batches of', size, 's from now on'); continue
            if tries >= 3 or not card: sys.exit('Training stopped with an error; see above. The same command goes on from the last checkpoint.')
os.makedirs(K, exist_ok=True)
if a.measure:
    a.save_every = 60; told = []
    for k, gpu, size in (('fp16', gpus, 100), ('fp16', gpus, 150), ('fp16', gpus, 200), ('float32', gpus, 100)):
        d = f'{W}/measure'; shutil.rmtree(d, ignore_errors=True); log = f'{K}/measure-{k}-{size}.txt'; most = [0]; done = threading.Event()
        def watch():
            while not done.wait(1): most[0] = max([most[0], *map(int, sp.run(['nvidia-smi', '--query-gpu=memory.used', '--format=csv,noheader,nounits'], capture_output=True, text=True).stdout.split())])
        w = threading.Thread(target=watch); w.start(); open(log, 'w').close(); base['V9_TIME_STEPS'] = '1'; base.update(LOTS='1', CHECK_EVERY='60', HELD_OUT='|'.join(f'{k}={v}' for k, v in held_out().items()))
        code, said, over = start(list(map(str, command(d, f'{C}/model.safetensors', START, START + 60, 30, (), a.lr_scale, size, gpu, k))), base, None, log); done.set(); w.join(); x = open(log, encoding='utf-8').read()
        ms = [float(m) for m in re.findall(r'TOT=\s*([\d.]+)ms', x)][20:]; wait = [float(m) for m in re.findall(r'data=\s*([\d.]+)', x)][20:]; first = re.search(r'batch 0, loss\[(.*?)\]', x); after = re.findall(r'grad_scale: (\S+)', x); s = statistics.median(ms) / 1000 if ms else 0; n = len(gpu.split(','))
        told.append(f'{k}, batches of {size} s on {n} card(s): ' + (f'{s:.2f} s a step ({statistics.median(wait) / 1000:.2f} s of it waiting for sound), at most {size * n / s:.0f} s of speech a second, {most[0]} MB of a card used, first loss [{first and first[1]}], fp16 scale {after[-1] if after else "-"}' if ms and not code else 'the card was full' if 'out of memory' in x else 'FAILED: ' + said[-1500:])); print('=>', told[-1], flush=True)
        shutil.rmtree(d, ignore_errors=True)
        if over: break
    print('\n===== MEASURED =====\n' + '\n'.join(told)); open(f'{K}/measured.txt', 'w').write('\n'.join(told) + '\n'); sys.exit(0)
if not glob.glob(f'{K}/*/launch.json'):
    old = sorted(glob.glob(f'/kaggle/input/**/{os.path.basename(K)}/float/launch.json', recursive=True), key=os.path.getmtime)
    if old: print('Earlier work found:', old[-1], flush=True); shutil.copytree(os.path.dirname(os.path.dirname(old[-1])), K, dirs_exist_ok=True)
F, Q = f'{K}/float', f'{K}/qat'; end = START + a.steps; soup = f'{K}/average.pt'
if a.blend is not None and not os.path.exists(soup):
    # A point between the shipped model and a taught one: what was learnt comes in part, what was known stays in part. Then only the rounded training follows.
    from safetensors.torch import load_file
    old = sorted(glob.glob(f'/kaggle/input/**/tellyum-{a.lang}/average.pt', recursive=True), key=os.path.getmtime) if not a.taught else [a.taught]
    if not old: sys.exit('No taught model found to blend with: attach the output of the training.')
    x = torch.load(old[-1], map_location='cpu', weights_only=False); inner = x['model'] if 'model' in x else x; was = load_file(f'{C}/model.safetensors'); both = [k for k in inner if k in was and inner[k].shape == was[k].shape and inner[k].is_floating_point()]
    alone = [k for k in inner if k not in both]; print(f'Blend: {a.blend} of {old[-1]}, the rest as shipped; {len(both)} tables mixed, {len(alone)} left: {alone[:8]}', flush=True)
    if len(both) < .8 * len(was): sys.exit('The two models do not fit together.')
    for k in both: inner[k] = (a.blend * inner[k].double() + (1 - a.blend) * was[k].double()).to(inner[k].dtype)
    torch.save(x, soup)
checks = {} if os.path.exists(soup) else teach(F, f'{C}/model.safetensors', START, end, a.cooldown, early=True)

# 4. The best three checkpoints of the last part averaged, then a while with rounded weights, as they will be on the phone.
have = sorted(map(number, glob.glob(f'{F}/checkpoint-*.pt'))); final = [s for s in have if s > max(have) - a.cooldown] if have else []
tail = sorted(sorted(final, key=lambda s: checks.get(s, 9))[:3])
if tail: print('Averaged: steps', tail, 'scores', [round(checks.get(s, 9), 4) for s in tail], flush=True)
if not os.path.exists(soup):
    # The guide's tool takes files of nothing but weights.
    thin = [f'{W}/thin-{s}.pt' for s in tail]
    for s, f in zip(tail, thin): torch.save({'model': torch.load(f'{F}/checkpoint-{s}.pt', map_location='cpu', weights_only=False)['model']}, f)
    run([sys.executable, f'{G}/train/checkpoint.py', *thin, '--output', f'{W}/average.pt', '--step', end]); shutil.move(f'{W}/average.pt', soup); [os.remove(f) for f in thin]
    # Room for the next part: Kaggle keeps 20 GB.
    [os.remove(f) for f in glob.glob(f'{F}/checkpoint-*.pt')]
rounded = teach(Q, soup, end, end + a.qat_steps, a.qat_steps, ['--qat'], .105)

# 5. The file for the phone: plain (only to compare) and with the rounded training.
os.makedirs(f'{K}/out', exist_ok=True)
def export(src, name):
    out = f'{K}/out/{name}.tzf'; e = {**os.environ, 'V5_LANGS': P['langs'], 'MODEL_LANGS': P['langs'], 'V5_TOK_SIZE': '1024', 'V5_OWN_PIECES': P['langs'], 'PYTHONPATH': f'{G}/train/support'}
    if a.lang == 'ta': run([sys.executable, f'{G}/train/export_tzf_zapformer.py', src, f'{C}/tokenizer', out, '--int4', 1, '--int8', 0], env=e)
    else:
        # The little head that knows when somebody has finished is not trained again.
        torch.save(load_file(f'{C}/eou_head.dequantized.safetensors'), f'{W}/head.pt'); run([sys.executable, f'{G}/train/support/export_tzf2.py', src, f'{C}/tokenizer', out, 'all=4g64,join=8,dec=8,embed=8', 16], env={**e, 'HEAD': f'{W}/head.pt'})
    print(out, os.path.getsize(out), hashlib.sha256(open(out, 'rb').read()).hexdigest())
there = [s for s in map(number, glob.glob(f'{Q}/checkpoint-*.pt'))]; pick = min(there, key=lambda s: (rounded.get(s, 9), -s)); last = f'{Q}/checkpoint-{pick}.pt'; print('Taken from the rounded training: step', pick, 'score', rounded.get(pick), '(1 = rounded, before this part)', flush=True)
# The older exporter also reads the measures of the model out of a checkpoint; the shipped weights have none, so they borrow them.
from safetensors.torch import load_file
c = torch.load(last, map_location='cpu', weights_only=False); torch.save({**{k: v for k, v in c.items() if k not in ('model', 'model_avg', 'optimizer', 'scheduler', 'grad_scaler', 'sampler')}, 'model': load_file(f'{C}/model.safetensors')}, f'{W}/untouched.pt')
export(f'{W}/untouched.pt', f'{a.lang}-untouched'); export(last, f'{a.lang}-food')
print('Done. Judge it with .github/workflows/hearing.yml before believing in it.')
