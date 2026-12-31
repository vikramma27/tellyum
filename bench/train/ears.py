"""Other ears, to throw away speech that came out wrong: IndicConformer for Tamil (ears/), Whisper small for English (whisper/)."""
import os, re, unicodedata, numpy as np
norm = lambda s: re.sub(r'\s+', ' ', ''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in unicodedata.normalize('NFC', s).lower())).strip()
def dist(a, b):
    q = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        o, q[0] = q[0], i
        for j, y in enumerate(b, 1): o, q[j] = q[j], min(q[j] + 1, q[j - 1] + 1, o + (x != y))
    return q[-1]
# The same sound may be written in two ways: small numbers, and letters that a listener cannot tell apart.
def loose(s, l):
    s = norm(s)
    if l == 'en':
        for i, w in enumerate('zero one two three four five six seven eight nine ten eleven twelve'.split()): s = re.sub(rf'\b{i}\b', w, s)
        s = re.sub(r'\b100\b', 'a hundred', s)
    return s.replace(' ', '')
def wrong(ref, got, l): a, b = loose(ref, l), loose(got, l); return dist(a, b) / max(1, len(a))
class Tamil:
    def __init__(self, d='ears'):
        import onnxruntime as ort, librosa
        o = ort.SessionOptions(); o.intra_op_num_threads = os.cpu_count(); self.s = ort.InferenceSession(d + '/model.onnx', o, providers=['CPUExecutionProvider']); self.bank = librosa.filters.mel(sr=16000, n_fft=512, n_mels=80); self.stft = librosa.stft
        v = [l.rstrip('\n').rsplit(' ', 1) for l in open(d + '/vocab.txt', encoding='utf-8') if ' ' in l]; self.v = {int(i): p for p, i in v}; self.blank = max(self.v)
    def hear(self, w):
        w = np.concatenate([np.zeros(6400, np.float32), w, np.zeros(6400, np.float32)]) + 1e-3 * np.random.default_rng(7).standard_normal(len(w) + 12800).astype(np.float32)
        x = np.append(w[:1], w[1:] - .97 * w[:-1]); p = np.abs(self.stft(x, n_fft=512, hop_length=160, win_length=400, window='hann', center=True, pad_mode='constant')) ** 2; m = np.log(self.bank @ p + 2 ** -24)[:, :len(w) // 160]; m = (m - m.mean(1, keepdims=True)) / (m.std(1, ddof=1, keepdims=True) + 1e-5)
        r = self.s.run(None, {'audio_signal': m[None].astype(np.float32), 'length': np.array([m.shape[1]], np.int64)})[0][0].argmax(-1); out = [k for i, k in enumerate(r) if k != self.blank and (i == 0 or k != r[i - 1])]
        return ''.join(self.v.get(int(k), '') for k in out).replace('\u2581', ' ').strip()
class English:
    def __init__(self, d='whisper'):
        import torch; from transformers import WhisperProcessor, WhisperForConditionalGeneration
        self.t = torch; self.p = WhisperProcessor.from_pretrained(d); self.m = WhisperForConditionalGeneration.from_pretrained(d, dtype=torch.float32).eval()
    def hear(self, w):
        with self.t.inference_mode(): g = self.m.generate(self.p(w, sampling_rate=16000, return_tensors='pt').input_features, language='en', task='transcribe', max_new_tokens=80)
        return self.p.batch_decode(g, skip_special_tokens=True)[0].strip()
