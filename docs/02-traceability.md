# 2. Requirement traceability

Status: **open**, **built** (code exists), **proven** (a named test or check shows it), **planned** (labelled so in the app).

| Req | Where | Proof | Status |
|---|---|---|---|
| A Onboarding, profile | app/onboarding | phone journey | open |
| B Account: sign up, in, out, verify, recover, delete | core/Firebase, app/account | core sync tests, phone journey | open |
| B Devices, sessions, export, restore | core/Sync, app/backup | core sync tests, phone journey | open |
| C Today | app/today | phone journey, screenshots | open |
| D Conversation, confirm, multi-turn | core/Parser, app/tell, runtime | parser tests, benchmark, phone journey | open |
| E Photo flow, 5 corrections | app/photo, runtime | benchmark, phone journey | open |
| F Food list, names, sources | food/, core/Foods | food/check.mjs, core tests | open |
| G Calculator | core/Nutrition | core tests | open |
| H Diary, 10 actions, day/week/month | app/diary | phone journey | open |
| I Memory, approval, evidence | core/Memory, app/memory | core tests, phone journey | open |
| J Targets, formulas explained | core/Targets, app/goals | core tests | open |
| K Water | app/water | phone journey | open |
| L Weight, trend | core/Insights, app/weight | core tests | open |
| M Activity | app/activity | phone journey | open |
| N Recipes, suggestions | core/Recipes, app/kitchen | core tests, phone journey | open |
| O Meal plan | app/kitchen | phone journey | open |
| P Grocery list | core/Grocery, app/kitchen | core tests | open |
| Q Barcode, label entry | app/scan | decoder test, phone journey | open |
| R Analytics | core/Insights, app/diary | core tests | open |
| S Voice, 8 steps | runtime, app/voice | recorded-speech test | open |
| T Reminders | app/reminders | phone test | open |
| U Settings, privacy | app/you | phone journey | open |
| 6.2 MultimodalAssistant | runtime | benchmark | open |
| 6.3 Checked proposals | core/Proposal | hostile-reply tests | open |
| 6.5 Downloads, checksums | app/models | phone test | open |
| 8 Entities | app/data | migration and round-trip tests | open |
| 9 Sync, sealing, restore | core/Sync, core/Seal | Firebase emulator tests | open |
| 10 33 screens, all states | app | screenshots, two reviews | open |
| 12 Licences | NOTICES.md | licence audit | open |
| 13 Performance | app/benchmark | on the phone itself | open |
| 14 Edge cases | all | edge tests | open |
