# 8. Decisions on the brief's 17 open points

Each: options, evidence, for, against, licence, performance, cost, **choice**. Looked up on 29 December 2026.

**1. Name.** Chosen by the owner on 29 Dec 2026: **Tellyum** (tell + yum: you tell it what you ate). It replaces the working name Platelore, which was not catchy. *Alternatives offered:* Chompanion, Nomsense, Munchleaf. *Evidence:* no app of that exact name in Google Play or the App Store search, and nothing in a web search; nearest is Tellum, a chat app. *Limit:* this was not a trademark search; one is needed before selling under the name.

**2. Identity and icon.** Ring dashboard, mascot, banana leaf. *Evidence:* rings are what nearly every tracker shows. *For the leaf:* it shows real data and belongs to the food. *Against:* needs about 60 dish pictures. *Licence:* all rendered by this project's own code. *Performance:* finished pictures, about 1–2 MB. *Cost:* none. → **The leaf**

**3. Theme and navigation.** Chat-first, dashboard-first, five places. *Evidence:* the brief forbids a chat-only app. *Against five:* the middle button must earn its place. → **Today, Diary, Tell, Kitchen, You; light and dark**

**4. Model and engine.** LiteRT-LM, MediaPipe, ONNX Runtime, llama.cpp; Qwen3.5-0.8B, VisionPsy-Nano-460M-Flash. *Evidence:* the official LiteRT-LM conversion of Qwen3.5-0.8B lists no picture support; llama.cpp runs text and pictures from published GGUF files and can force a JSON grammar. *Against:* C++ to build; processor only. *Licence:* MIT engine, Apache-2.0 models. *Performance:* about 0.7 GB storage, measured by the benchmark. *Cost:* none; the files come from Hugging Face. → **llama.cpp + Qwen3.5-0.8B, confirmed or changed by the benchmark**

**5. Speech to text.** Android's recogniser, sherpa-onnx, whisper.cpp, Vosk, TinyASR, IndicConformer. *Evidence:* Android's may go online; TinyASR was GPL-3.0 until 29 December 2026 and is Apache-2.0 since (measured on 31 December: level in English, worse in Tamil, so not taken then; taught further on food talk it passed for both languages on 1 January and took over; document 6); IndicConformer Tamil is MIT, 138 MB, Tamil only; whisper.cpp also runs a Whisper-small trained further on Tamil (Apache-2.0, 190 MB). *For whisper.cpp:* MIT, shares its engine with the main AI, has voice detection built in, one engine for both languages. *Against:* small models are weak in mixed speech. *Performance:* base 60 MB for English, Tamil-trained small 190 MB. *Cost:* none. → **whisper.cpp with base for English. For Tamil, changed on 30 December: IndicConformer in ONNX Runtime with the app's own knowledge of food words, 17–18 % wrong words instead of 26–31 % and 52 MB smaller (document 6)** *On 1 January 2027 TinyASR was built in, switched off: English and mixed speech go to it, Tamil stays, once it has passed the rules (document 6).*

**6. Spoken replies.** *Changed on 29 December after the owner's objection: the phone's own voices would sound flat, and the brief puts natural voice first.*
| Candidate | Tamil | Size | Licence | Verdict |
|---|---|---|---|---|
| Maya2 Native | yes, 20 voices | 2.5 billion parameters, over 2 GB even compressed | Apache-2.0 | Three times the main AI; not for a phone. Best if ever a tablet or home server version is made |
| Supertonic-3 | no | 398 MB | OpenRAIL-M | Good English, no Tamil, large |
| Kokoro | no | 327 MB | Apache-2.0 | Good English, needs GPL phonemes in the usual setup |
| KittenTTS 2 Mini | no | 48–83 MB | Apache-2.0 | American English, as a choice |
| **Indic Tiny TTS Indian English** | no | 91 MB, 37 MB beside the Tamil one | CC-BY-4.0 | **English**, picked by ear by the owner; about 13 times less computing than Kitten |
| **Indic Tiny TTS Tamil** | yes, woman and man | 91 MB | CC-BY-4.0 | **Tamil**; fewest recognition errors of the small open Tamil voices in its publisher's test |
| Kuyil 5M | yes | 20 MB | CC-BY-4.0 | Reserve for small phones |
| ADA-TTS 28M | yes | 114 MB per language | CC-BY-4.0 | Reserve; simplest to run |
| Phone's own voices | mostly | 0 | n/a | Fallback only, when no voice is downloaded |

*Against:* one more engine in the app (ONNX Runtime, MIT). Replies are spoken sentence by sentence while the AI is still writing. How natural they sound is for ears to judge: samples were given to the owner, who chose. → **Indic Tiny TTS for Tamil and Indian English, KittenTTS 2 Mini as a choice; all optional downloads**

**7. Food data.** ICMR-NIN tables, Open Food Facts, USDA. *Evidence:* the NIN book forbids electronic reproduction in a product without written permission; Open Food Facts is ODbL (share-alike). *USDA:* public domain. *Against:* no Indian dishes, so they are calculated from written recipes. → **USDA + own recipes**

**8. Backend.** Supabase, Cloudflare, self-hosted, Firebase. *Evidence:* Supabase pauses free projects after a week without use and its built-in mail reaches only team members; Cloudflare needs a domain for mail and a card for R2; self-hosting needs a machine that never sleeps. Firebase's free plan includes sign-in, verification and reset mails and a database. *Against:* Google sees mail addresses and traffic; not in the brief's list, so named here openly. *Licence:* Google's terms; plain web requests, no Google library in the app. → **Firebase, behind a `Remote` interface**

**9. Storage and real cost.** *Evidence:* free plan about 1 GiB stored, 50,000 reads and 20,000 writes a day (Google's pages disagree on the newest write figure). *Estimate:* 15 records a day of about 1 KB is about 5 MB per person and year, so storage fits roughly 200 person-years and writes about 1,000 active people. *Cost:* 0 until then; afterwards either a paid plan or closed sign-ups. File backup stays free for ever. → **Free plan, limit stated**

**10. Recovery words.** Password-derived key, 64-digit key, 12 words, key with Google. *For words:* people can write them down; 128 bits. *Against:* can be lost, hence repeated reminders and new words from any working phone. → **12 words, three checked back**

**11. Conversations in the backup.** *For:* continuity. *Against:* most private, least useful once memory exists. → **Off by default, one switch**

**12. Photos in the backup.** *Against:* 200 KB each would fill the free plan. → **Never online; optional in the backup file**

**13. Size of the first food list.** 100, 330, 8,000 (all of USDA). *Evidence:* thousands of American entries bury the right answer. → **1,503 chosen foods (first plan: 330; the owner asked for a much wider range), plus own foods, recipes and scanned labels**

**7a. Packets by barcode (1.3.0).** Decision 7 keeps Open Food Facts out of the app because its licence passes on to a database it is mixed into. Asking for one packet at a time is something else: nothing of it is shipped, each packet stays a record of its own with its source beside it. *For:* it knows Indian packets with pictures (Lay's, Parle-G, Maggi and Amul were tried). *Against:* anybody can write in it, one of five packets tried had an energy that contradicted its own other values, and many lack the number of pieces. *Therefore:* energy is checked against protein, carbs and fat, the person is asked once for the number of pieces, and what is suggested is one piece or a small helping, never the packet. → **Live lookup, only the number is sent**

**7b. Water speaks up without being asked (1.3.0).** *For:* the owner missed it, and a switch nobody finds helps nobody. *Against:* unasked messages annoy. → **On by itself, after Android's permission; it follows the pace of the day, has its own quiet channel, stops after three unanswered messages and after three such days asks once a day. Who declined the permission sees on the first page what is missing and the way back; "Not now" is kept for a week, then for a month**

**13a. A big list behind it (after 1.0.0).** The owner wants 100,000 and more, and never "I don't know this". *Sources looked at:* Open Food Facts (ODbL, share-alike) and the Indian tables (no permission) stay out; USDA FoodData Central is public domain. *Against:* 440,000 American packets bury "idli", need memory old phones lack, and some have wrong labels. → **180,000 plain foods and packets in a file of its own, read on the disk, always after the hand-made list; one word alone never means a packet; rows whose numbers do not fit together are left out**

**14. First release.** → **Everything in the brief except the items marked "planned" in document 1**

**15. Oldest Android.** 24, 26, 28, 31. *For 28:* modern Keystore, image decoding and 64-bit are normal. *Against:* leaves out a few percent. AI additionally needs 64-bit and about 4 GB. → **Android 9 (API 28)**

**17. ONNX Runtime 1.28.0, not newer.** From 1.29 on the Android library starts by itself with the app and reports usage to Microsoft. That breaks the promise that nobody watches. → **1.28.0; the release build refuses any file that names such an address**

**16. Targets.** *Reference:* 6 GB mid-range phone. Cold start < 1.2 s, Today < 300 ms, food search < 50 ms, saving < 100 ms, first model word < 4 s, photo < 25 s, peak memory with model < 1.6 GB. These are goals; nothing is claimed until measured on phones. → **As listed**

**17. Tamil interface.** *Evidence:* the brief ranks Tamil second. *Against:* needs native review. → **Included, switchable in the app**

**Voices, chosen by ear by the owner:** Tamil "female" and Indian English "female" of Indic Tiny TTS are the defaults. The male ones and eleven American voices (Kitten TTS 2 Mini) can be chosen under Settings, Choose a voice, where each can be heard before any download. Both default voices are CC BY 4.0 like the recordings they learned from; the source of the English recordings does not document the speakers' consent to a voice model.

**Diet plans are read by rules, not by the AI.** *For the model:* no code per layout. *Against:* the measured model invents foods, and a plan for somebody unwell must come out word for word. → **A reader that looks at the geometry of the page; the person checks before it counts** (document 10)

**The original PDF stays on the phone.** *For syncing it:* there after a lost phone. *Against:* large, and more private than anything else. → **Only what was read is synced, sealed like the rest**

**Exact alarms are asked for, not taken.** *Evidence:* `USE_EXACT_ALARM` comes without asking, but the Play Store keeps it for alarm clocks and calendars. *Against asking:* one more step; without it Android may be up to an hour late. → **`SCHEDULE_EXACT_ALARM`; reminders also work without it, only less punctual**

**Home and work are learnt from rare, cheap looks.** *For geofences:* prompt. *Against:* they need Google Play services. *For satellites:* precise. *Against:* battery. → **`LocationManager`, at most every 20 minutes, only when the phone is awake anyway; satellites only while somebody waits after touching "I am at home now"; typed times count more than learnt ones**

**A day without a tick is not called missed.** Nobody knows what happened. → **"I have no tick" until the person said it was missed; the app never says what to do about it**

**Steps: the phone's own chip, looked at now and then.** *Against Health Connect and Google's recording service:* another app or Google Play services. *Against a permanent service:* a lasting notification and battery. *For looking:* the chip counts while the app is closed, and it is how this owner's messenger does it. *Limit:* some phones give a resting app no number; then the steps between two looks are spread evenly over their time, and only a real phone shows how often. → **`TYPE_STEP_COUNTER`, a look each quarter of an hour with an alarm that wakes no sleeping phone** (document 11)

**Several phones: the one that counted most speaks for the day.** *Against adding up:* phones carried together would count each step twice. *Limit:* whoever changes phones in the middle of a day gets too few. → **Too few now and then rather than twice**

**Walking adds room only beyond what the goal already holds.** The energy goal is resting need times an activity level, and that level already means some walking. → **2,500, 5,000, 7,500 or 10,000 steps by level are taken as included; a switch turns the rest off**

**A photo is read by two small models, not by one large one.** *For the large one* (MiniCPM-V, 1.6 GB): one question, many foods, tried first and kept as the mark to beat. *Against:* the download, the memory and the wait. *For two:* a finder that only knows "here is one food" and a recogniser whose list has a row for every food of the app; each can be taught and measured by itself. → **Finder and recogniser**; the numbers of both ways stand in document 12

**An unsure name gets a second look by a small model.** *For a larger model instead of our reader:* one thing to keep. *Against:* what fits a phone names fewer foods and invents more. *For a second look:* 7 more places of 100 right, and it can only choose among the recogniser's own names. *Against:* 322 MB and more waiting. → **LFM2.5-VL 450M as a separate, optional download** (document 12). Its licence is free below 10 million dollars of yearly revenue

**Live talk is several small models in a row, not one that hears, sees and speaks.** *For one model* (MiniCPM-o and its small relatives): one download, quicker turns. *Against:* the small ones that were measured on plates know food less well than our reader, how well they hear and speak Tamil was not measured, and the strong one needs more memory than many phones have. → **Listen, think, look and speak by the parts that are there already**; any of them can be replaced alone

**Photos for teaching include sets for non-commercial use only.** *For:* they hold many of the Indian dishes that free sets lack, and the app is free and not sold. *Against:* the recogniser may not be sold. → **Used and credited in NOTICES; it must be taught again without them before Tellyum is ever sold**

**The test photos stay out of teaching.** Pictures of the test photographers, the test plates and a sealed exam are compared by content, not only by file name, with everything that is learnt from. → **Measured on what the models never saw**
