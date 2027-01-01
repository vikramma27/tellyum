# 9. Roadmap
| Phase | Contents | Finished when |
|---|---|---|
| 0 | These documents, food list, artwork, benchmark | Documents written, benchmark run in CI |
| 1 | Core: list, parser, calculator, targets, memory, insights. App: all tracking screens | Usable with AI off; tests pass |
| 2 | Engine, downloads, assistant, photos | A real model logs a meal on the test phone |
| 3 | Voice in, spoken replies | A recorded sentence becomes a meal |
| 4 | Account, sealed sync, restore, devices, file backup | Two phones agree; a wiped phone gets everything back |
| 5 | Recipes, plan, grocery, barcode, reminders | Journeys pass |
| 6 | Two design reviews, bug hunt, security, licences, signed release | Acceptance list walked through on the release build |
| 7 | Version 1.1.0: whole plates from one photo, plans that bend, told recipes, medicines, places, steps, a larger food list | All tests green on every phone size; photos measured on unseen plates |
| 8 | Version 1.2.0: new versions come inside the app, and publish themselves from `main` | The finished app replaces itself on Android 10, 14 and 16 and loses nothing |

All compiling and phone tests run on GitHub Actions, never on the owner's laptop.

**State on 1 January 2027:** versions 1.0.0, 1.1.0, 1.2.0, 1.3.0 and 1.4.0 are released. What is still open stands at the end of [the log](devlog.md).
