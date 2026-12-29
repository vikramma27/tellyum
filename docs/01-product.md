# 1. Product interpretation and priorities

**Platelore** is a private food diary that you talk to. It knows South Indian food, does its thinking on the phone, and cannot be lost with the phone.
"Plate" + "lore": the app gathers the lore of your plate, meaning what you eat, how much, and when.

## What the brief really asks for
1. **Logging must be faster than typing into a table.** One sentence, one photo or one spoken line, then one confirmation.
2. **Numbers must be trustworthy.** A model may say *what* is on the plate; only the database and the calculator say *what it contains*. Every number shows its source and how sure it is.
3. **The history must survive.** Account, end-to-end encrypted sync, recovery phrase, and a file backup that works with no account at all.
4. **It must work with the network off**, and also with the AI off.

## Reference app (Journable), public information only
Chat-first logging of meals and exercise by text or photo, calories with macros and micronutrients, weight graph, water, weekly reports; subscription after a trial. Reviewers complain that the same food gets different values on different days, and about the subscription. Our answers: a fixed database gives the same food the same value every time, and there is no subscription. We take the idea of conversational logging, and none of its name, art, wording or layouts.

## Contradictions and gaps found in the brief, and how each is settled
| # | Conflict or gap | Settled as |
|---|---|---|
| 1 | "AI runs locally" vs "do not bundle weights": a fresh install has no AI | The app understands ordinary logging sentences with written rules from the first second. The model is an optional download. Each reply is marked as coming from app rules or from the AI. |
| 2 | "No paid services" vs "production backup" | Firebase's free plan, with its limits published in the app's docs. File backup needs no service at all. Costs beyond the free plan are the operator's and are never hidden (see decision 9). |
| 3 | "Password recovery" vs "end-to-end encryption" | They are separate. The password gets you into the account; the recovery phrase opens the data. Without phrase and without an old device, the data cannot be read by anybody, and the app says so before it matters. |
| 4 | "Natural voice first, Tamil" vs "free, light, redistributable" | Two small open voices, one per language, as optional downloads (decision 6). The phone's own voices are only the fallback. |
| 5 | Indian food values vs licences | ICMR-NIN's tables may not be put in a product without written permission. Dishes are calculated from written recipes over public-domain USDA ingredients, and marked "calculated". |
| 6 | Barcode scanning vs no product API | The app learns products: the first scan asks for the label once; from then on the code is known. No product list is faked. |
| 7 | "Edit preparation and ingredients" after a photo | A logged dish can be opened as its recipe and changed for that meal only. |
| 8 | Speed figures requested vs no arm64 device on the build side | Figures from the CI computer are labelled as such. The app contains its own benchmark that measures the phone it runs on. |
| 9 | Fuller nutrient lists vs source gaps | A missing value is shown as "not known" and totals say "at least". It is never counted as zero in silence. |

## Feature priority
| Priority | Features |
|---|---|
| **Must** (acceptance list) | Onboarding, profile, targets; text logging by rules and by AI; photo logging; voice input; confirm and correct; diary day/week/month; nutrition engine; food search and own foods; water, weight, activity; memory; insights; account, sync, restore, recovery phrase; export, import, delete; model manager; Tamil and English |
| **Should** (Phase 5 of the brief) | Recipes, suggestions from ingredients, meal plan, grocery list, barcode, reminders, favourites, spoken replies, device list |
| **Planned, labelled so** | Health Connect, photo backup to the cloud (file backup can include photos), signing in without a password |
| **Never** | Ads, analytics, selling data, medical claims, hidden online AI, shaming |

## Success measures
All are counted on the phone and visible to its owner only: seconds from opening to a saved meal, share of items corrected, share of model replies that passed validation. Nothing is sent anywhere.
