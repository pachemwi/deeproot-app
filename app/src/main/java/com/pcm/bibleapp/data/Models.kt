package com.pcm.bibleapp.data

data class Book(
    val id: Int,
    val code: String,
    val name: String,
    val testament: String,
    val chapters: Int,
) {
    val isOldTestament: Boolean get() = testament == "OT"
}

/** [red] holds the parts of [text] that are the words of Jesus, as character ranges. */
data class Verse(val number: Int, val text: String, val red: List<IntRange> = emptyList())

/** A verse together with where it lives, used for search results and saved lists. */
data class VerseRef(
    val bookId: Int,
    val bookName: String,
    val chapter: Int,
    val verse: Int,
    val text: String,
) {
    val label: String get() = "$bookName $chapter:$verse"
}

data class SearchResult(val total: Int, val hits: List<VerseRef>)

enum class SearchScope(val label: String) {
    All("Whole Bible"),
    Old("Old Testament"),
    New("New Testament"),
}

data class SavedVerse(val bookId: Int, val chapter: Int, val verse: Int, val color: Int = -1)

/** A piece of a King James verse. [codes] are its Strong's numbers, such as "H7225" or "G26". */
data class WordPiece(val text: String, val codes: List<String>)

/** A Hebrew or Greek word from Strong's lexicon. */
data class StrongsEntry(
    val id: String,
    val lemma: String,
    val translit: String,
    val pronunciation: String,
    val definition: String,
    val derivation: String,
    val kjvUsage: String,
) {
    val language: String get() = if (id.startsWith("H")) "Hebrew" else "Greek"
}

/** A related passage. The end is set when it runs past one verse. */
data class CrossRef(val bookId: Int, val chapter: Int, val verse: Int, val endChapter: Int?, val endVerse: Int?)

data class TopicSummary(val id: Int, val name: String, val verses: Int)

/**
 * One line of a topic. [source] is "OB" for the ranked verses from openbible.info, or "NAVE" for a
 * heading from Nave's Topical Bible. [see] names another topic this line points to.
 */
data class TopicItem(val source: String, val heading: String?, val refs: List<CrossRef>, val see: String?)

/** A topic ready to show. */
data class TopicDetail(
    val name: String,
    /** The most relevant passages, best first: label and first verse. */
    val keyVerses: List<Pair<String, VerseRef>>,
    /** Nave's outline: heading, its references with labels, and a topic to see instead. */
    val outline: List<OutlineLine>,
)

data class OutlineLine(val heading: String?, val refs: List<Pair<String, CrossRef>>, val see: TopicSummary?)

data class CommentaryEntry(val source: String, val fromVerse: Int, val toVerse: Int, val text: String)

/** Everything the study page shows for one verse. */
data class VerseStudy(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val reference: String,
    val text: String,
    /** A King James word or phrase with the original word behind it. */
    val words: List<Pair<String, StrongsEntry>>,
    /** Display label and the first verse of each related passage. */
    val crossRefs: List<Pair<String, VerseRef>>,
    /** Commentary name and its comment. */
    val commentaries: List<Pair<String, CommentaryEntry>>,
    /** The verse in every translation: its short name, full name and text. */
    val versions: List<Triple<String, String, String>> = emptyList(),
)

/**
 * A verse being learned by heart. [level] rises each time it is recalled when due, and [due] is
 * the day (counted from 1 January 1970) on which it should next be reviewed.
 */
data class MemoryVerse(
    val bookId: Int,
    val chapter: Int,
    val verse: Int,
    val added: Long,
    val level: Int,
    val due: Long,
    val reviews: Int,
)

/** How memory verses are scheduled and disguised for practice. */
object Memory {
    /** Days until the next review after a verse is recalled at each level. */
    private val INTERVALS = listOf(1, 2, 4, 7, 14, 30, 60)
    private val WORD = Regex("""[\p{L}\p{N}]+(['\u2019][\p{L}]+)?""")

    fun levelLabel(level: Int): String = when {
        level <= 0 -> "New"
        level <= 2 -> "Learning"
        level <= 4 -> "Nearly there"
        else -> "Known well"
    }

    /**
     * The verse after a review. Recalling it when due moves it up a level and further into the
     * future; recalling it early changes nothing; missing it starts it again tomorrow.
     */
    fun reviewed(item: MemoryVerse, knew: Boolean, today: Long): MemoryVerse = when {
        !knew -> item.copy(level = 0, due = today + 1, reviews = item.reviews + 1)
        item.due > today -> item.copy(reviews = item.reviews + 1)
        else -> {
            val level = (item.level + 1).coerceAtMost(INTERVALS.size)
            item.copy(level = level, due = today + INTERVALS[level - 1], reviews = item.reviews + 1)
        }
    }

    /** "For God so loved" becomes "F__ G__ s_ l____". */
    fun firstLetters(text: String): String =
        WORD.replace(text) { m -> m.value.take(1) + "_".repeat(m.value.length - 1) }

    /** Blanks out every third word, starting with the second. */
    fun missingWords(text: String): String {
        var index = 0
        return WORD.replace(text) { m -> if (index++ % 3 == 1) "_".repeat(m.value.length.coerceAtLeast(3)) else m.value }
    }
}

/** One devotional reading: the day's text, where it is found, and the reading itself. */
data class DevotionalEntry(val verse: String, val refs: String, val body: String)

/** A journal entry. An id of 0 means it has not been saved yet. */
data class JournalEntry(
    val id: Long,
    val created: Long,
    val updated: Long,
    val title: String,
    val body: String,
    val bookId: Int?,
    val chapter: Int?,
    val verse: Int?,
) {
    val isBlank: Boolean get() = title.isBlank() && body.isBlank()
}

data class BookIntro(
    val author: String,
    val date: String,
    val audience: String,
    val purpose: String,
    val structure: String,
    val keyThemes: List<String>,
    val interpretationNote: String?,
)

data class ChapterCompanion(
    val chapter: Int,
    val title: String,
    val summary: String,
    val themes: List<String>,
    val background: String,
    val keyVerses: List<String>,
    val peoplePlaces: List<String>,
    /** Old Testament passages a New Testament chapter draws on. */
    val otLinks: List<String>,
    /** New Testament passages that take up an Old Testament chapter. */
    val ntLinks: List<String> = emptyList(),
    /** Other Old Testament passages related to an Old Testament chapter. */
    val otCrossRefs: List<String> = emptyList(),
)

data class BookCompanion(
    val code: String,
    val reviewStatus: String,
    val intro: BookIntro,
    val chapters: Map<Int, ChapterCompanion>,
)
