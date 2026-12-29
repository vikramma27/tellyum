# Tellyum

Tell it what you ate, and the leaf fills. A food diary for Android with South Indian food at its heart, in English and Tamil. It works without internet, understands sentences, photos and speech on the phone itself, and never sends your diary anywhere that somebody else could read it.

- **Yours:** the diary lives on the phone. No ads, no trackers, no statistics.
- **Honest numbers:** nutrition is calculated from public tables, never invented by the AI. Unknown values are called unknown.
- **You decide:** what the AI understands is shown first and saved only after your yes.
- **Your diet plan inside:** give it the PDF from your dietitian; it becomes the day, and older plans stay to look back on.
- **Safe to lose the phone:** optional sync is encrypted on the phone with a key made from twelve words, or keep an encrypted backup file.

## Build it

You need JDK 21, Gradle 9.9.4, and the Android SDK 37.1 with NDK 28.2.13676358 and CMake 3.31.6. Open the folder in Android Studio, or:

```
gradle :core:test                                   # nutrition, sentences, encryption, sync
gradle :app:testDebugUnitTest
gradle :app:assembleDebug -Pabis=x86_64             # for an emulator
gradle :app:assembleDebug                           # for a phone (arm64-v8a)
```

The first build compiles llama.cpp and whisper.cpp and takes several minutes. The AI and voice models are not part of the app; it downloads them when asked and checks every byte.

### Accounts

Accounts and sync need a free Firebase project of your own, with e-mail sign-in and Firestore. Put the rules from `cloud/firestore.rules` into it, then build with `-PcloudProject=… -PcloudKey=…`. Both values only name the project; they are not secrets. Without them the app hides accounts and offers the encrypted backup file.

### Release

The workflow *Release build* needs two repository secrets: `SIGNING_KEY`, a PKCS#12 file in Base64 with the alias `tellyum`, and `SIGNING_PASSWORD`. Keep a copy of both in a safe place: without them no update can ever be installed over an earlier version.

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
| `site` | The landing page |
| `cloud` | Access rules of the online database |
| `docs` | Product, design, security, decisions |

Tellyum gives general information and is no medical advice. Third-party work is listed in [NOTICES.md](NOTICES.md).
