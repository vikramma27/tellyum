# voice

Speech for Tellyum: Tamil and English, on the device, without a network. Plain Kotlin on ONNX Runtime; no Android classes.

```kotlin
val voice: Voice = if (Speech.isTamil(answer)) TamilVoice(tamilFolder, 2) else EnglishVoice(englishFolder, 2)
for (piece in Speech.sentences(answer)) play(voice.speak(piece, "female") { stopped }, voice.rate)
```

Decide the language once per sentence or answer. The Tamil voice reads English words inside Tamil sentences; the English voice cannot read Tamil letters.

| | Tamil | Indian English (default) | American English |
|---|---|---|---|
| Class | `TamilVoice` | `IndianVoice` | `EnglishVoice` |
| Model | Indic Tiny TTS: Tamil | Indic Tiny TTS: Indian English | Kitten TTS 2 Mini, 4 bit |
| Voices | `female`, `male` | `female`, `male` | `grace`, `eleanor`, `martha`, `serena`, `iris`, `edith`, `diana`, `otis`, `vincent`, `max`, `danny` |
| Download | 91 MB | 91 MB, 37 MB when the Tamil voice is there | 57 MB |
| Computing time per second of speech, laptop, 2 threads | about 0.05 s | about 0.04 s | about 0.5 to 0.6 s |

`models.json` lists every file with its pinned address, size, SHA-256, licence and credit. Keep the paths below one folder per language.

## Why these

- Tamil: small, fast, trained on Tamil speech, and its licence allows use in an app. It reads plain letters, so it needs no pronunciation program.
- English: natural voices under Apache-2.0. Its English side works without eSpeak (GPL), which is not used here.
- The 4 bit file is 35 MB smaller than the 8 bit one. A speech recogniser made equally many mistakes with both (9 in 195 words). `EnglishVoice` also accepts `kitten_tts_2_mini.onnx`.

## How it works

- `Voice.kt`: the interface, and `Speech`, which removes markdown and emoji and cuts text into pieces. The first piece is short so that speech starts early.
- `Numbers.kt`, `EnglishText.kt`, `TamilText.kt`: numbers, units, times, fractions and Latin words as spoken words.
- `Phonemes.kt`: English words to sounds. Word lists first, then endings, then letter rules.
- `TamilVoice.kt`, `EnglishVoice.kt`, `Graph.kt`, `InverseStft.kt`: the models.
- Resources: `food.tsv` (food words for English), `tamil.tsv` (loan words in Tamil letters), `words.bin` (gzip, everyday English words with several pronunciations).

## Tests

`gradle :voice:test`. The model tests are skipped unless `VOICE_MODELS` names a folder with `ta/` and `en/`, filled from `models.json`. They compare with `golden.json`, made with the models' own Python code, and write samples to `build/samples/`.

## Limits

- English needs about ten times the computing of Tamil. On a middle-class phone it may be slower than speech; measure it there first.
- The Tamil voice has a reading style. It does not laugh, whisper or change its mood.
- The Kitten voices are American; the dish names are pronounced the Indian way as far as the American sounds allow.
- English words that are in no list are read by rules and can be wrong. Add them to `food.tsv` or `tamil.tsv`.
- A `Voice` is not thread safe.

## Licences and credits

Show these in the app. The texts are in `licences/`.

- Indic Tiny TTS: Tamil, by Sulabh Katiyar, https://huggingface.co/sulabhkatiyar/indic-tiny-tts-tamil, CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/). Used unchanged. Trained on the Rasa dataset by AI4Bharat, https://huggingface.co/datasets/ai4bharat/Rasa, CC BY 4.0: P. S. Varadhan, A. Sankar, G. Raju, M. M. Khapra, "Rasa: Building Expressive Speech Synthesis Systems for Indian Languages in Low-resource Settings", INTERSPEECH 2024.
- Indic Tiny TTS: Indian English, by Sulabh Katiyar, https://huggingface.co/sulabhkatiyar/indic-tiny-tts-english, CC BY 4.0. Used unchanged. Trained on the LIMMITS 2024 corpus of the SYSPIN project, Indian Institute of Science, Bangalore, SPIRE Lab, CC BY 4.0. Its author notes that the source does not document the speakers' consent to a voice model.
- Vocos (`vocoder.onnx`), gemelo-ai, MIT.
- Tamil spellings of Latin words: AI4Bharat IndicXlit, MIT, and the CMU Pronouncing Dictionary, Carnegie Mellon University.
- Kitten TTS 2 Mini, KittenML, https://huggingface.co/KittenML/kitten-tts-2-mini, Apache-2.0.
- misaki, hexgrad, https://github.com/hexgrad/misaki, Apache-2.0. `words.bin` is a changed extract of its `us_gold.json`: only words that differ from the CMU dictionary or have several forms, with two sounds replaced. `Phonemes.kt` follows its rules for endings and small words.
- CMU Pronouncing Dictionary, Carnegie Mellon University, BSD-style (text in `Tamil-word-list-NOTICE.txt`).
- ONNX Runtime, Microsoft, MIT.
