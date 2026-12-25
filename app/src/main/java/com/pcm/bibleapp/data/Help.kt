package com.pcm.bibleapp.data

/** One subject in the built-in guide: what it is called and the steps or points under it. */
class HelpTopic(val title: String, val points: List<String>)

/** The short guide to the app and the "Did you know?" tips, kept in step with the screens. */
object Help {

    val TOPICS = listOf(
        HelpTopic(
            "Finding a passage",
            listOf(
                "On the Bible tab, tap the book name at the top left, choose a book, a chapter, then a verse. Or tap Read the whole chapter.",
                "The passages you opened lately are listed at the top, under Recently opened. Tap one to go back to it.",
                "Or tap the magnifying glass and type a reference such as John 3:16.",
                "Previous and Next at the bottom of a chapter move one chapter at a time.",
                "Tap KJV at the top right to change translation, or to open the chapter online in NIV, NLT and others.",
            ),
        ),
        HelpTopic(
            "Changing how the text looks",
            listOf(
                "Tap Aa at the top of the Bible tab.",
                "Drag the slider for text size, pick a font, and choose a colour scheme.",
                "Words of Jesus in red and section titles can be switched off under More, Settings.",
            ),
        ),
        HelpTopic(
            "Doing more with a verse",
            listOf(
                "Tap any verse to open its menu.",
                "Highlight it, bookmark it, copy it or share it.",
                "Compare translations shows it in every translation.",
                "Add to memory verses puts it in your list to learn by heart.",
                "Write a journal note starts a journal entry about it.",
            ),
        ),
        HelpTopic(
            "Studying a verse",
            listOf(
                "Tap a verse and choose Study this verse.",
                "Words shows the Hebrew or Greek word behind each part; tap one for its meaning.",
                "Cross-references lists related passages; tap one to open it, then Back to return.",
                "Commentary gives notes from Barnes and from Jamieson, Fausset and Brown.",
                "Next verse and Previous verse at the bottom move through the chapter.",
            ),
        ),
        HelpTopic(
            "Chapter notes and quizzes",
            listOf(
                "Tap Summary, themes and background at the top of a chapter for its notes.",
                "At the end of a New Testament chapter, tap Chapter quiz to test what you read.",
                "Your best score is kept for each chapter. The pass mark is 70%.",
            ),
        ),
        HelpTopic(
            "Listening to the Bible",
            listOf(
                "Tap the round play button at the bottom right of the Bible tab.",
                "Or tap a verse and choose Listen from here.",
                "Use the bar that appears to pause, change speed or set a sleep timer.",
                "It keeps reading with the screen off, and carries on into the next chapter.",
                "In the WEB translation, the New Testament is read by a real person. Download books for offline listening under More, Settings, Audio Bible.",
            ),
        ),
        HelpTopic(
            "The Study tab",
            listOf(
                "Daily devotional: Deeproot Daily, a short reading for every day of the year, with the classics Morning and Evening and Daily Light as other choices.",
                "Bible overview: a beginner's guide to the whole Bible.",
                "What does the Bible say about: verses gathered by topic.",
                "Memory verses: practise the verses you are learning.",
                "Bible dictionary: people, places and terms.",
                "Christian books: classics stored in the app, and your own PDF books.",
            ),
        ),
        HelpTopic(
            "Reading plans",
            listOf(
                "On the Plans tab, tap a plan and then Start today.",
                "Each day, tap the reading, read it, and tick the day as read.",
                "If you fall behind, tap Move schedule to today. Nothing you have read is lost.",
            ),
        ),
        HelpTopic(
            "Alarms",
            listOf(
                "On the Alarms tab, set a time for Prayer, Bible study or Devotional and switch it on.",
                "Tap Test alarm to hear it.",
                "If an alarm does not ring on a Samsung phone, open the phone's Settings, Battery, Background usage limits, and add this app to Never sleeping apps.",
            ),
        ),
        HelpTopic(
            "Journal and saved verses",
            listOf(
                "Open More and tap Journal to read, search or add entries.",
                "Saved verses, under More, lists your bookmarks and highlights.",
                "Export journal as text gives you a file to print or email.",
            ),
        ),
        HelpTopic(
            "Keeping your data safe",
            listOf(
                "Open More and tap Automatic backup to this phone. Choose every day or every week, and a folder.",
                "Send a backup to the cloud puts a copy in Google Drive, email or WhatsApp.",
                "Restore from a backup file brings everything back, for example on a new phone.",
                "A backup holds your journal, bookmarks, highlights, memory verses, quiz scores, plans, settings and alarm times.",
            ),
        ),
    )

    val TIPS = listOf(
        "Tap any verse to highlight it, bookmark it, study it or share it.",
        "The Aa button at the top of the Bible tab changes text size, font and colours.",
        "You can type a reference such as Psalm 23 into Search to jump straight to it.",
        "Tap the book name at the top of the Bible tab to see the last ten passages you opened.",
        "The app can read the Bible aloud. Tap the round play button on the Bible tab.",
        "The audio Bible keeps reading with the screen off, and has a sleep timer.",
        "Switch to WEB and press play in the New Testament to hear a real human voice instead of the phone's voice.",
        "Every chapter has a summary, its main themes and historical background. Tap the button at the top of the chapter.",
        "Every New Testament chapter ends with a quiz.",
        "Tap a verse and choose Compare translations to see it in every translation.",
        "After opening a cross-reference, the phone's Back button returns you to the verse you came from.",
        "On the study page, Next verse lets you work through a chapter without going back.",
        "Typing G26 or H7225 into Search lists every verse that uses that Greek or Hebrew word.",
        "Memory verses come back for review after 1 day, then 2, 4, 7, 14, 30 and 60 days.",
        "You can practise a memory verse three ways: hidden, first letters only, or with missing words.",
        "Deeproot Daily has a reading for every day of the year. Tap Share to WhatsApp to send today's reading to a friend.",
        "The Today card that opens with the app shows the verse of the day and today's devotional together.",
        "The Devotional alarm on the Alarms tab opens today's reading when you answer it.",
        "Tap KJV at the top of the Bible tab to open the chapter online in NIV, NLT, MSG and other translations.",
        "The Bible in Basic English uses simple words and is the easiest translation in the app to read.",
        "The Berean Standard Bible is a modern, accurate translation in everyday English.",
        "The Pilgrim's Progress and ten other classics are in the app, under Study, Christian books.",
        "You can read your own PDF books in the app. Add them under Study, Christian books.",
        "Moving a reading plan's schedule to today never loses what you have already read.",
        "New to the faith? The New believer's path plan starts with John and the Gospels, then Acts and the letters, Proverbs and Psalms, and the Old Testament last.",
        "A reflection you write at the end of a quiz can be saved straight to your journal.",
        "People and places in the chapter notes open the Bible dictionary when tapped.",
        "The Bible overview on the Study tab lists all 66 books with their authors.",
        "Under More, Settings, you can keep the screen on while you read.",
        "Automatic backup can save your journal and notes to a folder every day.",
        "Export journal as text, under More, gives you a file you can print.",
        "Words of Jesus are shown in red. You can switch this off under More, Settings.",
        "In Daily Light, every verse quoted in the reading can be tapped to see it in full.",
    )
}
