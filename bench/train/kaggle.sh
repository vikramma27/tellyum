#!/usr/bin/env bash
# kaggle.sh measure: only speed and memory of the training, without the voices.
# kaggle.sh rehearse: the whole training in small, on the real cards: gathering, checks, averaging, rounding, export. Its model is worth nothing.
# On Kaggle.
# kaggle.sh train: the real thing, see below.
# kaggle.sh first: installs, checks the loss, times the voices, then a few steps in fp16 and float32. No login, no keys.
set -euo pipefail
R=$(cd "$(dirname "$0")/../.." && pwd); T=/kaggle/temp/tellyum; O=/kaggle/working/tellyum-first; mkdir -p $T $O; say() { echo; echo "=== $(date +%H:%M:%S) $*"; }
if [ "${1:-}" = train ]; then
  # kaggle.sh train <ta|en> [more for finetune.py]. The output of the data notebook(s) is attached as input, and so is the output of an earlier training session.
  l=$2; shift 2; export PIP_ROOT_USER_ACTION=ignore; say Installing; bash $R/bench/train/setup.sh kaggle
  say "Unpacking and checking the training sets"; python -u $R/bench/train/build.py open $T/data /kaggle/input; df -h /kaggle/working $T | cat
  say Training; exec python -u $R/bench/train/finetune.py $l --data $T/data --work $T/work --keep /kaggle/working/tellyum-$l --minutes 660 "$@"
fi
if [ "${1:-}" = blend ]; then
  # kaggle.sh blend <ta|en> <share> [<share> ...]: points between the shipped model and the taught one. Attached: the data and the output of the training.
  l=$2; shift 2; export PIP_ROOT_USER_ACTION=ignore; say Installing; bash $R/bench/train/setup.sh kaggle
  say "Unpacking and checking the training sets"; python -u $R/bench/train/build.py open $T/data /kaggle/input
  for b in "$@"; do say "Blend $b"; python -u $R/bench/train/finetune.py $l --data $T/data --work $T/work --keep /kaggle/working/tellyum-$l-$b --blend $b --qat-steps 400 --save-every 100 --people .7; rm -f /kaggle/working/tellyum-$l-$b/average.pt /kaggle/working/tellyum-$l-$b/*/checkpoint-*.pt; done
  sha256sum /kaggle/working/*/out/*.tzf; exit
fi
[ "${1:-}" = first ] || [ "${1:-}" = measure ] || [ "${1:-}" = rehearse ] || { echo "kaggle.sh first | train <ta|en>"; exit 1; }
say Installing; bash $R/bench/train/setup.sh kaggle; nvidia-smi --query-gpu=name,memory.total,driver_version --format=csv; df -h /kaggle/working $T | cat
say "The guide and the weights (0.3 GB)"; cd $T
python - <<'P'
from huggingface_hub import snapshot_download as d; d('TelegramMessenger/TinyASR', revision='0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239', local_dir='guide', allow_patterns=['LICENSE', 'train/support/**'])
P
# The parts below do not need each other: they run side by side, and a fault in one does not hide the others.
set +e; bad=""
( set -e; [ -e people/rows.jsonl.done ] || { python $R/bench/train/people.py fleurs-ta 0/1 people; touch people/rows.jsonl.done; } ) > $O/people.txt 2>&1 & people=$!
say "The loss: fast against plain, fp16 against float32"; python -W ignore $R/bench/train/check_loss.py $T/guide/train/support 2>&1 | tee $O/loss.txt; [ ${PIPESTATUS[0]} = 0 ] || bad="$bad loss"
[ $1 != first ] || say "Voices on this card: 48 sentences, only to time them"
[ $1 != first ] || ( set -e; python $R/bench/train/texts.py texts 4000 > /dev/null; python $R/bench/train/jobs.py texts jobs.jsonl 0/443; python -c "from huggingface_hub import snapshot_download as d; d('Zyphra/ZONOS3-Mini-hf', revision='e39d30df560125d9c434acd5cb0e83e4c2d64e0d', local_dir='zonos')"; time python $R/bench/train/speak.py zonos jobs.jsonl wav ) 2>&1 | tail -25 | tee $O/voices.txt; [ ${PIPESTATUS[0]} = 0 ] || { bad="$bad voices"; echo "The voices do not run here; training is tried without them."; }
say "Real people for the test (FLEURS, Tamil, 2 GB)"; wait $people || bad="$bad people"; tail -4 $O/people.txt
python - <<'P'
import json, os
r = [json.loads(l) for l in open('people/rows.jsonl', encoding='utf-8')]; w = lambda n, x: open(n, 'w', encoding='utf-8').write(''.join(json.dumps(j, ensure_ascii=False) + '\n' for j in x)); end = lambda t: t.rstrip('.,; ') + '."'
p = lambda side: [{'id': j['id'], 'audio': f"people/flac/{j['id']}.flac", 'text': end(j['text'])} for j in r if j['part'] == side]; w('people-ta-train.jsonl', p('train')); w('people-ta-valid.jsonl', p('valid')[:100])
f = [{'id': j['id'], 'audio': f"wav/{j['id']}.wav", 'text': end(j['write'])} for j in map(json.loads, open('jobs.jsonl', encoding='utf-8')) if j['l'] != 'en' and os.path.exists(f"wav/{j['id']}.wav")] if os.path.exists('jobs.jsonl') else []
# The trainer wants two sets at least. Without voices, some of the people stand in: this is only to measure.
if len(f) <= 8: f = [{**j, 'id': 'x' + j['id']} for j in p('train')[:200]]
w('food-ta-train.jsonl', f); w('food-ta-valid.jsonl', [{**j, 'id': 'y' + j['id']} for j in p('valid')[100:200]])
print(len(p('train')), 'clips of people,', len(f), 'in the second set')
P
if [ $1 = rehearse ]; then
  say "The whole training in small"; set -o pipefail; python -u $R/bench/train/finetune.py ta --data $T --work $T/work --keep $T/keep --steps 120 --cooldown 60 --qat-steps 40 --save-every 20 2>&1 | tee $O/rehearsal.txt; e=$?
  nvidia-smi --query-gpu=memory.used --format=csv; ls -l $T/keep $T/keep/out; cp $T/keep/*-checks.json $O/; [ $e = 0 ] || bad="$bad rehearsal"; echo "FAILED PARTS:${bad:- none}"; [ -z "$bad" ]; exit
fi
say "60 steps for each setting"; python $R/bench/train/finetune.py ta --data $T --work $T/work --keep $O --measure && ! grep -q FAILED $O/measured.txt || bad="$bad measuring"
say "Done. Please send back $O/measured.txt, loss.txt and voices.txt"; for f in loss voices measured; do [ ! -e $O/$f.txt ] || cat $O/$f.txt; done; echo "FAILED PARTS:${bad:- none}"; [ -z "$bad" ]
