package com.pcm.bibleapp.data

import java.time.LocalDate

/** The verse of the day as shown to the reader. */
data class DailyVerse(val label: String, val text: String, val bookId: Int, val chapter: Int, val verse: Int)

/**
 * A year's worth of well-known verses. Each day takes the next one in the list, so the same verse
 * comes round again only after the whole list has been shown.
 */
object VerseOfDay {

    /** The reference for a date, such as "Proverbs 3:5-6". */
    fun referenceFor(date: LocalDate): String =
        REFERENCES[Math.floorMod(date.toEpochDay(), REFERENCES.size.toLong()).toInt()]

    /** The last verse of a reference written as a range, or null for a single verse. */
    fun endVerse(reference: String): Int? =
        Regex("""-(\d+)$""").find(reference)?.groupValues?.get(1)?.toIntOrNull()

    val REFERENCES: List<String> = """
        John 3:16; Psalm 23:1; Proverbs 3:5-6; Philippians 4:13; Romans 8:28; Jeremiah 29:11; Isaiah 41:10;
        Joshua 1:9; Matthew 11:28; Psalm 46:1; Romans 12:2; Philippians 4:6-7; Isaiah 40:31; 2 Timothy 1:7;
        Psalm 119:105; Matthew 6:33; Romans 5:8; Galatians 2:20; Ephesians 2:8-9; Hebrews 11:1; James 1:5;
        1 Peter 5:7; 1 John 1:9; Psalm 27:1; Proverbs 18:10; Isaiah 26:3; Lamentations 3:22-23; Micah 6:8;
        Matthew 5:16; John 14:6; Romans 10:9; 1 Corinthians 13:4; 2 Corinthians 5:17; Galatians 5:22-23;
        Ephesians 6:10; Colossians 3:23; 1 Thessalonians 5:16-18; Hebrews 4:16; James 4:7; 1 John 4:19;
        Psalm 34:8; Psalm 37:4; Psalm 51:10; Psalm 91:1-2; Psalm 100:4; Psalm 121:1-2; Psalm 139:14;
        Proverbs 16:3; Isaiah 53:5; Isaiah 55:8-9; Zephaniah 3:17; Matthew 7:7; Matthew 28:19-20; Mark 10:27;
        Luke 1:37; John 1:12; John 8:32; John 10:10; John 11:25; John 13:34-35; John 14:27; John 15:5;
        John 16:33; Acts 1:8; Romans 1:16; Romans 6:23; Romans 8:1; Romans 8:38-39; Romans 15:13;
        1 Corinthians 10:13; 1 Corinthians 15:58; 2 Corinthians 4:17-18; 2 Corinthians 12:9; Galatians 6:9;
        Ephesians 3:20; Ephesians 4:32; Philippians 1:6; Philippians 2:3-4; Philippians 4:8; Philippians 4:19;
        Colossians 3:2; Colossians 3:17; 2 Timothy 3:16-17; Hebrews 12:1-2; Hebrews 13:5; Hebrews 13:8;
        James 1:2-3; James 1:22; 1 Peter 2:9; 1 Peter 3:15; 2 Peter 3:9; 1 John 4:7-8; 1 John 5:14;
        Revelation 3:20; Revelation 21:4; Genesis 1:1; Genesis 1:27; Exodus 14:14; Numbers 6:24-26;
        Deuteronomy 6:5; Deuteronomy 31:6; Deuteronomy 31:8; Joshua 24:15; 1 Samuel 16:7; 2 Chronicles 7:14;
        Nehemiah 8:10; Job 19:25; Psalm 1:1-2; Psalm 16:11; Psalm 18:2; Psalm 19:14; Psalm 23:4; Psalm 27:14;
        Psalm 28:7; Psalm 30:5; Psalm 32:8; Psalm 34:18; Psalm 37:5; Psalm 40:1-2; Psalm 42:11; Psalm 46:10;
        Psalm 55:22; Psalm 56:3; Psalm 62:1-2; Psalm 73:26; Psalm 84:11; Psalm 86:5; Psalm 90:12;
        Psalm 103:2-3; Psalm 103:12; Psalm 107:1; Psalm 118:24; Psalm 119:11; Psalm 127:1; Psalm 133:1;
        Psalm 138:8; Psalm 143:8; Psalm 145:18; Psalm 147:3; Psalm 150:6; Proverbs 1:7; Proverbs 3:9-10;
        Proverbs 4:23; Proverbs 11:25; Proverbs 12:25; Proverbs 15:1; Proverbs 16:9; Proverbs 17:17;
        Proverbs 17:22; Proverbs 19:21; Proverbs 22:6; Proverbs 27:17; Proverbs 31:30; Ecclesiastes 3:1;
        Ecclesiastes 3:11; Ecclesiastes 12:13; Isaiah 1:18; Isaiah 9:6; Isaiah 12:2; Isaiah 30:21;
        Isaiah 40:8; Isaiah 40:29; Isaiah 41:13; Isaiah 43:2; Isaiah 43:18-19; Isaiah 54:17; Isaiah 55:6;
        Isaiah 58:11; Isaiah 60:1; Isaiah 61:1; Jeremiah 17:7-8; Jeremiah 31:3; Jeremiah 33:3; Ezekiel 36:26;
        Daniel 3:17-18; Hosea 6:6; Joel 2:28; Amos 5:24; Jonah 2:9; Nahum 1:7; Habakkuk 2:14;
        Habakkuk 3:17-18; Haggai 2:9; Zechariah 4:6; Malachi 3:10; Matthew 4:4; Matthew 5:3; Matthew 5:6;
        Matthew 5:8; Matthew 5:9; Matthew 5:14; Matthew 5:44; Matthew 6:9-10; Matthew 6:19-21; Matthew 6:34;
        Matthew 7:12; Matthew 7:24; Matthew 16:24-25; Matthew 18:20; Matthew 19:26; Matthew 22:37-39;
        Matthew 25:40; Mark 8:36; Mark 9:23; Mark 10:45; Mark 11:24; Mark 12:30; Mark 16:15; Luke 6:31;
        Luke 6:38; Luke 9:23; Luke 11:9; Luke 12:15; Luke 12:32; Luke 19:10; John 1:1; John 1:14; John 3:17;
        John 3:30; John 4:24; John 5:24; John 6:35; John 7:38; John 8:12; John 8:36; John 10:11; John 10:27-28;
        John 12:46; John 14:1; John 14:15; John 15:7; John 15:12-13; John 17:17; John 20:29; Acts 2:38;
        Acts 4:12; Acts 16:31; Acts 17:28; Acts 20:35; Romans 3:23-24; Romans 5:1; Romans 5:3-4; Romans 8:18;
        Romans 8:26; Romans 8:31; Romans 8:37; Romans 10:17; Romans 12:1; Romans 12:9-10; Romans 12:12;
        Romans 12:21; Romans 13:8; Romans 14:8; 1 Corinthians 1:18; 1 Corinthians 2:9; 1 Corinthians 6:19-20;
        1 Corinthians 10:31; 1 Corinthians 13:13; 1 Corinthians 15:57; 1 Corinthians 16:13-14;
        2 Corinthians 1:3-4; 2 Corinthians 3:17; 2 Corinthians 5:7; 2 Corinthians 5:21; 2 Corinthians 9:7;
        2 Corinthians 9:8; 2 Corinthians 10:5; Galatians 3:28; Galatians 5:1; Galatians 5:13; Galatians 6:2;
        Ephesians 1:7; Ephesians 2:10; Ephesians 3:16-17; Ephesians 4:2; Ephesians 4:29; Ephesians 5:1-2;
        Ephesians 5:15-16; Ephesians 6:11; Philippians 1:21; Philippians 2:5; Philippians 2:13;
        Philippians 3:13-14; Philippians 4:4; Philippians 4:11; Colossians 1:16-17; Colossians 2:6-7;
        Colossians 3:12; Colossians 3:13; Colossians 3:15; Colossians 4:2; Colossians 4:6;
        1 Thessalonians 4:16-17; 1 Thessalonians 5:11; 2 Thessalonians 3:3; 1 Timothy 4:12; 1 Timothy 6:6;
        1 Timothy 6:12; 2 Timothy 2:15; 2 Timothy 4:7; Titus 2:11-12; Titus 3:5; Hebrews 4:12; Hebrews 10:23;
        Hebrews 10:24-25; Hebrews 11:6; Hebrews 12:11; Hebrews 13:6; Hebrews 13:16; James 1:12; James 1:17;
        James 1:19; James 2:17; James 3:17; James 4:8; James 4:10; James 5:16; 1 Peter 1:3; 1 Peter 2:24;
        1 Peter 3:8; 1 Peter 4:8; 1 Peter 4:10; 1 Peter 5:6; 1 Peter 5:10; 2 Peter 1:3; 2 Peter 3:18;
        1 John 2:15; 1 John 3:1; 1 John 3:18; 1 John 4:4; 1 John 4:10; 1 John 4:18; 1 John 5:4; Jude 24-25;
        Revelation 1:8; Revelation 21:5; Revelation 22:13; Genesis 28:15; Genesis 50:20; Exodus 15:2;
        Exodus 33:14; Leviticus 19:18; Deuteronomy 7:9; Deuteronomy 33:27; Ruth 1:16; 1 Samuel 2:2;
        2 Samuel 22:31; 1 Kings 8:56; 1 Chronicles 16:11; 1 Chronicles 29:11; 2 Chronicles 16:9;
        2 Chronicles 20:15; Ezra 8:22; Job 1:21; Job 23:10; Psalm 4:8; Psalm 5:3; Psalm 8:3-4; Psalm 9:9-10;
        Psalm 18:30; Psalm 20:7; Psalm 25:4-5; Psalm 29:11; Psalm 31:24; Psalm 33:20-22; Psalm 36:7;
        Psalm 63:1; Psalm 66:19-20; Psalm 68:19; Psalm 71:5; Psalm 94:19; Psalm 95:1-2; Psalm 116:1-2;
        Psalm 119:114; Psalm 126:5; Psalm 136:1; Psalm 139:23-24; Psalm 141:3; Proverbs 2:6; Proverbs 10:12;
        Proverbs 13:20; Proverbs 14:26; Proverbs 15:13; Proverbs 16:24; Proverbs 21:21; Proverbs 28:13;
        Proverbs 29:25; Proverbs 30:5; Song of Solomon 8:7; Isaiah 6:8; Isaiah 25:1; Isaiah 32:17; Isaiah 46:4;
        Isaiah 49:15-16; Isaiah 64:8; Jeremiah 1:5; Jeremiah 10:6; Jeremiah 32:17; Lamentations 3:25-26
    """.split(';').map { it.replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotEmpty() }
}
