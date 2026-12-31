"""Speech for training and testing. speak.py <zonos|iitm> <jobs.jsonl> <out folder> [part/parts] [minutes]
A job: {"id", "say", "voice", "l", "seed"}. Leaves <id>.wav (mono, 16 kHz). What exists already is not made again.
zonos: ZONOS3-Mini (Apache-2.0). "Ananya" is a voice that comes with it; "Ananya+Arjun@0.4" is nobody: a mixture of two of them.
iitm:  AI4Bharat Indic-TTS (MIT), the voices of IIT Madras, "male" and "female". Needs iitm/<ta|en>/ from its release. No espeak anywhere."""
import sys, os, json, time, numpy as np, soundfile as sf
from scipy.signal import resample_poly
kind, jobs, out = sys.argv[1:4]; part, parts = map(int, (sys.argv[4] if len(sys.argv) > 4 else '0/1').split('/')); until = time.time() + 60 * float(sys.argv[5] if len(sys.argv) > 5 else 1e6)
os.makedirs(out, exist_ok=True); jobs = [json.loads(l) for l in open(jobs, encoding='utf-8')][part::parts]
import torch
torch.set_num_threads(int(os.environ.get('THREADS', os.cpu_count()))); where = 'cuda' if torch.cuda.is_available() else 'cpu'
if kind == 'zonos':
    from transformers import AutoModel
    m = AutoModel.from_pretrained('zonos', trust_remote_code=True, dtype=torch.float32).eval().to(where); known = {}
    def voice(v):
        if v not in known:
            if '+' in v:
                (a, b), k = v.split('@')[0].split('+'), float(v.split('@')[1]); x, y = (torch.as_tensor(m.voice(n)[1]).float().flatten() for n in (a, b)); size = (1 - k) * x.norm() + k * y.norm()
                z = (1 - k) * x / x.norm() + k * y / y.norm(); known[v] = {'speaker_embedding': z / z.norm() * size}
            else: known[v] = {'voice': v, 'speaker_mode': 'embedding'}
        return known[v]
    def say(j):
        with torch.inference_mode(): o = m.generate(j['say'], language='ta' if j['l'] != 'en' else 'en_us', seed=j['seed'], max_new_frames=60 + len(j['say'].encode()) // 2, text_normalization=False, **voice(j['voice']))
        return o.waveform.float().cpu().numpy(), o.sampling_rate
else:
    from TTS.utils.synthesizer import Synthesizer
    # Its settings look for the files where its makers had them.
    os.makedirs('models', exist_ok=True); os.path.lexists('models/v1') or os.symlink(os.path.abspath('iitm'), 'models/v1')
    known = {}
    def say(j):
        l = 'en' if j['l'] == 'en' else 'ta'; d = f'iitm/{l}'
        if l not in known: known[l] = Synthesizer(tts_checkpoint=f'{d}/fastpitch/best_model.pth', tts_config_path=f'{d}/fastpitch/config.json', tts_speakers_file=f'{d}/fastpitch/speakers.pth', vocoder_checkpoint=f'{d}/hifigan/best_model.pth', vocoder_config=f'{d}/hifigan/config.json', use_cuda=False)
        return np.asarray(known[l].tts(j['say'].lower() if l == 'en' else j['say'], speaker_name=j['voice'], style_wav=''), dtype=np.float32), known[l].output_sample_rate
made = failed = 0; sound = spent = 0.0
for j in jobs:
    f = f"{out}/{j['id']}.wav"
    if os.path.exists(f): continue
    if time.time() > until: print('time is over'); break
    t = time.time()
    try: w, sr = say(j)
    except Exception as e:
        failed += 1; print('failed', j['id'], j['voice'], repr(e)[:200]); assert failed < 20; continue
    g = np.gcd(int(sr), 16000); w = resample_poly(w, 16000 // g, int(sr) // g).astype(np.float32); loud = np.abs(w) > .02 * np.abs(w).max(); a, b = np.flatnonzero(loud)[[0, -1]]
    w = w[max(0, a - 1600):b + 2400]; w *= .5 / max(1e-3, np.abs(w).max()); sf.write(f, w, 16000, 'PCM_16'); made += 1; sound += len(w) / 16000; spent += time.time() - t
    if made % 100 == 1: print(made, f'{spent / max(sound, .1):.2f} s for a second of sound', flush=True)
print(f'{kind}: made {made}, failed {failed}, {sound / 3600:.2f} h of sound, {spent / max(sound, .1):.2f} s each')
