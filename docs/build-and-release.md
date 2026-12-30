# Build, test, release

## Build
JDK 21, Gradle 9.9.4, Android SDK 37.1 with NDK 28.2.13676358 and CMake 3.31.6. Open the folder in Android Studio, or:

```
gradle :core:test                                   # nutrition, sentences, plans, encryption, sync
gradle :app:testDebugUnitTest
gradle :app:assembleDebug -Pabis=x86_64             # for an emulator
gradle :app:assembleDebug                           # for a phone (arm64-v8a)
```
The first build compiles llama.cpp and whisper.cpp and takes several minutes. The AI and voice models are not part of the app; it downloads them when asked and checks every byte against a fixed SHA-256.

**Accounts in your own build** need a free Firebase project of your own with e-mail sign-in and Firestore. Put the rules from `cloud/firestore.rules` into it and build with `-PcloudProject=… -PcloudKey=…`. Both only name the project; they are not secrets. Without them the app hides accounts and offers the backup file.

## Tests
Everything runs on GitHub Actions; no phone or emulator is needed at home.

| Workflow | What it does |
|---|---|
| **Check** (`ci.yml`) | Core tests with Google's emulator of sign-in and database, the C++ engines, voices and photo reader with their real files, and the app on virtual phones: normal, small and old, very large letters in the dark, Tamil, a lost phone restored on a second one |
| **Part** (`part.yml`) | The same for one branch and chosen test classes: `gh workflow run part.yml --ref <branch> -f class=JourneyTest -f small=true -f font=2.0` |
| **Release build** | Signs the app, then a robot walks through the finished file on a virtual phone with real downloads |
| **Pages** | Puts `site/` online |

What a virtual phone cannot show (a real camera, a real microphone, battery over days) is listed at the end of the [log](devlog.md).

## Release
1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and write the log.
2. All jobs of *Check* green on that commit.
3. Run *Release build*. It needs two repository secrets: `SIGNING_KEY`, a PKCS#12 file in Base64 with the alias `tellyum`, and `SIGNING_PASSWORD`. Keep a copy of both in a safe place: without them no update can be installed over an earlier version.
4. Publish exactly the files it made, with their checksums. The website always links the newest release.

To check a download: `certutil -hashfile tellyum.apk SHA256` on Windows or `sha256sum tellyum.apk`, and compare with `checksums.txt` of the release.
