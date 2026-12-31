# When TinyASR may replace a listener
Written on 1 January 2027, before anybody or anything has heard or scored the second sealed set (sealed2.json, sounds by sealed2.yml).

1. The measure is **meals fully right**: every food, every amount, nothing extra, as score.py counts it.
2. TinyASR replaces a listener only if its share of meals fully right is **at least as good on clean sounds and at least as good with noise**, each by itself. Equal is enough. One of the two is not.
3. Per language: English against Whisper base, Tamil against IndicConformer with the food talk the app ships. The Tamil listener also hears mixed talk, so there TinyASR must pass both on Tamil and on mixed sentences.
4. The present listener is measured in the same run, on the same sounds, with the same Talk and rules of the app.
5. Everything is chosen before: weights of the search on practice sentences, checkpoints on the validation set. The second sealed set is opened **once for each final candidate**. A candidate that fails is not tuned and tried again on it; a new one needs a reason that does not come from these sentences.
6. Wrong words, foods found, speed, memory and size are reported beside it but cannot make up for a lost meal.
7. With about 100 sentences a language one sentence is a whole percent: a difference of a few percent may be chance, and the report says so.

## Opened
(date, commit, candidate, result)
