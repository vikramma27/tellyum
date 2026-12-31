#!/usr/bin/env bash
# What finetune.py needs, into the Python 3.12 that is active. setup.sh <cpu|cuda>. Nothing here is GPL.
set -euo pipefail
T=2.13.0
if [ "$1" = cpu ]; then pip install -q torch==$T torchaudio --index-url https://download.pytorch.org/whl/cpu; pip install -q "k2==1.24.4.dev20261124+cpu.torch$T" --no-deps -f https://k2-fsa.github.io/k2/cpu.html
else pip install -q torch==$T torchaudio --index-url https://download.pytorch.org/whl/cu130; pip install -q "k2==1.24.4.dev20261125+cuda13.0.torch$T" --no-deps -f https://k2-fsa.github.io/k2/cuda.html; pip install -q numba numba-cuda; fi
pip install -q numpy safetensors sentencepiece soundfile lhotse tensorboard huggingface_hub kaldialign pypinyin packaging graphviz num2words
python -c "import torch, k2; print('torch', torch.__version__, 'k2', k2.__version__, 'card', torch.cuda.is_available())"
