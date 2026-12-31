#!/usr/bin/env bash
# On Kaggle, without a graphics card. kaggle-data.sh <ta|en> [share, like 0/3] [more for build.py]. Builds the training sets into /kaggle/working/tellyum-data.
set -euo pipefail
R=$(cd "$(dirname "$0")/../.." && pwd); l=$1; s=${2:-0/1}; shift; shift || true; O=${OUT:-/kaggle/working/tellyum-data}; T=${TEMP_DIR:-/kaggle/temp/tellyum-data}
python -m pip --disable-pip-version-check -q install transformers==5.27.1 onnxruntime==1.28.0 librosa soundfile pyarrow scipy huggingface_hub
python -c "import torch, transformers, numpy, os; print('torch', torch.__version__, 'transformers', transformers.__version__, 'numpy', numpy.__version__, 'processors', os.cpu_count())"; free -g | head -2; mkdir -p $T $O; df -h $O $T
export HF_HUB_DISABLE_TELEMETRY=1 HF_HUB_DISABLE_PROGRESS_BARS=1; exec python -u $R/bench/train/build.py make $l --out $O --temp $T --share $s "$@"
