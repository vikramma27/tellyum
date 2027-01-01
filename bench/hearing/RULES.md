# When TinyASR may replace a listener
Written on 1 January 2027, before anybody or anything has heard or scored the second sealed set (sealed2.json, on the branch `claude/inspiring-goldberg-acf980`; sounds by sealed2.yml). Rules 1 to 5 and 11 and 12 are from that day's first version; the others were added later that day, while the first Tamil model was still being taught and before it had heard any sentence.

1. The measure is **meals fully right**: every food, every amount, nothing extra.
2. TinyASR passes only if it gets **at least as many meals fully right on clean sounds and at least as many with noise** as the listener of today, each by itself. Sentences are counted, not rounded percents. Equal is enough. One of the two is not.
3. The listener of today is measured in the same run, on the same sounds, with the same app: its parser, its food list, its talk.
4. Everything is chosen before: weights of the search on practice sentences, checkpoints on the validation set.
5. The second sealed set is opened **once for each final candidate**. A candidate that fails is not tuned and tried again on it; a new one needs a reason that does not come from these sentences.

## What a final candidate is
6. One file, with one way of using it and the weights that the workflow *Candidate on practice* chose for that way. It may be opened only if it passes rule 2 on the practice sentences too, every sentence heard with weights chosen on the other half, and against a listener of today that has not had these sentences among its examples. The file counts, not the way: after one way has failed, the same file is not opened for the other.

## What decides, for each language
7. **English:** TinyASR alone against Whisper base. Clean and noise. Two numbers must hold.
8. **Tamil, alone** (TinyASR instead of IndicConformer, one download for everything): it hears Tamil and mixed talk, so it must pass against IndicConformer on **Tamil clean, Tamil noise, mixed clean and mixed noise**. Four numbers must hold.
9. **Tamil, as the second opinion** (IndicConformer first; TinyASR only when that makes no sense as a meal): the two together against IndicConformer alone, on the same four numbers. Passing this way does not allow TinyASR to hear Tamil without IndicConformer: the app may then offer the file only to those who have IndicConformer.
10. **Mixed talk** has no pass of its own. One file and one set of weights hear both, and the app cannot know beforehand which it will be. If Tamil holds and mixed does not, or the other way round, nothing changes in the app. Today's listener is weak at mixed talk, so passing there does not mean good: the report gives the share that is right, and the app promises nothing more than that.
   Which way is opened: alone if it qualifies by rule 6, because it saves 138 MB; else the second opinion if that does; else none.

## Beside it
11. Wrong words, foods found, speed, memory and size are reported but cannot make up for a lost meal.
12. There are 107 Tamil, 107 English and 86 mixed sentences, each clean and with noise. One sentence is about a whole percent: a difference of a few may be chance, in both directions, and the report says how many meals were won and lost.

## How
`Candidate on practice` (judge-practice.yml), then `Final candidate judged` (judge-sealed.yml), which is started by hand, refuses a candidate that does not qualify, and refuses the same file a second time. What was opened is written down here at once, whatever came out.

## Opened
(date, commit, candidate with the first 16 digits of its checksum, way, result)

- **1 January 2027, Tamil, `ears-candidate-ta-4`, 860b75ad87ca1e80, alone: passed.** Meals fully right, today and candidate: Tamil clean 71 and 90 of 107, Tamil noise 71 and 89; mixed clean 10 and 18 of 86, mixed noise 8 and 19. Run 53130697980. Mixed talk passed but is still right in only one meal of five.
- **1 January 2027, English, `ears-candidate-en-1`, dc6b72bff4387b9e, alone: passed.** Meals fully right, today and candidate: clean 39 and 64 of 107, noise 30 and 61. Run 53131676673.


## Which of three gentler Tamil candidates is the final one (1 January 2027, before opening)
Three mixtures of the taught and the shipped model qualified on practice: `ears-candidate-ta-2` (7 parts of 10 taught), `-3` (5) and `-4` (3). Only one may be opened, or the set would only pick the luckiest. Chosen: **`-4`, alone**, because it has the most meals fully right over the four practice measures: 323 of 480, against 312 and 305; today's listener has 287. `-2` and `-3` are not opened, whatever comes out.
