package com.pcm.bibleapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) {
    System("Follow phone"),
    Light("Light"),
    Dark("Dark"),
}

/** The colour scheme. Each one has a light and a dark version. */
enum class Palette(val label: String) {
    Parchment("Parchment"),
    Purple("Royal purple"),
}

/** The devotional books in the app. [code] is how each is filed in the database. */
enum class DevotionalSource(val code: String, val title: String, val byline: String) {
    Deeproot("DEEP", "Deeproot Daily", "365 days of growing in Christ, for new believers"),
    MorningEvening("SME", "Morning and Evening", "C. H. Spurgeon"),
    DailyLight("DAILY", "Daily Light", "Scripture readings gathered by the Bagster family"),
}

/** The lettering used for Scripture and study text. */
enum class ReadingFont(val label: String) {
    Serif("Classic"),
    Sans("Clean"),
    Lora("Elegant"),
    Nunito("Rounded"),
    ComicNeue("Casual"),
    PatrickHand("Handwritten"),
    Fredoka("Bubbly"),
    DancingScript("Script"),
}

/** User preferences, observable from Compose and saved as soon as they change. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var translation by mutableStateOf(bundled(prefs.getString("translation", null)) ?: "KJV")
        private set

    var fontSize by mutableFloatStateOf(prefs.getFloat("fontSize", 18f))
        private set

    var themeMode by mutableStateOf(
        ThemeMode.entries.firstOrNull { it.name == prefs.getString("themeMode", null) } ?: ThemeMode.System
    )
        private set

    var palette by mutableStateOf(
        Palette.entries.firstOrNull { it.name == prefs.getString("palette", null) } ?: Palette.Parchment
    )
        private set

    /** Show the words of Jesus in red. */
    var redLetters by mutableStateOf(prefs.getBoolean("redLetters", true))
        private set

    /** Show section titles between the verses. */
    var sectionTitles by mutableStateOf(prefs.getBoolean("sectionTitles", true))
        private set

    /** The translation cross-references are shown in; null follows the reading translation. */
    var crossRefTranslation by mutableStateOf(bundled(prefs.getString("crossRefTranslation", null)))
        private set

    var readingFont by mutableStateOf(
        ReadingFont.entries.firstOrNull { it.name == prefs.getString("readingFont", null) } ?: ReadingFont.Serif
    )
        private set

    var devotional by mutableStateOf(
        readDevotional()
    )
        private set

    fun updateDevotional(value: DevotionalSource) {
        devotional = value
        prefs.edit().putString("devotionalSource", value.name).apply()
    }

    // Stored under a new name so that everyone starts on Deeproot Daily, which replaced Morning and Evening as the default.
    private fun readDevotional() =
        DevotionalSource.entries.firstOrNull { it.name == prefs.getString("devotionalSource", null) } ?: DevotionalSource.Deeproot

    /** Stop the phone's screen from switching itself off while the app is open. */
    var keepScreenOn by mutableStateOf(prefs.getBoolean("keepScreenOn", false))
        private set

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        prefs.edit().putBoolean("keepScreenOn", value).apply()
    }

    /** Show the verse of the day when the app opens. */
    var verseOfDay by mutableStateOf(prefs.getBoolean("verseOfDay", true))
        private set

    /** Passages opened lately, newest first. Kept with the other settings, so backups include them. */
    var recent by mutableStateOf(readRecent())
        private set

    /** Puts [place] at the top of the recent list. An older visit to the same chapter gives way to it. */
    fun addRecent(place: RecentPlace) {
        val list = (listOf(place) + recent.filterNot { it.bookId == place.bookId && it.chapter == place.chapter }).take(RECENT_LIMIT)
        if (list == recent) return
        recent = list
        prefs.edit().putString("recent", list.joinToString(";") { "${it.bookId}.${it.chapter}.${it.verse ?: 0}" }).apply()
    }

    fun clearRecent() {
        recent = emptyList()
        prefs.edit().remove("recent").apply()
    }

    private fun readRecent(): List<RecentPlace> =
        prefs.getString("recent", null).orEmpty().split(';').mapNotNull { item ->
            val parts = item.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.size == 3) RecentPlace(parts[0], parts[1], parts[2].takeIf { it > 0 }) else null
        }

    /** Reads every preference again, after a backup has been restored over them. */
    fun reload() {
        translation = bundled(prefs.getString("translation", null)) ?: "KJV"
        fontSize = prefs.getFloat("fontSize", 18f)
        themeMode = ThemeMode.entries.firstOrNull { it.name == prefs.getString("themeMode", null) } ?: ThemeMode.System
        palette = Palette.entries.firstOrNull { it.name == prefs.getString("palette", null) } ?: Palette.Parchment
        redLetters = prefs.getBoolean("redLetters", true)
        sectionTitles = prefs.getBoolean("sectionTitles", true)
        crossRefTranslation = bundled(prefs.getString("crossRefTranslation", null))
        readingFont = ReadingFont.entries.firstOrNull { it.name == prefs.getString("readingFont", null) } ?: ReadingFont.Serif
        verseOfDay = prefs.getBoolean("verseOfDay", true)
        keepScreenOn = prefs.getBoolean("keepScreenOn", false)
        devotional = readDevotional()
        recent = readRecent()
    }

    fun updateReadingFont(value: ReadingFont) {
        readingFont = value
        prefs.edit().putString("readingFont", value.name).apply()
    }

    fun updateVerseOfDay(value: Boolean) {
        verseOfDay = value
        prefs.edit().putBoolean("verseOfDay", value).apply()
    }

    fun updateRedLetters(value: Boolean) {
        redLetters = value
        prefs.edit().putBoolean("redLetters", value).apply()
    }

    fun updateSectionTitles(value: Boolean) {
        sectionTitles = value
        prefs.edit().putBoolean("sectionTitles", value).apply()
    }

    fun updateCrossRefTranslation(value: String) {
        crossRefTranslation = value
        prefs.edit().putString("crossRefTranslation", value).apply()
    }

    fun updatePalette(value: Palette) {
        palette = value
        prefs.edit().putString("palette", value.name).apply()
    }

    val lastBookId: Int get() = prefs.getInt("lastBook", 43) // John
    val lastChapter: Int get() = prefs.getInt("lastChapter", 1)

    fun updateTranslation(value: String) {
        translation = value
        prefs.edit().putString("translation", value).apply()
    }

    fun updateFontSize(value: Float) {
        fontSize = value
        prefs.edit().putFloat("fontSize", value).apply()
    }

    fun updateThemeMode(value: ThemeMode) {
        themeMode = value
        prefs.edit().putString("themeMode", value.name).apply()
    }

    fun saveLastPosition(bookId: Int, chapter: Int) {
        prefs.edit().putInt("lastBook", bookId).putInt("lastChapter", chapter).apply()
    }
}

/** [code] if it is a translation the app still carries, otherwise null (for example a removed one). */
private fun bundled(code: String?): String? = code?.takeIf { wanted -> BibleDb.TRANSLATIONS.any { it.first == wanted } }

/** A passage in the recent list: a whole chapter when [verse] is null. */
data class RecentPlace(val bookId: Int, val chapter: Int, val verse: Int?)

/** How many passages the recent list keeps. */
const val RECENT_LIMIT = 10
