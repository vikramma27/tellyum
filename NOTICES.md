# Notices

Tellyum is built with the work of others. Thank you.

The code of Tellyum is under the Apache License 2.0. The trained photo reader is not: it is for non-commercial use only, under the terms at github.com/vikramma27/tellyum/blob/main/PHOTO-READER-LICENSE.md. What others made keeps its own licence, as listed here.

## In the app

- Food values: U.S. Department of Agriculture, Agricultural Research Service, FoodData Central, SR Legacy (April 2018). Public domain (CC0). Recipes were calculated from these values for this app.
- Some Indian vegetables, fish, rice and pulses that the American list lacks: McCance and Widdowson's Composition of Foods Integrated Dataset 2021, Public Health England. Contains public sector information licensed under the Open Government Licence v3.0 (nationalarchives.gov.uk/doc/open-government-licence/version/3). The values were rounded, and fibre was added to the carbohydrate to match the American way of counting.
- The big list of foods (`catalogue.tfc`): FoodData Central, SR Legacy (April 2018), Food and Nutrient Database for Dietary Studies (October 2024) and Branded Foods (October 2026). Public domain (CC0). Names were tidied, doubtful and repeated rows left out; the values are unchanged except for rounding. Names of brands belong to their owners and stand there only to tell one packet from another. No rows come from Open Food Facts or the Indian Food Composition Tables.
- Single packets, looked up by barcode while the app is used and not part of it: [Open Food Facts](https://world.openfoodfacts.org), data under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/), pictures under CC BY-SA 3.0. The app says so beside each such packet.
- llama.cpp and ggml, Copyright the ggml authors. MIT.
- whisper.cpp, Copyright the ggml authors. MIT.
- TinyASR, by dkaraush, github.com/dkaraush/tinyasr. Apache License 2.0. Changed for Tellyum: its search weighs what people say about food, and it is reached through a door of its own (runtime/src/main/rust).
- The Rust standard library, Copyright the Rust Project contributors. Apache License 2.0 or MIT.
- ONNX Runtime, Copyright Microsoft Corporation. MIT.
- Parts of llama.cpp: Wuffs, Copyright the Wuffs authors (Apache License 2.0 or MIT); miniaudio, by David Reid (public domain or MIT No Attribution); JSON for Modern C++, Copyright Niels Lohmann (MIT); SHA-1 by Steve Reid (public domain), SHA-256, xxHash and rotate-bits (see the full texts).
- Tink, Copyright Google LLC. Apache License 2.0. It brings Gson, Copyright Google LLC (Apache License 2.0), and Protocol Buffers, Copyright Google LLC (BSD-style licence).
- PdfBox-Android by Tom Roush, a port of Apache PDFBox, Copyright The Apache Software Foundation. Apache License 2.0. It brings Bouncy Castle, Copyright The Legion of the Bouncy Castle Inc. (MIT-style licence), and the Adobe core font metrics and glyph list, Copyright Adobe (their own free licences).
- ZXing, Copyright the ZXing authors. Apache License 2.0.
- AndroidX, Jetpack Compose and Material 3, Copyright The Android Open Source Project. Apache License 2.0.
- Kotlin, kotlinx.coroutines and kotlinx.serialization, Copyright JetBrains s.r.o. and contributors. Apache License 2.0.
- misaki, Copyright hexgrad. Apache License 2.0. The English word list for speech is a changed extract of it.
- CMU Pronouncing Dictionary, Copyright Carnegie Mellon University. BSD-style licence.
- AI4Bharat IndicXlit word list. MIT.
- BIP-39 English word list, Copyright the BIP-39 authors. MIT.
- Arima, Copyright the Arima Project Authors. SIL Open Font License 1.1.
- Catamaran, Copyright the Catamaran Project Authors. SIL Open Font License 1.1.

## Downloaded only when you ask for it

- Qwen3.5 0.8B, Copyright Alibaba Cloud. Apache License 2.0. GGUF files by Unsloth and ggml-org.
- Photo reader, recogniser: SigLIP 2 base, Copyright Google LLC. Apache License 2.0. Its last layers were trained further for Tellyum, and the app adds its own list of dishes.
- Second look at a photo, optional: LFM2.5-VL 450M, Copyright Liquid AI, Inc. LFM Open License v1.0, which allows commercial use only to those with less than 10 million US dollars of yearly revenue. Unchanged, fetched from huggingface.co/LiquidAI/LFM2.5-VL-450M-GGUF.
- Photo reader, finder: D-FINE nano, by Yansong Peng, Hebei Li, Peixi Wu, Yueyi Zhang, Xiaoyan Sun and Feng Wu. Apache License 2.0. Trained further for Tellyum to find any food. The photos both were trained with are credited below; none of them is in the app or in this repository.
- Whisper base, Copyright OpenAI. MIT.
- IndicConformer for Tamil, Copyright AI4Bharat, huggingface.co/ai4bharat/indicconformer_stt_ta_hybrid_ctc_rnnt_large. MIT. ONNX file by OpenVoiceOS.
- Silero VAD, Copyright Silero Team. MIT.
- TinyASR models for English and for Tamil, by dkaraush and TelegramMessenger, huggingface.co/TelegramMessenger/TinyASR. Apache License 2.0. **Changed:** trained further for Tellyum on the speech credited below; the Tamil one was then mixed with the original. First trained mainly on [YODAS](https://huggingface.co/datasets/espnet/yodas3) by ESPnet, speech from videos shared under Creative Commons Attribution 3.0 (creativecommons.org/licenses/by/3.0).
- KittenTTS 2 Mini, Copyright KittenML. Apache License 2.0.
- Indic Tiny TTS: Indian English by Sulabh Katiyar, huggingface.co/sulabhkatiyar/indic-tiny-tts-english. Creative Commons Attribution 4.0, used unchanged. Trained on the LIMMITS 2024 corpus, copyright Indian Institute of Science, Bangalore, SPIRE Lab, SYSPIN project (CC BY 4.0)
- Indic Tiny TTS: Tamil by Sulabh Katiyar, huggingface.co/sulabhkatiyar/indic-tiny-tts-tamil. Creative Commons Attribution 4.0, used unchanged. Trained on the Rasa dataset by AI4Bharat (CC BY 4.0; Varadhan, Sankar, Raju, Khapra, INTERSPEECH 2024).
- Vocos by Hubert Siuzdak, gemelo-ai. MIT.

## Pictures

- Dishes, leaf, table and icon were made for this app.

## Speech the listeners were taught with

None of the recordings is in the app or in this repository. They were cut, given pauses, rooms, noise and other loudness.

| Collection | By | Licence |
|---|---|---|
| Sentences about food written for Tellyum, spoken by [ZONOS3-Mini](https://huggingface.co/Zyphra/ZONOS3-Mini-hf) | Zyphra | Apache 2.0 |
| [FLEURS](https://huggingface.co/datasets/google/fleurs), Tamil and English | Google | CC BY 4.0 |
| [IISc-MILE Tamil ASR Corpus](https://www.openslr.org/127/) | Madhavaraj A., Bharathi Pilar and Ramakrishnan A. G., Indian Institute of Science, Bangalore | CC BY 2.0 |
| [GLOBE V2](https://huggingface.co/datasets/MushanW/GLOBE_V2) | Wang, Song and Jha, from Mozilla Common Voice | CC0 |
| [DEMAND](https://zenodo.org/records/1227121), rooms and noise | Thiemann, Ito and Vincent | CC BY 4.0 |

## Photos the photo reader learnt from

Thank you to everybody who photographed, sorted and shared. Tellyum is free and non-commercial. Some of these collections allow only that, and some state no licence; whoever wants to use the reader commercially must train it again without them.

| Collection | By | Licence as stated |
|---|---|---|
| Food Recognition Benchmark 2022 (AIcrowd, MyFoodRepo), [prepared](https://huggingface.co/datasets/zhiyingzou0202/food_recognition_2022_processed) by zhiyingzou0202 | AIcrowd and EPFL | no licence stated there |
| [Food121](https://huggingface.co/datasets/ItsNotRohit/Food121-224), which contains Food-101 | ItsNotRohit; Food-101 by Bossard, Guillaumin and Van Gool | MIT |
| [Enhanced Indian food classification](https://huggingface.co/datasets/SohlHealth/enhanced-indian-food-classification) | Sohl Health | CC BY 4.0 |
| [Multidish](https://huggingface.co/datasets/SohlHealth/sohl-multidish-yolo-dataset) | Sohl Health | MIT |
| [South Indian Food](https://www.kaggle.com/datasets/anushachintalapati/south-indian-food) | Anusha Chintalapati | MIT |
| [Indian Food Images Dataset](https://www.kaggle.com/datasets/ashishpadala/indian-food-images) | Ashish Padala | Apache 2.0 |
| [indian food vlm dataset](https://www.kaggle.com/datasets/patilketan03/indian-food-vlm-dataset) | Ketan Patil | CC BY 4.0 |
| [Indian Cooked Food Images Dataset](https://www.kaggle.com/datasets/ps2004/food-dataset) | Pragya | no licence stated |
| [Indian Dishes and Fruits(80 classes)](https://www.kaggle.com/datasets/darkwanderor/indian-dishes-and-fruits80-classes) | Darkwanderor | no licence stated |
| [Bengali_food_58](https://www.kaggle.com/datasets/wasiffuad/bengali-food-58) | Wasif Fuad | no licence stated |
| [DeshiFoodBD](https://www.kaggle.com/datasets/shaidurpranto/deshifoodbd) | Shaidur Pranto | CC BY 4.0 |
| [Tray-food](https://www.kaggle.com/datasets/luongnhatminh/trayfood) | Luong Nhat Minh | no licence stated |
| [FoodTrayDL](https://www.kaggle.com/datasets/tommyngx/foodtraydl) | Tommy NgX | CC0 |
| [Indian Food Images (2026)](https://www.kaggle.com/datasets/kashyap077/indian-food-images-for-model-fine-tuning-2026) | KASHYAP | CC BY-NC-SA 4.0 |
| [FoodSight-100-Dataset](https://www.kaggle.com/datasets/maestros231/foodsight-100-dataset) | Maestros231 | CC BY 4.0 |
| [Indian Food 16](https://www.kaggle.com/datasets/aryan401/indian-food-16) | Aryan Garg | Apache 2.0 |
| [Food Image Dataset](https://www.kaggle.com/datasets/josephvettom/food-image-dataset) | Joseph Jose Vettom | CC BY-SA 4.0 |
| [FoodBD A Polygon-Annotated Meal Image Dataset](https://www.kaggle.com/datasets/mirzaashifmugdho/foodbd-a-polygon-annotated-meal-image-dataset) | Mirza Ashif (Mugdho) | CC BY-SA 4.0 |
| [food20 dataset(indian food)](https://www.kaggle.com/datasets/cdart99/food20dataset) | batman | CC0 |
| [Indian Food Image Dataset](https://www.kaggle.com/datasets/bhavikjikadara/indian-food-image-dataset) | Bhavik Jikadara | CC BY 4.0 |
| [The-massive-Indian-Food-Dataset](https://www.kaggle.com/datasets/anshulmehtakaggl/themassiveindianfooddataset) | Anshul Mehta | CC0 |
| [Indian-Sweets-and-Savouries-Classification](https://www.kaggle.com/datasets/chidvilaskumkapalla/indian-sweets-and-savouries-classification) | chidvilas kumkapalla | MIT |
| [Indian Food Images (12 different Dishes)](https://www.kaggle.com/datasets/deeprodge/indian-food-images-12-different-dishes) | Deep Rodge | no licence stated |
| [Indian Food Dataset - Cleaned](https://www.kaggle.com/datasets/dipanshukalra/food-dataset-cleaned) | Dipanshu Kalra | no licence stated |
| [5000 Indian Cuisines Dataset(with images)](https://www.kaggle.com/datasets/campusx/5000-indian-cuisines-datasetwith-images) | CampusX | CC0 |
| [Parikar (Nepali Food)](https://www.kaggle.com/datasets/aaravsubedi/parikar-nepali-food) | Aarav Subedi | CC0 |
| [Indian Food and Its Recipes Dataset (With Images)](https://www.kaggle.com/datasets/kishanpahadiya/indian-food-and-its-recipes-dataset-with-images) | KishanPahadiya | CC0 |
| Wikimedia Commons, single photos | the photographers in [eyes/credits.tsv](eyes/credits.tsv) | free licences, named there for each photo |

The full licence texts, with the notices of everything inside ONNX Runtime, are in licences/all-texts.txt and in the app under Licences, Full texts.
