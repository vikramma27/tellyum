# 3. Navigation, journeys and screens

## Information architecture
```mermaid
flowchart TB
  T[Today] --> MD[Meal details]; T --> W[Water]; T --> A[Activity]; T --> WT[Weight]
  D[Diary] --> CAL[Calendar and history]; D --> AN[Analytics]; D --> MD
  P((Tell)) --> CH[Assistant]; P --> CAM[Camera] --> IA[Image analysis] --> MC[Meal confirmation]
  P --> V[Voice] --> CH --> MC; P --> S[Food search] --> FD[Food details] --> MC; P --> B[Barcode] --> FD
  K[Kitchen] --> R[Recipes] --> RD[Recipe] --> RE[Recipe editor]; K --> PL[Meal plan] --> G[Grocery list]
  Y[You] --> GO[Goals]; Y --> ME[Memory]; Y --> MO[AI and voice downloads]; Y --> BK[Backup and sync]; Y --> AC[Account and devices]; Y --> ST[Settings]; Y --> PR[Privacy and data]
```
Five places in the bottom bar: **Today, Diary, Tell, Kitchen, You**. *Tell* is the raised one in the middle. It opens a panel that follows the finger, with a text field ready and camera, voice, search and barcode beside it. The bar never moves or changes size.

## Journeys
```mermaid
sequenceDiagram
  actor U as Person
  participant T as Tell
  participant R as Rules
  participant M as Local model
  participant C as Calculator + food list
  participant D as Diary
  U->>T: "3 idli and a cup of sambar for breakfast"
  T->>R: understand
  alt everything understood
    R-->>T: proposal (marked: app rules)
  else something left over, and a model is installed
    R->>M: text + food names that may fit
    M-->>T: JSON, checked against the schema (marked: AI)
  else no model
    T-->>U: shows what was understood and asks about the rest
  end
  T->>C: amounts → grams → nutrients
  C-->>U: proposal with numbers, sources and doubts
  U->>D: Log it (or change something first)
  D-->>U: the dishes land on the leaf; Undo
```
```mermaid
flowchart LR
  P1[Take or choose photo] --> P2[Shrink on the phone, remove location] --> P3[Local model names dishes and amounts] --> P4[Match with food list] --> P5{Sure enough?}
  P5 -- no --> P6[Ask one question, offer likely foods] --> P7
  P5 -- yes --> P7[Confirm: food, amount, ingredients, preparation, meal] --> P8[Saved]
```
```mermaid
flowchart LR
  N1[New phone] --> N2[Install, sign in] --> N3[Type the 12 recovery words, or approve with a backup file] --> N4[Download encrypted records] --> N5[Check every record's seal] --> N6[Rebuild diary, memory, recipes] --> N7[Go on as before]
```

## Screen inventory
Every screen has loading, empty, error, offline, success and accessibility states; destructive actions ask first, and deleting a single entry offers Undo instead.

| # | Screen | Empty state | Error / offline state |
|---|---|---|---|
| 1 | Splash | n/a | Database cannot open: offers restore, never wipes silently |
| 2 | Onboarding | n/a | Works fully offline |
| 3–5 | Sign up, sign in, recover | n/a | Offline notice; wrong password; unverified mail; "accounts are not set up in this build" |
| 6–7 | Profile, goals | Suggested values explained | Impossible values explained beside the field |
| 8 | Today | Bare leaf, "What was the first thing you ate?" | n/a (local) |
| 9 | Assistant | Example sentences | Model missing, too little memory, stopped |
| 10 | Voice | How to speak | No microphone permission, nothing heard, voice model missing |
| 11–12 | Camera, analysis | n/a | Unsupported picture, nothing recognised → search |
| 13–14 | Confirm, details | "Nothing left in this meal" | Unknown food → create it |
| 15–16 | Search, food | "Not in the list" → own food | n/a |
| 17–18 | Diary, calendar | "Nothing written for this day" | n/a |
| 19 | Analytics | Says how many more days it needs | n/a |
| 20–22 | Water, weight, activity | First-entry prompt | Impossible values |
| 23–25 | Recipes, editor, recipe | "Turn a meal into a recipe" | Ingredient without values |
| 26–27 | Plan, grocery | "Plan one dinner" | n/a |
| 28 | Memory | Explains what will appear and when | n/a |
| 29 | Downloads | What each model adds, size, memory | No space, broken download, wrong checksum, phone too small |
| 30–31 | Backup, account, devices | Not signed in | Last success, waiting changes, damaged record, missing key |
| 32–33 | Settings, privacy | n/a | n/a |
| 34–35 | Medicines, one medicine | "Which tablets do you take?", with an example to say | Notifications or exact times not allowed; a sentence without a medicine in it |
| 36 | Home and work | Times "not known yet", can be typed | No permission, only while open, location switched off: each says what still works |
