#!/usr/bin/env bash
# What the app hears today. today.sh <ta|en> <practice|sealed2>
set -euo pipefail; mkdir -p models heard; H=https://huggingface.co; get() { curl -fsSL --retry 5 -o "models/$1" "$2"; echo "$3  models/$1" | sha256sum -c; }
if [ "$1" = en ]; then
  get base.bin $H/ggerganov/whisper.cpp/resolve/5359861c739e955e79d9a303bcbc70fb988958b1/ggml-base-q5_1.bin 422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898
  get vad.bin $H/ggml-org/whisper-vad/resolve/9ffd54a1e1ee413ddf265af9913beaf518d1639b/ggml-silero-v6.2.0.bin 2aa269b785eeb53a82983a20501ddf7c1d9c48e33ab63a41391ac6c9f7fb6987
  echo >> names.txt; tools/ear models/base.bin models/vad.bin en 4 names.txt w.tsv; cut -f1,3 w.tsv > heard/whisper.tsv
else
  R=$H/OpenVoiceOS-Model-Exports/ai4bharat-indicconformer-ta-onnx/resolve/10e43940d12106763c3aebe1922b70d37fc0c6fd; get model.int8.onnx $R/model.int8.onnx b96af48383b0bd4b31014cddf3810e253c89865776264562a88926bfec339b48; curl -fsSL --retry 5 -o models/vocab.txt $R/vocab.txt
  tools/judge/bin/judge conformer models texts/full.txt heard/conformer-full.tsv; if [ "$2" = practice ]; then tools/judge/bin/judge conformer models texts/unseen.txt heard/conformer-unseen.tsv; fi
fi
