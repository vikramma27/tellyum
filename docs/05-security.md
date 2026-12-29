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
- The kind of a record (meal, weight ...) is inside the seal. The server sees: account mail, number, size and times of records, and device names chosen by the person.
- **Rotation**: "Replace my recovery words" makes a new phrase, wraps the ring anew and adds a new key for all future records. Removing a device does the same and signs the other devices out.
- **Password ≠ recovery words.** Resetting the password never touches the data and never opens it.

## Recovery experience
The words are shown once when sync is turned on, in plain language: "These words are the only key to your diary. We do not have a copy." They can be saved to a file or the password manager through the system's own sheet, and three of them are asked for before sync starts. While any signed-in phone still works, new words can be made there.

## Threat model
| Threat | Protection | What remains |
|---|---|---|
| Database operator, breach or court order at the host | Only sealed records are stored | Traffic pattern and mail address are visible |
| Someone else's account | Per-user database rules, tested against the emulator | A mistake in Google's own service |
| Stolen password | Records stay sealed without the words | The thief could delete the online copy; the phone's copy and backup files stay |
| Stolen, locked phone | Android's own encryption; key ring sealed by Keystore; optional app lock | A phone unlocked and unguarded, without app lock |
| Server replays old records | Version sealed in; local version never goes backwards | A brand-new phone cannot know that newer versions were withheld |
| Tampered model file | Fixed SHA-256 for every file | A flaw in the published model itself |
| Text in photos or messages giving the model orders | The model can only return a proposal in a fixed schema; the app checks it, the person confirms | A wrong proposal, visible before saving |
| Logs | Release builds log no contents; a test searches the log for planted words | n/a |
| Android cloud backup leaking the database | Turned off; our own sealed backup replaces it | n/a |

Deletion: an account deletion removes records, wrapped keys, devices and the account itself. Without the keys any copy left in the host's own backups is unreadable. Flash storage cannot promise physical erasure; destroying the key is the practical equivalent.

## Backup file
`.platelore` file: the same records, sealed with a key from a passphrase the person chooses (at least 10 characters, stretched with PBKDF2-HMAC-SHA256, 600,000 rounds, random salt), with a count and checksum so a cut-off file is noticed. Photos can be included. A plain JSON/CSV export exists too, with a warning that it is readable by anyone.
