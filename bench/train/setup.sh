#!/usr/bin/env bash
# What finetune.py needs. setup.sh <kaggle|cpu>. Python 3.13 and PyTorch 2.11.0, as Kaggle has them. Nothing here is GPL.
set -euo pipefail
T=2.11.0; pip() { python -m pip --disable-pip-version-check -q "$@"; }
if [ "$1" = cpu ]; then pip install torch==$T torchaudio==$T --index-url https://download.pytorch.org/whl/cpu; pip install "k2==1.24.4.dev20261124+cpu.torch$T" --no-deps -f https://k2-fsa.github.io/k2/cpu.html; pip install numpy soundfile
else
  python -c "import torch; v=torch.__version__.split('+')[0]; assert v=='$T' and torch.version.cuda=='13.0', ('Kaggle has changed its PyTorch', torch.__version__, torch.version.cuda)"
  pip install "k2==1.24.4.dev20261124+cuda13.0.torch$T" --no-deps -f https://k2-fsa.github.io/k2/cuda.html; pip install "numba-cuda[cu13]==0.30.4"
fi
pip install safetensors sentencepiece soundfile lhotse==2.0.1 tensorboard huggingface_hub kaldialign==0.12.0 pypinyin packaging graphviz num2words
python -c "import torch, k2, lhotse, numpy; print('python ok, torch', torch.__version__, 'k2', k2.__dev_version__, 'lhotse', lhotse.__version__, 'numpy', numpy.__version__, 'cards', torch.cuda.device_count())"
