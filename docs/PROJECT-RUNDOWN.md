# Deeproot Bible App: what was built

Version 1.2.1, 21 November 2026. The app was first called "Bible App" and was renamed Deeproot Bible App in this version. Developed by Paschal Mwila (pcmwila@gmail.com).

This is a record of everything in the app, where its content comes from, what was tested, and what is still open. The user manual is at https://claude.ai/artifact/6iF8ej2fyLxYNR95qzWxK2.

## The app in one paragraph

An Android Bible app that works fully offline. It has four translations, verse-by-verse study tools, a summary with themes and background for every chapter, a topical guide, a Bible overview, chapter quizzes, daily devotionals, memory verses, an audio Bible, seven reading plans, a journal, strict daily alarms, and backups. It is a native Android app written in Kotlin with Jetpack Compose, for Android 8.0 and newer. The install file is about 39 MB.

## What was built, in order

| Stage | What it added |
| --- | --- |
| 1. Reader | Bible reader with book and chapter picker, King James and World English Bible, search, bookmarks, highlights, text size, light and dark themes, New Testament chapter notes, About page with developer credit |
| 2. Reading plans | New Testament in 1 year; Old Testament and whole Bible in 1, 2 or 3 years; progress, reading streak, catch-up |
| 3. Alarms | Daily prayer and Bible study alarms at chosen times; full-screen ring on a locked phone; snooze; repeat if unanswered; restored after a restart |
| 4. Journal | Entries with optional title, linked to verses, searchable, exportable as text; manual backup and restore |
| 5. Study tools | Study page for every verse: Strong's Hebrew and Greek words, cross-references, commentary; Bible dictionary |
| 6. Old Testament notes | Summary, themes and background for all 929 Old Testament chapters, with New Testament links |
| 7. Topics | "What does the Bible say about..." with ranked key verses and Nave's outline |
| 8. Polish and release | Automatic backups, signed release build, user manual |

## Added along the way at your request

- Barnes' Notes in place of Matthew Henry.
- "Summary, themes and background" button at both the top and the bottom of each chapter.
- Royal purple colour scheme beside the original Parchment.
- Bible in Basic English as a third, easy-to-read translation.
- EasyEnglish commentary as a link that opens easyenglish.bible in the browser.
- "Back to" bar after opening a cross-reference, also on the phone's Back button.
- Compare translations: one verse in every translation in the app.
- Choice of translation for the cross-reference list.
- Words of Jesus in red, and section titles between verses, each with an off switch.
- Previous and Next buttons on the study page, crossing into the next chapter and book.
- Preferences drop-down (the Aa button): text size, eight fonts including four for teens, colour scheme.
- Verse of the day when the app opens, from a list of 399 verses you approved.

## Added in version 1.1

| Module | What it does | Content |
| --- | --- | --- |
| Memory verses | Add any verse, practise with three ways of hiding it, reviews spaced from 1 to 60 days | None needed |
| Chapter quiz | A quiz at the end of each New Testament chapter: marked questions, a self-marked short answer, and a reflection saved to the journal; best score kept | Supplied by Paschal Mwila: 260 chapters, 2,062 questions, marked as draft |
| Bible overview | A beginner's guide in seven sections, with tappable references and books and a 10-question quiz | Supplied by Paschal Mwila |
| Daily devotional | A morning and evening reading for every day, from a choice of two books; mark as read, journal note, share; a third daily alarm | Spurgeon's Morning and Evening and Daily Light, both public domain, from CrossWire |
| Audio Bible | Reads aloud with the phone's own voice, highlights and follows the verse, carries on between chapters, speed, sleep timer, works with the screen off | None needed |

## Added in version 1.1.1

- **New name:** Deeproot Bible App. Only the displayed name changed, so it installs over earlier versions and keeps their data.
- **Online translations:** links that open the chapter or verse being read in NIV, NLT, MSG, NRSVUE, AMPC and NKJV on BibleGateway, and in TPT and ILL15 (Bemba) on YouVersion, because BibleGateway does not carry those two. These are copyrighted, so the app only links to them and stores none of their text.

## Added in version 1.2.0

- **Tested on a real phone.** Paschal installed the app on a Samsung and reported that it works. The one complaint was a short lag opening the study page for Old Testament verses.
- **Layout:** the bottom bar is now Bible, Plans, Study, Alarms, More. Study holds the devotional, overview, topics, verse of the day, memory verses, dictionary and books. The journal moved under More, and settings moved to a page of their own.
- **Christian books:** eleven public-domain classics stored in the app, with the reader's place remembered: The Pilgrim's Progress, The Reality of Prayer, The Practice of the Presence of God, The Imitation of Christ, Holiness, The Mortification of Sin, The Glory of Christ, Religious Affections, Select Sermons of Jonathan Edwards, Finney's Sermons on Gospel Themes, and the Works of Josephus.
- **My own books:** a reader can add PDF books kept on their own phone and read them inside the app. Only the file's location and name are stored; the files are never part of the app. This is how a bought, copyrighted book such as The Circle Maker can be read without the app distributing it.
- **Keep the screen on:** an optional setting.
- **Clearer buttons:** solid buttons with arrows for the chapter notes and quiz, and arrows on every row under Study and More.
- **New Testament chapters** end with the quiz button only; the notes button stays at the top.
- **Review notices removed.** Paschal confirmed the Old Testament notes and the quiz questions have been reviewed, so the "draft awaiting review" line is gone and the content is marked as reviewed.
- **Old Testament lag:** the app now prepares Hebrew and Greek lettering in the background at start. The lag could not be reproduced on the emulator, so whether this cures it on the phone is not yet known.

## Added in version 1.2.1

- **How to use the app:** a short guide inside the app, in eleven subjects, opened from More.
- **Did you know?** A tip card at the top of the Study tab, with 28 tips and a different one to start each day.

## Added in version 1.2.2

- **Berean Standard Bible (BSB):** a modern, accurate translation, public domain since 2023, as a fourth translation. It works in the reader, Compare translations, the study page, cross-references, search, memory verses and listening. Words of Jesus in red are worked out from the King James; about 270 mixed verses stay black. It leaves out 16 verses that most modern translations put in footnotes (for example Matthew 17:21 and Acts 8:37).
- Young's Literal Translation was added and then taken out again at Paschal's request. Anyone who had chosen it is moved back to the King James.
- A verse menu that did not open in the World English Bible was reported on the Samsung but could not be reproduced on the emulator. Paschal put it down to the phone.

## Added in version 1.2.10

- **Verse menu buttons work when the menu is pulled up:** on phones where the menu reached the status bar, it never finished moving, and every tap was taken as a drag. The verse menu and the Hebrew and Greek word pop-up now use `AppBottomSheet`, which always stops below the status bar. The fault was reproduced in 1.2.4 and 1.2.9 on the emulator and is gone there; the fix has not yet been tried on a real phone.
- **Shared devotionals carry the Scripture in full:** a Deeproot Daily reading sent to WhatsApp or elsewhere now has the verses written out, in the translation chosen in the app, and not only the reference. Android only; the iOS app still sends the reference alone.

## Added in version 1.2.9

- **Audio keeps going through alerts:** a notification tone (WhatsApp, SMS) now lowers the reading for a moment instead of stopping it. A phone call or voice note pauses it, and it resumes by itself afterwards. Starting music in another app still stops it.
- **Slow connections:** if a human-voice recording has not started within 15 seconds, the app reads the chapter with the phone voice instead.

## Added in version 1.2.8

- **Human-voice audio Bible:** the World English Bible New Testament read by Winfred W. Henson (eBible.org, free to copy and share). `tools/build-web-audio.mjs` downloads the 260 chapters and compresses them for speech (MP3, mono, 22 kHz, 32 kbps, 293 MB in all) into `ios/public/audio/web/<book>/<chapter>.mp3`, which is not kept in git, and writes the sizes to `app/src/main/assets/web_audio.json`. The files are published with the iOS site on Cloudflare; `ios/worker/index.js` answers part-of-file (Range) requests for them, which Safari needs.
- **Android:** in WEB, the New Testament plays the recording (`audio/HumanVoice.kt`, `audio/AudioPlayer.kt` with MediaPlayer), streamed while online or from books downloaded under More, Settings, Audio Bible (`ui/AudioDownloadsScreen.kt`); otherwise, and for every other book and translation, the phone's voice reads as before. The app now asks for internet access.
- **iOS:** its first audio Bible (`ios/src/audio.tsx`): a play button in New Testament chapters, a control bar, and More, Audio Bible to save books for offline listening in the "deeproot-audio" cache, served by the service worker in pieces.

## Added in version 1.2.7

- **Now that you are born again:** a card at the top of the Study tab opens first steps for a new believer: nine steps (assurance, daily Bible reading with the SOAP and OIA methods, daily prayer of at least 10 minutes using ACTS, church every Sunday and a Bible study, a mentor, turning from old ways, resisting temptation, the Holy Spirit, telling others), a simple daily routine and a closing reminder. Bible references open the verses in the chosen translation; buttons add memory verses, start the New believer's path, open the alarms (Android), start journal entries and share the steps on WhatsApp. The content is `app/src/main/assets/born_again.json`, shared with the iOS version (`ios/src/bornagain.tsx`).

## Download page visitor counter

The download page sends a count (page view, first visit on that phone, and taps on the Android, iPhone and guide buttons) to `ios/worker/index.js`, which runs on the same Cloudflare Worker as the iOS version and adds one to a daily total in the D1 database `deeproot-stats`. Nothing about the visitor is stored. Totals are at https://deeproot-bible.deeproot-ios.workers.dev/api/stats.

## Added in version 1.2.6

- **Older phones:** the app now installs on Android 7.0 and 7.1 as well as Android 8 and newer (minSdk 24). Dates (`java.time`) come from core library desugaring; vibration, notification channels, audio focus and the notification settings page have Android 7 fallbacks; plain launcher icons (`res/mipmap-*dpi/ic_launcher.png`, drawn by `ios/tools/make-icons.mjs`) stand in for the adaptive icon.
- **Download page:** `docs/index.html`, served by GitHub Pages at https://pachemwi.github.io/deeproot-app, shows the Android download or the iPhone steps depending on the phone. Each release carries a copy of the install file named `DeeprootBibleApp.apk`, so the link `releases/latest/download/DeeprootBibleApp.apk` always gives the newest version.

## Added in version 1.2.5

- **Contact details:** the About section shows only the developer email; the WhatsApp number was removed before the code was made public.
- **iOS version:** the iPhone web app in `ios/` is online at https://deeproot-bible.deeproot-ios.workers.dev.

## Added in version 1.2.4

- **New believer's path:** a reading plan for new Christians, in 1 year or 2 years, in this order: John, Mark, Matthew, Luke, Acts, Romans to Revelation, Proverbs, Psalms, then Genesis to Malachi. Plans now read their books in the order listed rather than Bible order.

## Added in version 1.2.3

- **Choose a verse:** the book list now goes book, chapter, then verse, with a "Read the whole chapter" button. The chapter opens at the chosen verse.
- **Recently opened:** the last ten passages opened on purpose (from the book list, search, cross-references, plans and so on) are listed at the top of the book list, newest first, with a Clear button. Page turns with Next and Previous, the audio moving on, and stepping verse by verse on the study page are left out. The list is kept with the settings, so it survives restarts and is included in backups.
- **Deeproot Daily:** 365 original devotionals (about 300 words each) written from the user's topic list and sample, in `content/devotional/*.md`. `tools/build-deeproot-devotional.mjs` checks every day is present and turns them into `assets/deeproot-devotional.json`. Each day has Scripture, a big idea, a story, a reflection, a question, three declarations and a prayer. Scripture quoted in them is in Berean Standard Bible wording (public domain); quotations were checked against the free translations in the app.
- **Calendar:** the Easter readings (days 91–104) move with Easter each year, so day 101 falls on Good Friday and day 103 on Easter Sunday; the other days run in order, and the last twelve fall on 20–31 December. On 29 February the 28 February reading repeats.
- **Today card:** the pop-up on opening the app now shows the verse of the day and today's devotional together, with Read devotional and Share to WhatsApp buttons.
- **Main devotional:** Deeproot Daily is the default on the Daily devotional page and for the Devotional alarm. Morning and Evening and Daily Light are still there as choices.
- **Share to WhatsApp:** sends the whole reading as formatted text straight to WhatsApp (or WhatsApp Business); if neither is installed, the phone's share menu opens instead.

Chosen but not yet added, because a source for the text was not reached: Power Through Prayer, How to Pray, Abide in Christ, Humility, All of Grace, Augustine's Confessions, Foxe's Book of Martyrs, Grace Abounding, The Christian's Secret of a Happy Life and In His Steps.

An iPhone version is being built in the `ios/` folder as a free web app that people add to their Home Screen from Safari (Apple charges US$99 a year for a real App Store app). Its content comes from `tools/build-ios-data.mjs`; see `ios/README.md`.

Asked for but not included: My Utmost for His Highest. No legitimate free copy was found and its rights are still managed by the Oswald Chambers Publications Association, so it needs their permission.

Not built: recorded human narration for the audio Bible; quiz results inside reading plans; Old Testament quizzes (no questions supplied yet).

## Backups (completed last)

- **Automatic backup to the phone:** daily or weekly, into a folder the user chooses. Files are named by date and the ten newest are kept. If the phone holds the background job back, the app catches up when next opened.
- **Cloud:** Android's own Google backup is configured to save the user's data (not the Bible text) to their Google account and bring it back on reinstall. There is also a button to send a backup file to Google Drive, email or WhatsApp.
- **Contents:** journal, bookmarks, highlights, memory verses, quiz scores, devotionals read, reading-plan progress, preferences and alarm times.
- **Not built:** a direct, scheduled upload into a Google Drive folder. That needs a Google Cloud project and sign-in set up under your Google account.

## Where the content comes from

| Content | Source | Terms |
| --- | --- | --- |
| King James Version | scrollmapper Bible databases; eBible.org for Strong's tags and red letters | Public domain |
| World English Bible | eBible.org | Public domain |
| Bible in Basic English | eBible.org | Public domain |
| Berean Standard Bible | eBible.org | Public domain |
| Section titles | Berean Standard Bible, eBible.org | Public domain |
| Strong's lexicon | Open Scriptures | CC BY-SA |
| Cross-references | OpenBible.info, from the Treasury of Scripture Knowledge | CC BY |
| Topics | OpenBible.info and Nave's Topical Bible | CC BY; public domain |
| Barnes' Notes, Jamieson-Fausset-Brown, Easton's dictionary | CrossWire Bible Society | Public domain |
| Chapter summaries, themes and background | Supplied by Paschal Mwila | Yours |
| EasyEnglish commentary | Link only | Copyright MissionAssist; bundling needs their written permission |
| Christian books | Eleven classics from the CrossWire Bible Society | Public domain |
| Devotionals | Spurgeon's Morning and Evening; Daily Light on the Daily Path (CrossWire) | Public domain |
| Chapter quizzes and Bible overview | Supplied by Paschal Mwila | Yours |
| Fonts | Google Fonts | SIL Open Font License |

All of these are credited inside the app under More, Sources.

## What was tested, and how

Everything was built and run on an Android emulator (a Pixel-style phone running Android 17) on the development laptop. Each feature was exercised there as it was added.

Checked by script against the data:

- The King James, World English and Basic English contain all 31,102 verses in 1,189 chapters; the Berean Standard Bible has all 1,189 chapters and 31,086 verses.
- All 1,189 chapters have notes; all 3,189 Old Testament passage links open.
- All 399 verse-of-the-day references exist in all four translations.
- All 260 New Testament chapters have a quiz, every multiple-choice answer points to a real option, and all 66 books in the overview match the app.
- Both devotionals have all 732 readings.
- The release file is signed and its signature verifies.

Backup checks on the emulator: a backup was written to a chosen folder, the catch-up backup ran when overdue, a restore put a changed preference back, and Android's cloud backup completed a test run of about 56 KB.

## Not yet tested or still open

- **Tested on one Samsung only**, by its owner, and not feature by feature. Earlier notes below about no real phone refer to versions before 1.2.0. Nobody has yet listened to the audio Bible's voice; on the emulator it was only confirmed to advance verse by verse, including with the screen off. Alarms are the main risk, because Samsung's battery saving can silence them. The manual explains the settings to change.
- **Background backup timing.** The scheduled job is registered, but its once-a-day run was not observed; the same backup code was tested through "Back up now" and the catch-up path.
- **Google backup to a real account.** Tested only with Android's local test mode, not against a real Google account.
- **Red letters in the Bible in Basic English and Berean Standard Bible** are worked out from the King James; about 150 and 270 mixed verses stay black.
- **King James text** prints "Lord" rather than "LORD" in the Old Testament.
- **Topics** from OpenBible.info are crowd-sourced, and some titles are blunt or sensitive.
- **References inside commentary and dictionary text** cannot be tapped.
- **A snoozed alarm** is lost if the phone restarts during the snooze.
- **Play Store:** not submitted. That needs a Google developer account (a one-time fee), a privacy policy and store listing.

## Where everything is kept

| Item | Location |
| --- | --- |
| Source code | https://github.com/pachemwi/deeproot-app (private) |
| Project folder | `C:\Users\pcm\Documents\Deeproot App` |
| Finished app file | `C:\Users\pcm\Documents\Deeproot App\release\DeeprootBibleApp-1.2.4.apk`, and on the GitHub release page |
| Signing key and password | `C:\Users\pcm\Documents\Bible App keys` (not on GitHub; keep a second copy) |
| User manual | https://claude.ai/artifact/6iF8ej2fyLxYNR95qzWxK2 |

The signing key matters: every future update must be signed with it, or phones will refuse to update the app in place.

## Rebuilding the Bible database

The scripts in `tools/` rebuild `app/src/main/assets/bible.db` from the downloaded sources, in this order: `build-bible-db.mjs`, `add-translations.mjs` (the Berean Standard Bible), `build-study-data.mjs`, `build-topics.mjs`, `build-reader-extras.mjs`, `build-devotionals.mjs`. The Christian books are in a separate `books.db`, built by `build-books.mjs`. Each file lists its sources at the top. After a rebuild, raise `DB_VERSION` in `BibleDb.kt` so installed phones replace their copy.
