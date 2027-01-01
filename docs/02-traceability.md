# 2. Requirement traceability

Status: **built** (the code exists, no automatic check has shown it yet), **proven** (a named test in a green run shows it), **limited** (works, with the limit named here), **not measured**.

"Journey" means `app/src/androidTest/.../JourneyTest.kt`, run on virtual phones; "lost phone" means `LostPhoneTest.kt`, which really removes the app in between.

| Req | Where | Proof | Status |
|---|---|---|---|
| A Onboarding, profile | app/ui/Account.kt, You.kt | journey a, j | proven |
| B Account: sign up, in, out, recover, delete | core/Firebase.kt, app/data/Cloud.kt | SyncTest `aLostPhoneComesBack` against the Firebase emulator; lost phone | proven against the emulator; the live project exists since 30 December, its first real sign-up is still to be done by a person |
| B Devices, export, restore | core/Sync.kt, app/ui/Account.kt | SyncTest `backupFile`; journey g | proven |
| C Today | app/ui/Today.kt | journey b, d | proven |
| D Conversation, confirm, several turns | core/Parser.kt, app/ai/Companion.kt | ParserTest; journey b, h, i | proven for the written rules; the model's part is measured in 06 |
| E Photo flow, corrections | app/ai/Sight.kt, app/ai/Plates.kt, core/Plate.kt, app/ui/Tell.kt, eyes/ | PlateTest; PhotoTest (download, share, whole plate, odd pictures, log, learn) | limited to what [12](12-photos.md) measured |
| F Food list, names, sources | food/, core/Foods.kt | food/check.mjs; ParserTest `everyNameIsFound`, `theBriefsFoodsAreThere` | proven |
| G Calculator | core/Nutrition.kt | CoreTest `proportion`, `recipeWaterAndGaps`, `labels`, `badAmounts` | proven |
| H Diary, day, week, month | app/ui/Diary.kt | journey c, d, e | built |
| I Memory, approval, evidence | core/Memories.kt, app/ui/You.kt | CoreTest `memoryNeedsMoreThanOnce`; journey l | proven |
| J Targets, formulas explained | core/Targets.kt, app/ui/You.kt (Goals) | CoreTest `targets` | proven |
| K Water | app/ui/Diary.kt | journey e, i | built |
| L Weight, trend | core/Insights.kt, app/ui/Diary.kt | CoreTest `trend` | proven |
| M Activity | app/ui/Diary.kt | CoreTest `burn`; ParserTest | proven |
| N Recipes, suggestions | core/Insights.kt (Kitchen), app/ui/Kitchen.kt | CoreTest `kitchen`; journey d | proven |
| O Meal plan | app/ui/Kitchen.kt | journey e (opens) | built |
| P Grocery list | core/Insights.kt (Kitchen), app/ui/Kitchen.kt | CoreTest `kitchen`; journey e (opens) | proven |
| Q Barcode, label entry | app/ui/Tell.kt | CoreTest `labels` | built; camera reading was not tried on a real phone |
| R Analytics | core/Insights.kt, app/ui/Diary.kt | CoreTest `insights`; journey d | proven |
| S Voice, choice of voices | runtime, voice, app/ai/Sound.kt, Voices.kt, app/ui/You.kt (Voices) | voice tests with the real models; journey e (choice); benchmark (speech) | built; microphone and loudspeaker were not tried on a real phone |
| Owner: live talk, with a look at the plate | app/ai/LiveTalk.kt, app/ui/Live.kt, core/LiveWords.kt | LiveWordsTest; LiveTest, also on a small phone with large letters | built; talking over the app, echo, camera and speed were not tried on a real phone |
| Allergy warnings on every meal | core, app/ui/Tell.kt | core tests, PacketTest | proven on virtual phones |
| T Reminders | core/Nudges.kt, app/Reminders.kt | NudgesTest, NudgeWordsTest, NudgeTest | built |
| Owner: medicines, taken or missed, firmer on the third day | core/PillTalk.kt, app/PillChat.kt, app/ui/Pills.kt | PillTalkTest, NudgesTest, NudgeTest | built |
| Owner: before leaving home and work | core/Rhythm.kt, app/Places.kt, app/ui/Places.kt | RhythmTest, NudgeTest `d_beforeLeavingHome`, `e_homeAndWork` | built; learning on a real phone not proven |
| U Settings, privacy | app/ui/You.kt | journey e, f | built |
| 6.2 One interface for the model | runtime/Assistant.kt | benchmark | proven |
| 6.3 Checked proposals | core/Proposal.kt (Gate) | CoreTest `gate` | proven |
| 6.5 Downloads, checksums | app/ai/Models.kt | PhotoTest; the walk through the finished app downloads three models | proven |
| 8 Entities | core/Records.kt, app/data/Db.kt | SyncTest `everyKindOfRecordCanBeKept` | proven |
| 9 Sync, sealing, restore | core/Sync.kt, core/Seal.kt | SyncTest, 15 tests, against the Firebase emulator | proven |
| 10 Screens and states | app/ui | screenshots from each run, two reviews | built |
| Owner: diet plan PDFs, new and old | core/Plan*.kt, core/DietPlan.kt, app/data/PlanDesk.kt, app/ui/Diet.kt | PlanReaderTest, 13 tests with 858 invented plans; PlanTest a to d | built |
| Owner: weigh-in day chosen, Wednesday at first | app/Reminders.kt, app/ui/You.kt | PlanTest `e_weightDay` | built |
| Owner: plans that bend, week ahead, plan and plate, questions about past days | core/Plan*.kt, app/ui/Diet.kt, Week.kt, Compare.kt | PlanEdgeTest (98 listed cases with the other plan tests), WeekTest | proven on virtual phones |
| Owner: recipes told in one's own words | core/RecipeTeller.kt, app/ui/RecipeTalk.kt | RecipeTest and the core tests of [recipes](recipes.md) | proven on virtual phones; real speech through a microphone was not tried |
| Owner: steps, body shape, goal that follows the weeks | core/Walking.kt, app/ui/Steps.kt, [11](11-steps.md) | StepsTest | proven on virtual phones; never compared with steps really walked |
| Owner: logged meals can be changed later | app/ui/Diary.kt | journey c, PhotoTest | proven |
| 12 Licences | NOTICES.md, licences/ | licence audit | proven |
| 13 Performance | AI and voice page, *Test this phone* | none on a real phone | not measured |

## Edge cases of section 14
| Case | What happens | Proof |
|---|---|---|
| No internet | everything but downloads and sync works; sync waits | SyncTest `aLostAnswerDoublesNothing` |
| Expired sign-in | asks to sign in again, the diary stays | SyncTest `messagesOfRefusal` |
| Interrupted backup or restore | continues where it stopped, nothing doubles | SyncTest `randomOrdersAndFailuresEndEqual` |
| Corrupted backup | refused, the good copy stays | SyncTest `damagedOnlineCopyNeverReplacesAGoodOne`, `backupFile` |
| Recovery words missing | said plainly: nobody can open the online copy; the file is the other way | text in the app |
| Download fails, no room | reason shown, *Try again* | code only |
| Too little memory, old processor | said before or instead of loading | code only |
| Engine crashes the app | after two crashes in a row it rests until asked again | journey n |
| Picture cannot be read | said, another can be picked | code only |
| Food unknown or several fit | *I do not know …*, own food, *This is something else* | journey l |
| Wrong portion | steps, typed amount, units before saving and later | journey l |
| Same meal sent twice | the button works once, the card leaves at the first yes | code only |
| Two phones change the same thing | newest wins on both; removals travel | SyncTest `twoPhonesAgree`, `changedWhileSending` |
| Database cannot be opened | the file is kept, never deleted | journey k |
| Phone is full | the meal stays on its card and says why | journey m |
