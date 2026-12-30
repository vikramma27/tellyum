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

