# Helping with Tellyum

Everybody who eats can help. You do not have to write code.

## Without code
- **A dish is missing or its name is wrong.** Open an issue with the name as you say it at home, in any spelling, and what is in it.
- **The numbers look wrong.** Say which food, what the app shows, and where a better value is written. A table or a packet counts, a guess does not.
- **The Tamil sounds odd.** The Tamil texts have not been read by a native editor yet. Tell us the sentence and how you would say it.
- **Something broke.** Say what you touched, what happened, and your Android version.

Issues are public. Please leave out your diary, your photos, your health and your name.

## With code
1. Build it: [docs/build-and-release.md](docs/build-and-release.md). No key and no account is needed.
2. Read [the decisions](docs/08-decisions.md) first if you want to change how something works. They say what was tried and why it lost.
3. Keep a pull request to one thing, and add a test that fails without it.
4. Every text on the screen exists in English and Tamil: `tr("...", "...")`. If you do not know Tamil, say so in the pull request.

What will not be merged: advertising, trackers, statistics about people, anything that sends a diary, a photo or a voice to a server, and numbers without a source.

## How we talk
Be kind and talk about the matter, not the person. What people eat, weigh or believe is never a joke here. Whoever cannot keep to that will be asked to leave.
