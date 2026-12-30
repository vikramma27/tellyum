# 10. Diet plans

Many people get a diet plan as a PDF: a week of meals, amounts, rules, and a new one after three or four weeks. The app reads such a file, walks through the day with it, and keeps every older plan as a record.

## Reading
Dietitians lay out plans in every way there is, so nothing is tied to one file. The reader looks at the page the way a person does: where words stand, which lines and boxes were drawn, and what lies on top of what.

1. **The page** (`PlanSheet.kt`): letters, lines and painted areas in the order of painting. Pages stored on their side are turned. Text under a white box, outside the page or in the colour of its ground is dropped; it is often an older plan that nobody meant to show.
2. **The words** (`PlanWords.kt`): times, meals, days, amounts and foods in English, Tamil and Tanglish, with common misspellings. Food names go through the app's own list.
3. **The shape** (`PlanReader.kt`): days across, meals across, one page a day, one list, cards, lists under headings, nutrition columns beside the food, several weeks or menus. Lines that belong to a meal are found by the best fit of the whole column, not by one fixed distance.
4. **The rest**: goals, water, salt, duration; rules sorted into every day, good, a little, avoid, how to make it. What fits nowhere is shown, not hidden.

Nothing is used before the person has seen it and said yes. Every meal can be corrected, and doubts are listed on top. Two places of a plan that disagree are shown as a question for whoever wrote it; the app does not decide.

**Not read:** scans and photos inside a PDF, which hold no words (the app says so), and files locked with a password.

## In the day
The first page shows the next planned meal, its choices, and one button to log it. Also: the day as an arc from waking to bedtime, reminders at the plan's own times, a note when a logged food is on the list to avoid, answers to "what's for lunch" and "can I eat pickle" word for word from the plan, a shopping list for seven days, and a short summary to share. Days that went differently are never counted against anybody.

## When life goes differently
A plan is a proposal. Every planned meal can be eaten as it is, eaten in part, replaced, moved to another day or moment, or skipped, on the day itself, later, or ahead of time. The diet plan is never written to: each change is a record of its own (`PlanFate`, `Plan.instead`, `Meal.plan`) and taking it back removes that record.

- **What became of a meal** is worked out from the diary, not stored twice (`Recall.kt`). A logged meal finds its planned one by itself when only one is waiting at that time of day. A tea at one o'clock may or may not be lunch, so there the app asks, once.
- **Moves** (`DayMenu.kt`, `Bend`): there is always one step from the plan to where a meal lies now, however often it is moved. The person's own choice travels with it.
- **The week ahead** shows seven days with the plan's meal and the person's choice side by side, the energy of each day, what the seven days hold in all, and a shopping list made from the week as it stands.
- **Plan and plate** lays both on a balance: energy, protein, carbs, fat and fibre for a meal, a day or a week. Only meals with something written about them count, on both sides. If the plan names no amount, a usual portion is taken and the page says so. If a part cannot be counted, the sum is "at least", and a difference that cannot be known is not shown as one.
- **Talking** (`WeekTalk.kt`): "what did I eat last Thursday", "move today's lunch to Friday", "plan 8 eggs this week", in English, Tamil and Tanglish. Answers always name the date. On a Saturday, "last Thursday" can mean two days, so both are told. Changes wait for a yes.

## How it is tested
`PlanReaderTest`: 780 invented plans in thirteen layouts, with changing names, times, foods, fonts and colours, plus 78 with turned pages; every meal of every day must come out word for word. `PlanTest` does the same on Android with a PDF the phone itself makes, and goes the whole way: read, check, start, eat, replace, look back. Real plans of real people are never part of this repository.

`RecallTest` and `WeekTalkTest`: moves across weeks and past the end of a plan, double moves, undo, plans of several weeks, differences with unknown amounts, and sentences. The sentences come from three sealed sets, written by somebody who never saw the rules (390 in all). Counted the first time each set was used: 104 of 150, then 82 of 120, and after the rules had learnt from those two, 108 of 120 on the third (90 %). The first two now pass almost entirely, which proves little, because the rules were mended with them. In all three sets, none of the 60 ordinary sentences was taken for a wish about the plan; of 1,030 Tamil sentences written earlier, 2 were. What is not understood goes on to the rest of the app, and nothing is changed without a yes.
`WeekTest` walks through the changes on a virtual phone, also in Tamil, in the dark and on New Year's Eve.

`PlanEdgeTest` holds the list of things that can go differently, one line for each, and prints every line with its result:

- **Plans**: none; starts tomorrow; ended yesterday; two in a row, with a gap or a meal moved across the border; replaced in the middle of a week, with past days, own choices, skipped and moved meals; deleted; several menus to choose from.
- **Moves**: twice, each step taken back; to another week and back; onto a day with the same meal; two meals that change places; with an own choice; eaten or skipped where it went; across the turn of the year.
- **Diary**: eaten in part, then corrected or removed; put on another day; replaced once or twice and undone; skipped but then logged (a whole meal is asked about, a tea is not); one meal that fits two planned ones; one planned meal in two sittings; nothing logged.
- **Days**: "last Thursday" on a Thursday; the day before yesterday; days still to come; 31 December and 1 January; 29 February.
- **Words** in English, Tamil and Tanglish, and **portions**: a half, one and a half, "one full egg and another cut in two".

Known and left: "4 servings of greens" is understood as a wish, but "greens" alone is no food in the list, and the app says so.
