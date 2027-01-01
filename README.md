# Tellyum

Tell it what you ate, and the leaf fills. A food diary for Android with South Indian food at its heart, in English and Tamil. It works without internet, understands sentences, photos and speech on the phone itself, and never sends your diary anywhere that somebody else could read it.

**[Download](https://github.com/vikramma27/tellyum/releases/latest/download/tellyum.apk)** · [Website](https://vikramma27.github.io/tellyum/) · [Guide](docs/guide.md) · [All documents](docs/README.md) · [What changed](docs/devlog.md)

<table>
<tr><td align="center"><img src="docs/pictures/today.webp" width="200" alt="What you ate, on a leaf"><br><sub>What you ate, on a leaf</sub></td><td align="center"><img src="docs/pictures/say.webp" width="200" alt="Say it"><br><sub>Say it</sub></td><td align="center"><img src="docs/pictures/photo.webp" width="200" alt="Or photograph it"><br><sub>Or photograph it</sub></td><td align="center"><img src="docs/pictures/plate.webp" width="200" alt="Plan and plate"><br><sub>Plan and plate</sub></td></tr>
<tr><td align="center"><img src="docs/pictures/week.webp" width="200" alt="The week ahead"><br><sub>The week ahead</sub></td><td align="center"><img src="docs/pictures/recipe.webp" width="200" alt="Tell a recipe"><br><sub>Tell a recipe</sub></td><td align="center"><img src="docs/pictures/steps.webp" width="200" alt="Steps"><br><sub>Steps</sub></td><td align="center"><img src="docs/pictures/medicines.webp" width="200" alt="Medicines"><br><sub>Medicines</sub></td></tr>
</table>

Pictures from the app's own tests with an invented person. All of it is [in Tamil too](docs/pictures/tamil.webp).

## What it does

| | |
|---|---|
| **Say it** | "3 idlis with sambar", "rendu dosai", "அரை தட்டு பிரியாணி". English, Tamil and the mix, typed or spoken |
| **Talk with it** | Live talk: it listens, answers aloud and listens again, without a button for every sentence. Interrupt it, or show it your plate |
| **Photograph it** | One photo of a full plate becomes a list, each food by itself, counted, then *Is this right?* |
| **Change it** | Every entry stays editable. "No, two vadas" is enough |
| **Follow a plan** | The PDF from your dietitian becomes your day. Meals can be swapped, halved, moved, skipped. See the week ahead, and plan beside plate |
| **Tell a recipe** | Talk while you cook; it keeps the pot and does the sums |
| **Walk** | Steps from the phone's own counter, together with what you ate |
| **Be reminded** | Meals, water, weigh-in, medicines, and what to take along when you leave home |
| **Ask** | "What did I eat last Thursday?" |

## What it promises

- **Yours.** The diary lives on the phone. Photos and speech are understood there and never sent. No ads, trackers or statistics.
- **Honest numbers.** Nutrition is calculated from public tables, never invented by the AI. An estimate is marked, an unknown value is called unknown.
- **You decide.** What the app understood is shown first and saved only after your yes.
- **Safe to lose the phone.** Optional sync is sealed on the phone with a key made from twelve words; or keep a locked backup file, without any account. [How that works](docs/privacy-and-recovery.md)

## Get it

**[Download the newest version](https://github.com/vikramma27/tellyum/releases/latest/download/tellyum.apk)** for Android 9 or newer, 64-bit. The phone asks once whether this installation is allowed, because it does not come from the Play Store. After that, [new versions come inside the app](docs/13-updates.md), by themselves if you like, and keep everything. **To check the file yourself:** `apksigner verify --print-certs tellyum.apk` has to show this SHA-256 of the certificate:

`830a8339068cc7d5b700a337e89b3d0b476ad78129fa671ed5c507d510b9d8e2`

The app is complete without the AI; hearing, voices, the photo reader and the question helper are optional downloads inside it.

| Download | Size | Recommended memory |
|---|---|---|
| The app itself | 62 MB | |
| Photo reader | 124 MB | 3 GB |
| Looks closer: a second look where the photo reader is unsure | 322 MB | 4 GB, processor of about 2018 or newer |
| Hears English | 33 MB | 3 GB, processor of about 2018 or newer |
| Hears Tamil, also with some English in between | 39 MB (138 MB on older processors) | 3 GB |
| Speaks Indian English / Tamil | 91 / 91 MB | 3 GB |
| Question helper | 533 MB | 4 GB, processor of about 2018 or newer |

How fast they are on real phones is not measured yet, so no speed is promised.

## How well it works

Measured on things the app had never seen. Method, all numbers and the limits: [AI](docs/06-ai.md), [Photos](docs/12-photos.md).

| | Right |
|---|---|
| Foods in everyday sentences, typed (English, Tamil, mixed) | 96 % |
| Foods in spoken Tamil sentences, quiet / with kitchen noise | 94 / 94 % |
| Foods in spoken English sentences, quiet / with kitchen noise | 85 / 83 % |
| Foods in spoken Tamil with English in between, quiet / with noise | 54 / 52 % |
| Whole spoken meals with nothing wrong: Tamil / English / mixed, quiet | 84 / 60 / 21 % |
| Food names known or offered, sealed list by somebody else | 97 % |
| Foods on photos of whole plates, sealed exam, version 1.2.0: named at once | 83 % |
| The same, right name at once or one touch away | 95 % |

The spoken sentences came from computer voices, not from people in a kitchen. Since 1.3.0 the photo reader lists fewer foods that are not there and, in return, names fewer at once: on our practice plates 73 % instead of 80 %, with 46 wrong foods instead of 88. The exam has not been repeated since. No photo shows how much oil is in a curry, so the app always asks before it saves.

It knows 2,244 dishes and ingredients by hand, in English and Tamil, with values and household portions, and 180,000 plain foods and packets behind them.

## What it asks for, and why

Nothing is asked at the start. Each permission is asked for when you first use the thing that needs it, and the app goes on without it.

| Permission | For |
|---|---|
| Microphone | Speaking instead of typing. The sound is turned into words on the phone and forgotten |
| Camera | Photographing a plate, and showing it in live talk |
| Notifications, exact alarms | Reminders |
| Location, also in the background | Only if you want to be reminded what to take along when you leave home. It stays on the phone |
| Physical activity | Counting steps |
| Installing apps | Its own updates, each checked for size, checksum and signature |
| Internet | Downloads you choose, packets with a barcode, updates, and the optional sealed sync. Never photos, never speech |

## How it is built

Made by one person together with Claude, an AI by Anthropic, which wrote most of the code. The tests, the measurements and the decisions are all here, so that nobody has to take our word for it.


```mermaid
flowchart LR
  S[Sentence] --> R["Written rules (:core)"]
  V[Speech] --> E["Hearing, on the phone"] --> R
  P[Photo] --> F["Finder and recogniser, on the phone"] --> Y
  R --> Y{{Your yes}}
  Y --> D[(Diary on the phone)]
  L[(Food list)] --> R
  L --> F
  D --> T[Totals, plan and plate, trends, reminders]
  D -. "sealed, only if you want" .-> C[(Sync or backup file)]
```

## Where things are

| Folder | What |
|---|---|
| `core` | Food list, calculations, sentence reading, checks on AI replies, encryption, sync. Plain Kotlin |
| `runtime` | llama.cpp and whisper.cpp on the phone |
| `voice` | Natural speech: Tamil, Indian English, American English |
| `app` | Screens, storage, reminders, downloads |
| `food` | How the food list is made and checked |
| `art` | How the dishes are drawn |
| `bench` | How the AI and hearing models are measured |
| `eyes` | How the photo reader is trained and measured |
| `site` | The landing page |
| `cloud` | Access rules of the online database |
| `docs` | [Guide, design, measurements, security, decisions](docs/README.md) |

To build, test or release it yourself: [docs/build-and-release.md](docs/build-and-release.md). To help: [CONTRIBUTING.md](CONTRIBUTING.md).

Tellyum gives general information and is no medical advice.

## Licence

The code is under the [Apache License 2.0](LICENSE): use it, change it, share it, also commercially, and keep the notices. The trained photo reader is **not** part of that. It learnt from photos that are partly for non-commercial use only, so it has [its own, non-commercial terms](PHOTO-READER-LICENSE.md). Food tables, voices, fonts and libraries by others keep their licences: [NOTICES.md](NOTICES.md).
