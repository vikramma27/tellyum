# 7. Visual identity: "The leaf is your day"

In Tamil homes a meal is served on a banana leaf, seen from above, dish by dish. Tellyum's home screen is that leaf. It starts bare each morning. Whatever you log is served onto it as a lit, solid-looking dish: three idlis, a small steel bowl of sambar, a tumbler of coffee. By night the leaf tells the day at a glance. It is not decoration: **it is the diary itself, drawn**. Touch a dish and you have its meal.

Nothing else in the app pretends to be a leaf. Lists are lists, buttons are buttons.

**The road.** Steps have a picture of their own: a red-earth road through paddy fields, with a painted clay doll, as they stand on the steps of a kolu, that has come as far as the person has. Every kilometre has its yellow-headed stone, and at the goal hang banana plants and mango leaves as at the door of a feast. The sky is the sky of the hour. Pulled back with a finger, the road shows the day again. The dolls and the pieces of the road come from the same renderer as the dishes (`art/walk.js`).

## Layout principles
- Top of Today: the leaf scene. Right under it the one number that matters, then protein, carbs, fat, fibre as four plain bars, then the meals.
- One main button per screen. No card inside a card; groups are separated by space and thin lines.
- The same five places at the bottom, always the same height.

## Colour
| Role | Light | Dark | From |
|---|---|---|---|
| Ground | `#F2F5EE` | `#0E1410` | rinsed leaf / night garden |
| Raised | `#FFFFFF` | `#18211B` | |
| Text | `#142018` | `#EAF0E6` | |
| Quiet text | `#526055` | `#A3B1A5` | |
| Leaf (main action) | `#17613A` | `#7CCB8F` | leaf |
| Turmeric (highlight, energy) | `#8F5A00` text, `#F4B321` fill | `#F4B321` | turmeric |
| Chilli (protein, delete) | `#B3392B` | `#F08A77` | |
| Lake (water, fat) | `#2A6590` | `#86BCE4` | |
| Fibre | `#55731C` | `#A9C765` | drumstick leaves |

Text pairs meet at least 4.5:1; a unit test calculates it. Meaning is never carried by colour alone. "Use my wallpaper's colours" is an option, off by default.

## Type
- **Arima** (OFL) for the big number, titles and dish names: soft, slightly calligraphic, with Tamil and Latin drawn as one family.
- **Catamaran** (OFL) for everything else: a Tamil-first sans with clear figures.

Both cover both scripts, so a sentence that mixes them looks like one sentence. Sizes: 57 number, 28 title, 20 heading, 17 text, 15 smallest. Everything scales with the phone's setting up to 200 %.

## Movement
| Moment | What moves |
|---|---|
| Opening the app in the morning | The leaf unrolls once (700 ms) |
| Logging | Each dish drops onto the leaf, settles, a soft tick in the hand |
| Hot food logged within 20 minutes | Three wisps of steam, then stillness |
| Opening the steps | The doll walks the last stretch of its road, then turns to the person |
| Time of day | The light on the table changes colour, not animated |
| Tell panel | Follows the finger; closes with a throw |
| Onboarding | The first leaf is laid and filled while questions are answered |

Nothing is drawn while nothing moves. With "remove animations" on, everything simply appears.

## Icon
Two idlis and a folded dosa on a banana leaf: breakfast that smiles (since 1.1; before, a golden round on a leaf that nobody could name). A one-colour version exists for themed icons.

## Words
Short and plain: "Log it", "Change", "Not in the list yet". Never "Oops", never guilt. Over target reads "180 over your target", with no red and no warning sign. English and Tamil both ship; the Tamil was written by the developer's tools and is marked for review by a native reader.

## Components
Main button, quiet button, chip, bar, number block, meal row, dish stamp (picture + amount), sheet, text field, stepper with typed value, notice with Undo, source label ("measured", "calculated", "estimate", "yours").
