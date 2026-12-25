# Deeproot Bible App 🌱

_"Rooted and grounded in love."_ (Ephesians 3:17)

A free Bible app for daily reading, study and devotion that works **without internet**.
It was made in Zambia for new believers, youth and adults.

<p>
  <img src="docs/screenshots/02-reader.png" width="160" alt="Reading the Bible">
  <img src="docs/screenshots/07-verse-menu.png" width="160" alt="Tapping a verse">
  <img src="docs/screenshots/08-study-words.png" width="160" alt="Hebrew and Greek words">
  <img src="docs/screenshots/18-devotional.png" width="160" alt="Deeproot Daily devotional">
  <img src="docs/screenshots/27-plans.png" width="160" alt="Reading plans">
</p>

## Get the app

**Easiest:** open **https://pachemwi.github.io/deeproot-app** on your phone. It shows the right button for Android or iPhone.

| Phone | How |
|---|---|
| **Android** | **[Download the app (DeeprootBibleApp.apk)](https://github.com/pachemwi/deeproot-app/releases/latest/download/DeeprootBibleApp.apk)**, then open the file on your phone. Works on Android 7 and newer. If asked, allow installing apps from your browser or file manager. Older versions are under [Releases](https://github.com/pachemwi/deeproot-app/releases). |
| **iPhone** | Open **https://deeproot-bible.deeproot-ios.workers.dev** in Safari, tap **Share**, then **Add to Home Screen**. Open it from the new icon once on Wi-Fi so it can save the Bible for offline use. |

**[Picture guide (PDF)](https://github.com/pachemwi/deeproot-app/releases/latest/download/Deeproot-Bible-App-Picture-Guide.pdf)** showing how to use the app.

## Features

- **Four Bible translations** built in: King James Version, Berean Standard Bible, World English Bible and Bible in Basic English, with the words of Jesus in red and section titles. Links to NIV, NLT, NKJV, AMPC, Bemba and others online.
- **Deeproot Daily**: 365 original devotionals with Scripture, a story, reflection, declarations and a prayer. Each one can be shared to WhatsApp in one tap.
- **Study any verse**: Hebrew and Greek word meanings (Strong's), cross-references, and the Barnes and Jamieson-Fausset-Brown commentaries.
- **Chapter notes and quizzes**: summary, themes and background for Old Testament chapters, and a quiz after New Testament chapters.
- **Reading plans**, including the **New believer's path** (John, the Gospels, Acts, the letters, then Proverbs, Psalms and the Old Testament).
- **Memory verses** with daily practice, a **journal**, highlights and bookmarks.
- **Christian classics** such as _The Pilgrim's Progress_, plus PDFs you add yourself.
- **Audio Bible:** the World English Bible New Testament read by a real person, Winfred W. Henson, streamed or downloaded book by book for offline listening (Android and iPhone); other books and translations use the phone's voice (Android).
- **Prayer and Bible study alarms** (Android).
- Text size, eight fonts and two colour schemes with light and dark modes.
- Backups to a file, which can be moved between Android and iPhone.

## What is in this repository

| Folder | What it holds |
|---|---|
| `app/` | The Android app (Kotlin, Jetpack Compose) |
| `ios/` | The iPhone version: a web app (Preact, TypeScript, Vite) that installs to the Home Screen and works offline. See [`ios/README.md`](ios/README.md). |
| `content/` | The Deeproot Daily devotionals, as written |
| `tools/` | Scripts that build the app's Bible database and the iPhone version's data |
| `docs/` | The project rundown and screenshots |

### Building the Android app

Open the project in Android Studio, or run `./gradlew assembleDebug`. Release builds are signed with
a key that is not part of this repository, so your own release builds need your own key, set up
in a `keystore.properties` file.

### Building the iPhone version

```
cd ios
npm install
npm run data     # builds the content from the Android app's files
npm run build
npm test
```

## Licence

- **Code:** MIT, see [`LICENSE`](LICENSE).
- **Devotionals, chapter notes, quizzes and overview:** © Paschal Mwila, CC BY-NC-ND 4.0. You may share them with credit, but not sell or change them.
- **Bible texts and other sources:** public domain or open licences, listed in [`CONTENT-LICENSE.md`](CONTENT-LICENSE.md).

## Contact

Developed by **Paschal Mwila**. Questions, ideas or problems: **pcmwila@gmail.com**, or open an
[issue](https://github.com/pachemwi/deeproot-app/issues).
