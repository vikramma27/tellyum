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

## How it is tested
`PlanReaderTest`: 780 invented plans in thirteen layouts, with changing names, times, foods, fonts and colours, plus 78 with turned pages; every meal of every day must come out word for word. `PlanTest` does the same on Android with a PDF the phone itself makes, and goes the whole way: read, check, start, eat, replace, look back. Real plans of real people are never part of this repository.
