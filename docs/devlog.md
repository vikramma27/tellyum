# Development log
**2026-12-29** Brief read (109 pages). Reference product and sibling projects studied. Licences, model files, free-plan limits and name checked. Documents 1–9 written. Food list and artwork started.

**2026-12-29, core and app** Food list, sentence reading, calculator, memory, insights, encryption and sync written and tested; sync runs against the Firebase emulator. App with all screens, local database, reminders, backup file. Named Tellyum by the owner.

**2026-12-29, AI and speech** llama.cpp and whisper.cpp built into one library. Model comparison runs in the cloud; numbers go into document 6. VisionPsy-460M-Flash was dropped: the stock engine cannot load it.

**2026-12-29, audits** 25 findings of a feature and bug audit and 16 of a security and licence audit fixed. First design review: Today, Diary, Kitchen, You, Memory and Weight laid out again.

**2026-12-29, edge cases** A full phone no longer loses an accepted meal; an engine that crashes twice rests until asked. Both have a journey of their own.

**2026-12-29, voices** The owner chose two voices by ear: Tamil and Indian English, both women. They are the defaults; the others can be heard and chosen in Settings. The two share their largest file, so the second download is 37 MB. Some dish names are respelled for the Indian English voice because a speech recogniser misheard them.

**2026-12-29, diet plans** Reader for diet plan PDFs with a generator of invented plans to test it; plan pages, first page, reminders, warnings, history. The weigh-in day can be chosen. Model comparison finished: photos are experimental, the Tamil hearing model proved right. Landing page built.

**2026-12-30, hearing Tamil** New listener that knows food words: 17–18 % wrong words on sealed sentences, before 26–31 % on similar ones. Spoken numbers ("எழுபத்தி ரெண்டு") and speech without commas are understood. Food list 1,503 entries. The search now shows the best match first; it used to keep its old place in the list. Found why photos did so badly in the new test: the published 8-bit file of the picture model is damaged (only 74 % like the original); the 4-bit one is 96 % like it and smaller.

**2026-12-30, photos** A recogniser of its own instead of the language model: from 18–31 % to 85 % first answers and 99 % within the six shown. Photos can be shared to the app. Unknown words are asked about once, with likely foods to touch.

**2026-12-30, before the release** The free online project for accounts exists, with the tested access rules. A robot now walks through the finished, shrunken app on a virtual phone with real downloads. It found what no other test had: ONNX Runtime 1.29 and newer reports to Microsoft by itself. The app went back to 1.28.0, and a release that names such an address cannot be built any more. "Why is fibre good for me" was answered with a total; now it is a question for the AI. A small old phone could hide the newest card in the chat; fixed.

**2026-12-30, release 1.0.0** One test failed now and then on the small old phone. Repeated with the phone's processor kept busy, it showed a real flaw: with a small screen and large text, a slow keyboard could cover the whole conversation after sending. Fixed, then 64 of 64 loaded rounds passed. The published file is the one that was tested: built from the commit of the tag v1.0.0, nine virtual phones green, and walked through by the robot.

**2026-12-30, foods and amounts** The hand-made list grew to 1,987 foods, with a list of 180,000 USDA foods and packets behind it that is searched on the disk. Halves, pieces, packets, spoons and handfuls are understood. On a sealed test written by somebody else, sentences fully right went from 81 to 92 %, names shown from 88 to 97 %. South Indian snacks known at once gained least: 72 to 78 %.

**2026-12-30, the whole kitchen** Of 610 things that Indian kitchens cook with, 192 were not in the list and 158 lacked a name people use. Now a test looks up each one by its English, romanised and Tamil name. 257 foods were added: 94 with measured values, 17 calculated, 146 estimated from a relative, because the Indian food tables may not be used without permission. Foods that had stood for others got their own entry: sardine and mackerel, rohu and catla, white and black chickpeas, the small millets, palm jaggery. Each food now says whether one cooks with it: 711 ingredients, 1,533 dishes. Cooked rice, boiled dal and other finished things left the ingredient list. 3,700 names from other Indian languages were added, and words with two meanings ("corn flour") show both.

**2026-12-30, plans that bend** Every planned meal can be replaced, eaten in part, moved, skipped and put back. New pages: the week ahead, and plan and plate. Questions about past days and changes to coming ones are understood in the talk. On sentences the rules had never seen: 69 %, then 68 %, then 90 % on a third set, and no ordinary sentence was mistaken for a change of plan.

**2026-12-30, reminders that think ahead** One part without any Android in it decides what to say and when; it was run through eight simulated weeks, once with punctual alarms and once with alarms 40 minutes late. That found a tablet that could get lost: after an early dinner its own usual time counted as the next dose. Medicines with ticks, a weekly pill box and four weeks of history; answers from the message itself. Home and work, typed or learnt on the phone, never synced. The app asks for exact alarms and works without them, less punctually.

**2026-12-30, steps** The step counter of the owner's messenger brought over: its way of counting, its formulas and its list of rare cases, with a look of Tellyum's own. New: the body shape, a goal that follows real weeks, eaten and walked together, and answers in the chat. Document 11.

**2026-12-31, deleted is deleted** The full check on emulated phones found a rare fault: if the step counter wrote at the very moment somebody deleted everything, it went on counting. Now it writes only while its own entry still exists, checked in the same database step. A test deletes everything forty times while the phone is walking.

**2026-12-31, a lock held by a page** Twice a test of the medicine pages stood still for ever. A watchdog that writes down where every thread stands showed why: a page had asked the reminders to look again, and that work, holding their lock, went on only while the page was drawn. When the page stopped at the wrong moment, everybody else waited. In the test the page's clock really stops; Android keeps it running, so no phone is known to have been hit. Reminders, places, steps and sync now do locked work away from pages, and a test stops a page at six different moments.

**2026-12-31, photos of whole plates** A finder and a recogniser of our own, learnt in two rounds from about 330,000 photos, replace the one-dish reader. On a sealed exam of 25 plates, 83 % of the foods were named at once and 95 % at once or one touch away. Late finds: stored in 4 bits a third of the answers changed, so it is 8 bits; and the finder used a sum the engine of the app cannot do, which no test had shown, so now one does, on both kinds of processor. Look-alike dry chicken dishes stay hard. Document 12.

**2026-12-31, updates inside the app** The app brings its own new versions from the releases, and a new version on `main` publishes itself after a green Check. A script lets the finished app replace itself on Android 10, 14 and 16, with a damaged file, a stranger's file and a broken line on the way. It found that Android 10 does not tell the signer of a file when asked in the new way only: every true update would have been refused there. An update also took away unanswered medicine messages; now they come back.

**2026-12-31, release 1.2.0** The first release that went out by itself: a green Check on `main`, the finished file walked through, laid over 1.1.0 on a phone, then published. The updating test had failed now and then before. Android stops an app twice while replacing it, the second time seconds later when it clears the old version away, and the script had opened it in between. It also showed that a failed daily look wiped an answer somebody was just reading; that is repaired.

**2026-12-31, a photo that went wrong** The owner's plate of orange rice, ring fryums and cut eggs came back as paella, jam and sausage. The right models were on the phone; they had never seen fryums, and the app stated guesses as facts. Now guesses are offered beside the list, fryums are known, and no food is shown as an empty plate. The buttons for the amount had been there, but behind a touch, and from a half they led to one and a half, never to two. They stand on every food now. The only water reminder was one a day, off, and without a button. It now follows the day and logs a glass from the message. Barcodes find their packet in a public list.

**2027-01-01, release 1.3.0** Published by a green Check on `main`. Just before it, the owner asked what becomes of somebody who declines messages without meaning to. The card had vanished for good, and a no in Android's own window opened the phone's settings. Now the first page says what is missing and leads back; a script touches the real buttons on Android 10 and 14.

Not proven yet, because it needs real hardware or a person: microphone and loudspeaker, camera, speed and battery, reminders over days on phones that stop apps to save battery, learning home and work from real ways, the first account with a real mail address, and the Tamil texts read by a native reader.
