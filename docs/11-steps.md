# 11. Steps

What was eaten and what was walked stand together: on Today, on the page Steps, in the diary and in the chat. The logic is in `core/Walking.kt`, the phone part in `app/StepCounter.kt`, the pages in `app/ui/Steps.kt`.

## Counting
The chip in the phone counts by itself. The app looks at its number just after each quarter of an hour (an alarm that does not wake a sleeping phone), every three hours by WorkManager as a second leg, when the app is opened or left, after a restart, and when the clock or the place changes. While a page with the number is open, it follows every two seconds. As long as Android lets the app live, it also stays registered with the chip, which then reports in bundles of up to ten minutes; no service holds the app alive for it. A day goes from midnight to midnight.

The messenger also uses Google's Recording API for the time in which the app is dead. Tellyum does not: it would need Google Play services, which this app does without.

| Case | What holds | Test |
|---|---|---|
| Before it was turned on | not known, not counted | `theFirstLookKnowsNothingOfBefore`, StepsTest a |
| Two looks in two hours or two days | each gets its share | `stepsGoIntoTheirHours`, `midnightDividesTheDays` |
| Many hours without a look | spread evenly, no step lost | `aLongTimeWithoutALookLosesNothing` |
| The phone says when the last step was | after it nobody walked: a zero, no gap | `afterTheLastStepNobodyWalked` |
| The chip says 0 or an old number for a moment | nothing counts until it goes on from there, a minute later and still below the last look | `aSlipOfTheChipCountsNothingTwice`, StepsTest e |
| The counter begins anew without a restart | seen at the second look, then all of it counts | `aCounterThatBeginsAnewWithoutARestart` |
| A phone that counts on through a restart | only the difference counts, within an hour of the start | `aPhoneThatCountsOnThroughARestart` |
| Restart | the counter begins at 0; the time while it was off is a gap | `aRestartBeginsAtNothing`, StepsTest e |
| A bundle of the chip that comes late | its steps go to the quarter of an hour before, they are no jump | `aBundleThatComesLateIsNoJump` |
| Numbers nobody can walk | left out | `jumpsNobodyCanWalkAreLeftOut` |
| Clock set by hand, travel, summer time | no step moves or is lost | `aClockSetByHandMovesNoSteps`, `anotherPlaceCountsByItsOwnClock`, `summerTimeLosesNothing` |
| Two phones | the higher number, never the sum | `twoPhonesAreNotAddedUp`, StepsTest c |
| Permission taken back | said on the page; what was counted stays | StepsTest e |
| No chip | said, walks can be logged by hand | StepsTest f |
| Refused, allowed later in Android's settings | said; counting begins on the way back | StepsTest i |
| Walked while the permission was taken away | not counted, also not afterwards | `whatIsWalkedWithoutLeaveIsNotCounted`, StepsTest i |
| App closed for days | every step kept, spread over the days | `daysWithoutTheAppKeepEveryStep`, StepsTest j |
| Clock set back into an old day | its number goes on, nothing hides behind it | StepsTest k |
| Flying west | the hours lived twice hold the steps of both | `flyingWestLivesHoursTwice` |
| First day begun in the afternoon | shown, but left out of averages, goal and sentences | `aFirstDayFromTheAfternoonPullsNothingDown` |
| Stopped and begun again on one day | goes on from the number before | StepsTest e |
| No chip here, but another phone counts | its steps are shown, nothing is offered that cannot work | StepsTest l |
| Weight, height, shape, level or goal changed | old days keep steps, kcal, room and goal; today follows | `oldDaysKeepTheirNumbers`, StepsTest m |
| Own goal given up | goes on from there, 500 at most a week | `leavingAnOwnGoalGoesOnFromThere` |
| Neither weight nor shape known | numbers for a middle body, no room added | `aShapeAloneIsEnoughForRoom` |
| Very large day, minutes beyond a day | shown whole; the record stays valid for other phones | `aHugeDayStaysAValidRecord`, StepsTest n |
| The chat without permission | says so instead of telling a nought, marks a number that is not whole, and offers to log a told walk | StepsTest o |
| Tamil, dark, large text, small phone | pictures looked at | StepsTest n, h |
| All data deleted | counting ends, nothing comes back | StepsTest e |

The diary gets a record for each day and phone (its name is a hash of the day and the phone's random mark, for names are the one thing the server of an account can read; the rest is encrypted) once an hour, when the app is left, and when a day is over. Between that, the last look is a small note in the settings table of this phone.

## Numbers, always "about"
- **Way:** steps x 0.414 x height at an easy pace of 100 steps a minute (Tudor-Locke and others, Br J Sports Med 2018;52:776). 0.414 is a rule of thumb of pedometers; no study was found for it. Longer steps at a faster pace: Sekiya and Nagasaki, Gait & Posture 1998;7:225.
- **Energy:** the walking equation of the American College of Sports Medicine on level ground, VO2 = 3.5 + 0.1 v, running 3.5 + 0.2 v above 134 m a minute. The 3.5 is resting and already part of the goal, so only the second part counts: about half a kcal for each kilo and kilometre.
- **Body:** height and weight from the diary. Without a weight, the picked body shape gives a guess; without that, 165 cm and a middle build, and then walking adds no room to the goal.
- The formulas come from the owner's messenger, where they were looked up; the papers were not read in full.

## Nothing counts twice
1. *The activity level.* The energy goal is the resting need times a level, and the level already means some walking. The lower ends of the step classes of Tudor-Locke and Bassett (Sports Med 2004;34:1) are taken as included: 2,500 steps for "Mostly sitting", 5,000 for "Some walking", 7,500 for "On my feet", 10,000 for "Hard physical work". Only what is walked beyond adds room.
2. *A walk logged by hand.* The phone has mostly counted it, too. The larger of the two counts, never the sum. A walk without the phone, on a day with many counted steps, is therefore too low; that is the price.
3. *Other movement* (gym, cycling) stays what it was: written down, not added to the goal.

In the app this is one sentence beside the switch "Walking adds room to my goal", which is on at first.

## The goal
Five painted clay dolls, one for each body shape, the same for everybody; the question can be left out. The shape, the activity level and an age above sixty give an easy first goal between 3,000 and 9,000 steps. Then it follows real weeks: after seven days with the same goal and at least five whole days, it goes up or down by at most 500 steps, never above 12,000 by itself. A goal set by the person stays until they change it.

## What only a real phone can show
The chip itself, how often Android gives its number to a resting app on each make of phone, battery, and how the count compares with other counters.
