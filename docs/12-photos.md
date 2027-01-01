# 12. How the app reads a photo

One photo of a plate, a banana leaf or a table becomes a list: which foods, how many, and how sure the app is. All of it happens on the phone. The photo is never sent anywhere.

## From picture to diary

```mermaid
flowchart LR
  P[Photo] --> F["Finder: where is food?"]
  F --> C["One cut-out per food"]
  C --> N["Recogniser: what is it?"]
  N --> R["Rules: count, merge, leave out"]
  R --> A{{"Is this right?"}}
  A -- "yes" --> D[(Diary)]
  A -- "say or type what is wrong" --> R2["The list is put right"] --> A
  D --> T[Totals of the day and comparison with the plan]
  A -- "what it was" --> L["Learnt on this phone"] --> N
```

1. **Finder.** A small detector looks at the whole photo at 640 × 640 and draws a frame around each food. It knows one thing only: *here is one food*. It does not need to know the dish, so it also finds dishes nobody taught it.
2. **Recogniser.** Every cut-out, once whole with a little of what is around it and once its middle, becomes 768 numbers. A list with one row per food turns them into chances. The names of the foods are part of what the rows were made from, so a food without a single training photo still has a row.
3. **Rules** (`Plate.place` in `:core`, tested without a phone).
   - Idlis, vadas, eggs and other pieces are counted. A curry or chutney seen twice is one curry.
   - A frame around the whole plate is left out once its parts are found.
   - A doubtful piece beside sure ones of nearly the same look is taken for one of them.
   - Two frames on the same place are one food.
   - A plate has company: beside a clear dish of an Indian meal, a white bowl is sooner raita than clam chowder.
   - What finder and recogniser both doubt is left out.
4. **What you usually eat** moves a likely answer up: your diet plan, your last weeks, your corrections. It never adds a food that does not look like the photo.
5. **Your yes.** The list is shown and read out: *Is this right?* Answer in your own words, "that is medu vada, and only two", or touch a food to see what else it could be. Nothing is written into the diary before that.
6. **Learning.** Each food you put right is remembered as numbers, not as a picture. The next similar photo is compared with it. This stays on the phone and goes when you clear the app's data.

## Dishes that look alike

Chilli chicken, chicken 65, pepper chicken and dragon chicken can look the same to anybody. The app names the likeliest and puts the others one touch away. When two are close it says that it is less sure, instead of pretending.

## What a photo cannot show

- The weight. Amounts are typical household portions unless a piece can be counted. You can say "half a plate" or "two ladles".
- Oil, sugar and salt inside a dish. The values come from the food list, not from the picture.
- Food under other food, and whether a curry is mutton or beef.


## How it was taught

**The finder** started from D-FINE nano and learnt "here is one food" from about twenty public collections with frames, among them Indian plates and trays, and from photos put together out of cut-out dishes on leaves, steel plates and tables.

**The recogniser** started from SigLIP 2 base. Its last four layers and the list of foods learnt from about 330,000 photos.

1. *Many collections, one set of names.* Every collection uses its own words. A table brings them to the foods of this app; names that fit no food are left out, not forced.
2. *The same picture only once.* Each photo has a fingerprint. Copies are joined, copies with two different names are dropped, and copies of test photos never reach the training.
3. *Searched photos are checked.* Rare South Indian side dishes and look-alike chicken dishes have few photos anywhere, so freely licensed ones were searched by name. Such names are often wrong: a sambar is also a deer, "dragon chicken" also finds temples. A searched photo counts only if the recogniser of the round before finds the name plausible, or if it was looked at and confirmed one by one.
4. *Dishes cut out of real meals.* The finder cut foods out of photos of whole banana-leaf meals. The clear ones were named by eye. They teach what rice, appalam, curd and chutneys look like between other foods, which is harder than alone in a bowl.
5. *A blend of two rounds.* The second round became much better at feasts and a little worse at single dishes. The second began where the first ended, so a point between them is a reader too: 65 parts of the first and 35 of the second kept the best of both.
6. *Rounds, not hours.* After each round the held-back photos are read. Those are the same photos every time, so rounds can be compared.

The scripts are in [eyes/train](../eyes/train), the collections and their terms in [NOTICES](../NOTICES.md), the single photos in [eyes/credits.tsv](../eyes/credits.tsv).

## Measured

**Whole plates.** Every food on a plate was written down by eye first. *At once* means the app names it by itself; *or one touch away* means the right name is among those offered for that food.

| Plates | Foods | Named at once | At once or one touch away | Wrongly added |
|---|---|---|---|---|
| **Sealed exam**, 25 plates, read once at the very end | 87 | **83 %** | **95 %** | 21 |
| Everyday plates, 33 | 121 | 79 % | 93 % | 40 |
| Banana leaves, thalis and feasts, 15 | 81 | 84 % | 96 % | 43 |

The sealed exam is the fair number: nobody looked at its photos while the reader was made. The other 48 plates were looked at between rounds, and two rules were written after seeing mistakes on them. All three were read with the same files the phone gets.

Nothing was missed on 14 of the 25 exam plates. So a full plate often needs one or two touches, and about one food per plate has to be taken away.

**One dish per photo**, photos by photographers whose pictures were never learnt from, and photos held back from the collections:

| Photos | Number | First answer | Among three | Among six |
|---|---|---|---|---|
| All everyday dishes | 757 | 82.6 % | 93.8 % | 97.5 % |
| South Indian dishes | 344 | 82.6 % | 93.6 % | 97.1 % |
| Held back from the collections | 3,279 | 88.7 % | 96.4 % | 98.2 % |
| Held back, South Indian | 456 | 89.0 % | 96.1 % | 98.2 % |
| **Dry chicken dishes that look alike** | 67 | **32.8 %** | 47.8 % | 65.7 % |

These were measured before the file was made smaller for the phone. Doing that changed 4 of 100 first answers on real cut-outs, for better or worse.

**What it does not reach.** 95 % at once was the wish; it is reached only together with the offered names. Look-alike chicken dishes stay hard: the first answer is right in one photo of three. Raita is taken for milk or soup at times, and a small bowl of gravy for dal.

**Against a big general model.** A general picture model of 1.6 GB, which was built in first and then taken out again, asked once per photo, named 64 to 80 % of the foods on the everyday plates and 69 to 77 % on the feasts, often only as "curry" or "rice", which has no nutrition values. Asked twice with both lists joined it reached 90 and 78 % with 75 foods too many. It offered no other names.

## After 1.2.0: a guess is not a fact

The owner photographed orange rice with ring fryums and cut eggs. Of these the 1.2.0 app got the eggs right and listed paella, jam, sausage and ice cream beside them. The files on the phone were the ones described here; the fault had two causes. Fryums had never been taught at all, and the app put every first answer on the list, however unsure.

- **Fryums** have a row of their own now, learnt from five free photos and checked against 440 cut-outs of other food: none was taken for fryums. On 250 photos of other dishes, fries and squid rings among them, it was wrong twice. All other rows are unchanged ([row_teach.py](../eyes/train/row_teach.py)).
- **Only names with a share of 35 % or more are listed.** When several rices share the chance, the kind counts. The rest is offered under "Also on the plate?".
- **Strongly coloured rice is not plain rice.** The middle of the picture decides.

On the 43 practice plates with 180 foods ([rules_new.py](../eyes/train/rules_new.py)):

| | 1.2.0 | Now |
|---|---|---|
| Named at once | 80 % | 73 % |
| Named or one touch away | 93 % | 92 % |
| Wrong foods on the list | 88 of 249 | 46 of 184 |

These rules were chosen on these same plates and on the owner's photo, so this is not an exam, and the sealed exam was not used again. The trade is deliberate: a missing food costs one touch, an invented one costs trust.

## A second look by a small model, 1 January 2027

Where the recogniser is unsure, could a small model that sees and reads help? Eighteen models were tried on 47 plates with 196 foods. None of them was taught anything for this.

**Alone, asked what is on the whole plate:** the strongest, MiniCPM-V 4.7, named 82 %, but 87 of its 281 words were not on the plate. The smaller ones named 21 to 69 %, and for some about half of what they said was not there. Our own reader named 64 % and 85 % with one touch. So no small model can replace it.

**As a second opinion:** each place the finder was fairly sure of was cut out, and the model had to choose among the recogniser's own eight best names, by one letter. It was asked twice, the second time in the reverse order, because small models like the first of a list. Its answer and the recogniser's share are joined. On 295 places:

| Second opinion | Download | Right name first |
|---|---|---|
| none | | 61.0 % |
| **LFM2.5-VL 450M** | 322 MB | **68.5 %** |
| LFM3-VL 2B | 1.3 GB | 62.7 % |
| Qwen3.5 0.8B | 0.7 GB | 62.4 % |
| PE-Core L, compares pictures with words | 327 MB | 66.4 % |
| SigLIP 2 SO400M, the same | 441 MB | 66.1 % |
| SigLIP 2 L, the same | 326 MB | 62.0 % |

LFM2.5-VL put 40 places right and 18 wrong. So it was built into the app, as a download of its own, and the whole app was measured on the 47 plates with it.

**On whole plates little of that was left.** The app's own rules already mend many doubtful names: pieces of the same kind stand for each other, a weak guess is offered and not listed. And the finder draws frames around shadows and rims; about those the small model sounds sure, too. It also takes papad for poori, and a black picture for a potato dish.

| 47 plates, 196 foods | Named at once | At once or one touch away | Wrong on the list |
|---|---|---|---|
| Without | 126 | 167 | 63 |
| With it, as first built, in the app | 124 | 166 | 51 |
| With it, the best of 72 ways, each time chosen on the other plates | 132 | 167 | 64 |

Six more foods of 196 are not worth 322 MB and a longer wait. **It is not in the app.** The work lies on the branch `second-look`; the replay is on `ours-plates`. What would help more: teaching our own recogniser the small bowls and breads it mixes up, with photos of them.

These are practice plates. The sealed exam was not used again.

## Size and memory

| | |
|---|---|
| Finder | 15 MB |
| Recogniser | 109 MB |
| List of foods | 1.5 MB, inside the app |

Both together needed about 230 MB of working memory on a PC with the engine of the app. They are let go half a minute after the last photo. How long a plate takes on a real phone is not measured yet, so no speed is promised.

The recogniser is stored in 8 bits. With 4 bits it would be 63 MB, but a third of the first answers on real cut-outs changed, and feasts fell from 80 to 70 %. ([shrink_test.py](../eyes/train/shrink_test.py) compares the ways.)
