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
5. *Rounds, not hours.* After each round the held-back photos are read. Those are the same photos every time, so rounds can be compared.

The scripts are in [eyes/train](../eyes/train), the collections and their terms in [NOTICES](../NOTICES.md), the single photos in [eyes/credits.tsv](../eyes/credits.tsv).

## Measured

@@MEASURED@@

## Size and memory

@@SIZES@@
