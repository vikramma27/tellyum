# 4. System and data architecture

```mermaid
flowchart TB
  subgraph Phone
    UI[":app Compose screens"] --> VM[View models] --> REPO[Repositories]
    REPO --> ROOM[(Room: the only working copy)]
    VM --> ASSIST[Assistant: rules first, then model]
    ASSIST --> CORE[":core food list, parser, calculator, targets, memory, insights, sync, crypto"]
    REPO --> CORE
    ASSIST --> RT[":runtime MultimodalAssistant, SpeechToText"] --> CPP["C++: llama.cpp + mtmd, whisper.cpp + VAD, one shared ggml"]
    WM[WorkManager] --> SYNC[Sync in :core] --> ROOM
    KS[Android Keystore] --- SYNC
  end
  SYNC -- "sealed records only" --> FB[("Firebase Auth + Firestore")]
  ASSIST --> VO[":voice voices, Tamil speech, photo reader (ONNX Runtime)"]
  RT -- "download, SHA-256 checked" --> HF[(Hugging Face files)]
  VO -- "download, SHA-256 checked" --> HF
  VO -- "photo reader" --> GH[(GitHub release files)]
```

## Modules
- **`:core`**: plain Kotlin, no Android. Everything that must be right is here and is tested in seconds on any computer, including sync and restore against Google's Firebase emulator.
- **`:runtime`**: Android library with the C++ engines behind two interfaces. No screen knows which model runs.
- **`:voice`** (plain Kotlin with ONNX Runtime): the natural Tamil and English voices, Tamil speech recognition and the two parts of the [photo reader](12-photos.md), testable without a phone.
- **`:app`**: Room, screens, reminders, camera, downloads. One hand-written container instead of Hilt: about twenty objects, no code generation, faster builds.

The brief's suggested 25-module tree is kept as packages. Separate Gradle modules would add build time without adding a boundary the compiler does not already enforce through these three.

## Entities
```mermaid
erDiagram
  UserProfile ||--o{ UserDevice : uses
  UserProfile ||--o{ NutritionTarget : "has, by start date"
  UserProfile ||--o{ Meal : logs
  Meal ||--|{ MealItem : contains
  MealItem }o--|| Food : "snapshot of"
  Food ||--|| NutrientProfile : has
  Food ||--o{ FoodAlias : "also called"
  Food ||--o{ ServingUnit : "measured in"
  Recipe ||--|{ RecipeIngredient : needs
  RecipeIngredient }o--|| Food : is
  UserProfile ||--o{ WaterEntry : drinks
  UserProfile ||--o{ WeightEntry : weighs
  UserProfile ||--o{ ActivityEntry : moves
  UserProfile ||--o{ PersonalMemory : remembers
  PersonalMemory ||--|{ MemoryEvidence : "because of"
  Conversation ||--|{ ConversationMessage : has
  AIModel ||--o{ ConversationMessage : wrote
  SyncOperation }o--|| Meal : "waits to send"
  BackupMetadata ||--o{ DataDeletionRecord : "remembers deletions"
```
Every record a person owns carries: `id` (UUID), `userId`, `createdAt`, `updatedAt`, `schema`, `deleted`, `device`, and where relevant `source` and `confidence`. Parts that only make sense together (meal + items, recipe + ingredients, memory + evidence) form one record and travel together, so a half-synced meal cannot exist.

A logged item stores a **snapshot** of its nutrients per 100 g and its source. Improving the food list later never rewrites history.

## Sync
1. Every change is written to Room **and** to the outbox in one transaction. The person never waits.
2. **Pull** everything newer than the checkpoint (with a two-minute overlap), check the seal, decrypt, merge.
3. **Merge**: later `updatedAt` wins; equal times are decided by device id, so all phones decide alike. A deletion is a record too (tombstone). The losing version of a conflict is kept in a local list for 30 days and can be brought back.
4. **Push** the outbox with a precondition on the version last seen. If the server has a newer one: pull, merge, try again.
5. An outbox row disappears only after the server confirmed it. Failures wait 30 s, then double, up to 6 h. WorkManager may run late; opening the app also syncs.

Clock trouble: a record dated more than 10 minutes ahead of the server's time is treated as written at the server's time.

## Live talk
One loop (`LiveTalk.kt`): listen, turn sound into words, answer, speak, listen again. It uses the same conversation (`Companion`) as typing does, so the same rules, checks and the same yes apply. What it needs of the phone sits behind `LiveParts`; a test puts recorded words in its place. While the app speaks, a second ear waits for the person, with Android's echo canceller. Where a phone has none, it says so and a touch does the same. The eye is a CameraX preview; asked "what is this?", the current picture goes to the photo reader. It is not one large model that hears, sees and speaks at once: see [decisions](08-decisions.md).

## Failure rules
- A saved meal is never lost silently: the database is written before the screen says "saved".
- A failed database migration keeps the old file, and offers export and restore.
- A damaged remote record is skipped, counted and shown; it never overwrites a good local one.

## Storage as built
Room holds **one record table**: id, type, day, deleted, updated, version, dirty, body. The body is a typed, serialisable Kotlin class (`Meal`, `Water`, `Recipe`, `Memory` and so on in `core/Records.kt`). Why: every record is synced, backed up, restored and undone in the same way, so there is one place for this logic instead of one per entity. A meal is one record and can never arrive by halves. The sync queue is the `dirty` column, written in the same step as the change itself, so the two cannot disagree. Two small tables stand beside it: the losing version of a conflict (kept 30 days) and settings of this phone. The food list is read into memory from `foods.json`.

| Entity of the brief | Where it is |
|---|---|
| FoodItem, NutritionSource | `foods.json`, `OwnFood` |
| Meal, MealItem, MealPhoto | `Meal` with its items; the photo is a file on the phone |
| SyncOperation, DeviceRecord, BackupMetadata | `dirty` and `version` columns; `users/{id}/d` online; `kv` table |
| All others | one class each in `Records.kt` |
