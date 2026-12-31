# 13. Updates inside the app

Tellyum does not come from the Play Store, so it brings its own new versions. They are the [releases](https://github.com/vikramma27/tellyum/releases) of this repository.

## What a person sees

<img src="pictures/update.webp" width="640" alt="A card on Today, the page about the new version, and the news after it">

From the test, where the versions have invented numbers.

| Moment | What happens |
|---|---|
| Once a day, and when the app is opened after half a day | It looks for a newer release |
| There is one | A card on Today, a line under You, and one quiet message if the app was closed |
| **Update now** | The file loads and can be stopped; on mobile data the app asks first. A broken line goes on where it stopped |
| The first time | Android asks whether Tellyum may install its own versions. Turn it on, come back, and it goes on by itself |
| Installing | The app closes for a moment. A message says when it is ready, and Today shows what is new |

Under **You, About, Updates** (also in Settings) there are three switches:

- **Look for new versions**, on at first.
- **Install by itself**, off at first. On Android 12 and newer the new version installs without a question, two minutes after the app was left, and never while a medicine reminder waits for an answer. Older Android always asks; there the file is loaded ahead.
- **Also with mobile data**, off at first.

**Install this version again** on the same page repairs an installation without touching the diary.

## What happens to the data

| Case | The diary |
|---|---|
| Update, or the same version again | Stays. Android replaces the program, not the data |
| The new version cannot open it | Before each update the app copies the database under its write lock. The page that then comes up offers this copy, and still offers newer versions. The copy goes after a week, and at once with "Delete everything" |
| Uninstalled, "Keep app data" chosen (Android 10 and newer) | Comes back with the next installation |
| Uninstalled without that, or a new phone | Comes back from the [account or the backup file](privacy-and-recovery.md) only |

Alarms, the step counter and unanswered medicines are taken up again by the new version as soon as it is installed, without opening the app.

## What makes it safe

1. `update.json` lies beside each release: version, size, SHA-256, address, oldest Android, and the news in English and Tamil. Anything odd in it is refused, and so is any address outside this repository's releases.
2. The file must have exactly that size and sum.
3. It must be Tellyum, have the version it was announced with, and be signed with **the key the running version is signed with**. Somebody who took over the GitHub account, but not the key, could not get anything onto a phone.
4. Android checks the signature again, and refuses older versions.

GitHub sees an internet address and the word "Tellyum", not the phone or its owner. No list of users exists.

The code: [`Release.kt`](../core/src/main/kotlin/tellyum/core/Release.kt) (what is accepted), [`Updater.kt`](../app/src/main/kotlin/tellyum/app/Updater.kt) (looking, loading, installing), [`Update.kt`](../app/src/main/kotlin/tellyum/app/ui/Update.kt) (the pages).

## How a version gets out

Raise the version in `app/build.gradle.kts`, write `releases/<version>/notes.md` and `news.json`, push to `main`. See [Build, test, release](build-and-release.md#release). A push that does not raise the version reaches nobody.

## How it is tested

[`selfupdate.py`](../.github/selfupdate.py) lets the finished, shrunken app replace itself on virtual phones with Android 10, 14 and 16. A small server stands in for GitHub. On the way it meets no answer at all, a damaged file, a file signed by a stranger, and a line that breaks off in the middle. Then it is updated by hand, by itself, over itself, and after an uninstallation that kept the data; after each step the meals must still be there. Before every release the signed file is also laid over the version people really have.

## Limits

- Version 1.1.0 and older cannot update themselves: 1.2.0 has to be installed by hand, once.
- Some phones block apps from outside the Play Store, such as Samsung's "Auto Blocker". The app can only say so.
- Google is introducing a rule that apps on certified phones must come from a registered developer, also outside the Play Store. It began in four countries in September 2026 and is to reach the rest of the world from 2027. Unregistered apps then need a longer way through the settings. See [Android developer verification](https://developer.android.com/developer-verification).
