# Build, test, release

## Build
JDK 21, Gradle 9.9.4, Android SDK 37.1 with NDK 28.2.13676358 and CMake 3.31.6, git, and Rust through rustup (it fetches the version in `runtime/src/main/rust/rust-toolchain.toml` by itself; TinyASR, the small listener, is written in it). Open the folder in Android Studio, or:

```
gradle :core:test                                   # nutrition, sentences, plans, encryption, sync
gradle :app:testDebugUnitTest
gradle :app:assembleDebug -Pabis=x86_64             # for an emulator
gradle :app:assembleDebug                           # for a phone (arm64-v8a)
```
The first build compiles llama.cpp and whisper.cpp and takes several minutes. The AI and voice models are not part of the app; it downloads them when asked and checks every byte against a fixed SHA-256.

**Accounts in your own build** need a free Firebase project of your own with e-mail sign-in and Firestore. Put the rules from `cloud/firestore.rules` into it and build with `-PcloudProject=… -PcloudKey=…`. Both only name the project; they are not secrets. Without them the app hides accounts and offers the backup file.

**If you publish a version of your own,** give it another `applicationId`, name and key, and tell it where its updates are: `-PreleasesAt=https://github.com/you/yours/releases/`, or `-PreleasesAt=` for none. Otherwise it asks this repository, and Android refuses what it finds because the key differs.

## Tests
Everything runs on GitHub Actions; no phone or emulator is needed at home.

| Workflow | What it does |
|---|---|
| **Check** (`ci.yml`) | Core tests with Google's emulator of sign-in and database, the C++ engines, voices and photo reader with their real files, and the app on virtual phones: normal, small and old, very large letters in the dark, Tamil, a lost phone restored on a second one |
| **Part** (`part.yml`) | The same for one branch and chosen test classes: `gh workflow run part.yml --ref <branch> -f class=JourneyTest -f small=true -f font=2.0` |
| **Updating** (`selfupdate.yml`, part of Check) | The app replaces itself on three virtual phones; see [13 Updates](13-updates.md) |
| **Release build** (`release.yml`) | After a green Check on `main`: signs the app, a robot walks through the finished file, lays it over the published version, and publishes it if the version is new |
| **Pages** | Puts `site/` online |

What a virtual phone cannot show (a real camera, a real microphone, battery over days) is listed at the end of the [log](devlog.md).

## Release
**A new version on `main` publishes itself.**

1. In `app/build.gradle.kts` raise both parts of `val version = 5 to "1.4.0"`: the counter always by one, the name as you like.
2. Write `releases/<name>/notes.md` (the text on GitHub) and `releases/<name>/news.json` (a few short lines for the app, the same number in English and Tamil).
3. Write the log and push to `main`.

*Check* then runs everything. If all of it is green and this version is not published yet, *Release build* signs the app, checks that it is the right key and version, walks through it, lays it over the version people have, and only then publishes. Phones find it within a day. If anything fails, nothing is published. A push without a new version number publishes nothing.

To try the release without publishing: `gh workflow run release.yml --ref <branch>`.

It needs two repository secrets: `SIGNING_KEY`, a PKCS#12 file in Base64 with the alias `tellyum`, and `SIGNING_PASSWORD`. Keep a copy of both in a safe place: without them no update can be installed over an earlier version. **A published version cannot be called back** from phones that have it; to correct one, publish a higher one.

To check a download: `certutil -hashfile tellyum.apk SHA256` on Windows or `sha256sum tellyum.apk`, and compare with `checksums.txt` of the release.
