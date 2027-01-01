# 5. Accounts, encryption and threat model

## Keys
```mermaid
flowchart LR
  RP["12 recovery words (128 random bits)"] -- HKDF-SHA256 --> KEK[Wrapping key]
  KEK -- AES-256-GCM --> W["Wrapped key ring (stored online)"]
  RING["Key ring: random AES-256 keys, newest one seals"] --> W
  KSK["Android Keystore key"] -- AES-256-GCM --> L[Wrapped key ring on the phone]
  RING --> L
  RING -- "AES-256-GCM, bound to user, record and version" --> REC[Sealed records]
```
- All sealing uses **Google Tink**. No home-made ciphers, modes or random numbers.
- The seal covers user id, record id and version. The server cannot swap one record for another, or pass off one person's record as another's, without the seal breaking.
- The kind of a record (meal, weight ...) is inside the seal. The server sees: account mail, number, size and times of records, and that a number of phones is connected (their names are sealed, too).
- **Rotation**: "Replace my recovery words" makes a new phrase, wraps the ring anew and adds a new key for all future records. The new ring is only written if nobody else changed it meanwhile. A phone with the old keys stops before it can overwrite anything, and asks for the new words. Signing out a stolen phone stops its syncing; the app then advises a new password and new words.
- **Password ≠ recovery words.** Resetting the password never touches the data and never opens it.

## Recovery experience
The words are shown once when sync is turned on, in plain language: "These words are the only key to your diary. We do not have a copy." They can be copied with one touch (the owner decided so on 30 December 2026: typing twelve words is a hassle people skip) or written on paper; the copy is marked as sensitive, so that the keyboard does not show it, and leaves the clipboard after two minutes while the app runs. Whoever pastes them into a notes app trusts that app with them. Screenshots are blocked on that page, and three of the words are asked for before sync starts. While any signed-in phone still works, new words can be made there.

## Threat model
| Threat | Protection | What remains |
|---|---|---|
| Database operator, breach or court order at the host | Only sealed records are stored | Traffic pattern and mail address are visible |
| Someone else's account | Per-user database rules, tested against the emulator | A mistake in Google's own service |
| Stolen password | Records stay sealed without the words | The thief could delete the online copy; the phone's copy and backup files stay |
| Stolen, locked phone | Android's own encryption; key ring sealed by Keystore; optional app lock | A phone unlocked and unguarded, without app lock |
| Server replays old records | Version sealed in; local version never goes backwards | A brand-new phone cannot know that newer versions were withheld |
| Tampered model file | Fixed SHA-256 for every file, checked while it is copied into storage no other app can write to | A flaw in the published model itself |
| A backup file or online record made to trip the app | Every record is checked for sane values before it is let in; sizes are limited | n/a |
| Text in photos or messages giving the model orders | The model can only return a proposal in a fixed schema; the app checks it, the person confirms | A wrong proposal, visible before saving |
| Numbers learnt from a confirmed photo | Kept in the diary database on this phone only; not synced, not in the backup file | Somebody who can read that database could tell which dishes were photographed |
| Where somebody lives and works | Off until switched on, with an explanation before Android asks. Kept in a file of its own (`noBackupFilesDir/places.json`), never a record, so neither sync nor backup file can contain it. Only places and times of coming and going from eight weeks, no route. An own button and "delete everything" remove it | Somebody who can read the app's private files. Android's own location service, as set on the phone |
| Medicines seen by others | Records are sealed like meals. A locked phone gets a message without content; the names can be left out altogether | A phone set to show everything on the lock screen, with names left on |
| The open microphone in live talk | Open only while that page is on the screen; closed when it is left, when the screen goes off and after about 16 seconds of silence. Sound is turned into words on the phone and is never written to a file | Words of other people in the room can reach the conversation |
| The camera in live talk | Opens at a touch, not by itself. Single pictures are read on the phone; only the one asked about is kept, as with any other photo | Somebody in the picture |
| Logs | Release builds log no contents; a test searches the log for planted words | n/a |
| A damaged database file | Android would delete it; the app keeps it, says so, and offers the way back through sync or a backup file | Entries that were never backed up may need an expert |
| Android cloud backup leaking the database | Turned off; our own sealed backup replaces it | n/a |
| A PDF made to do harm, shared to the app | Only content addresses, 40 MB, 80 pages and a limit on what a page may paint; read without running scripts or opening links; nothing kept before a yes | A flaw in the PDF library itself |
| Somebody slips a false update to the phones | Fixed address, size and SHA-256, the signer of the running version, checked by the app and again by Android ([13 Updates](13-updates.md)) | Whoever has the signing key and its password can publish; both are kept outside the repository |

Deletion: an account deletion removes records, wrapped keys, devices and the account itself. Without the keys any copy left in the host's own backups is unreadable. Flash storage cannot promise physical erasure; destroying the key is the practical equivalent.

## Backup file
`.tellyum` file: the same records, sealed with a key from a passphrase the person chooses (at least 8 characters, stretched with PBKDF2-HMAC-SHA256, 600,000 rounds, random salt), with a count and checksum so a cut-off file is noticed. Photos can be included. A plain table (CSV) can be exported, too, with a warning that it is readable by anyone.
