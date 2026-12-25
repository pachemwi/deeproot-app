package com.pcm.bibleapp.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class ChapterSize(val bookId: Int, val chapter: Int, val verses: Int)

/**
 * A reading plan. Each track is a list of books, read in that order from start to finish over the whole plan;
 * a plan with two tracks gives a reading from each of them every day.
 */
data class PlanDef(
    val id: String,
    val title: String,
    val years: Int,
    val tracks: List<List<Int>>,
    val blurb: String,
) {
    val days: Int get() = years * 365
}

object Plans {
    private val OLD = (1..39).toList()
    private val NEW = (40..66).toList()

    /** For new believers: John, Mark, Matthew, Luke, Acts, Romans to Revelation, Proverbs, Psalms, then Genesis to Malachi. */
    private val NEW_BELIEVER = listOf(43, 41, 40, 42, 44) + (45..66) + listOf(20, 19) + (1..39).filter { it != 19 && it != 20 }

    val all = listOf(
        PlanDef(
            "newbeliever1", "New believer's path in 1 year", 1, listOf(NEW_BELIEVER),
            "For new Christians: John, Mark, Matthew, Luke and Acts first, then Romans to Revelation, Proverbs, Psalms, and Genesis to Malachi. About 85 verses a day.",
        ),
        PlanDef(
            "newbeliever2", "New believer's path in 2 years", 2, listOf(NEW_BELIEVER),
            "The same order at a gentler pace: about 43 verses a day.",
        ),
        PlanDef("nt1", "New Testament in 1 year", 1, listOf(NEW), "Matthew to Revelation, about 22 verses a day."),
        PlanDef("ot1", "Old Testament in 1 year", 1, listOf(OLD), "Genesis to Malachi, two or three chapters a day."),
        PlanDef("ot2", "Old Testament in 2 years", 2, listOf(OLD), "Genesis to Malachi, one or two chapters a day."),
        PlanDef("ot3", "Old Testament in 3 years", 3, listOf(OLD), "Genesis to Malachi, about 20 verses a day."),
        PlanDef(
            "bible1", "Whole Bible in 1 year", 1, listOf(OLD, NEW),
            "An Old Testament and a New Testament reading every day, about 85 verses in all.",
        ),
        PlanDef(
            "bible2", "Whole Bible in 2 years", 2, listOf(OLD, NEW),
            "An Old Testament and a New Testament reading every day, about 43 verses in all.",
        ),
        PlanDef(
            "bible3", "Whole Bible in 3 years", 3, listOf(OLD, NEW),
            "An Old Testament and a New Testament reading every day, about 28 verses in all.",
        ),
    )

    fun byId(id: String): PlanDef? = all.firstOrNull { it.id == id }
}

/** Part of a chapter (or all of it) to read. */
data class Passage(val bookId: Int, val chapter: Int, val from: Int, val to: Int, val chapterVerses: Int) {
    val verses: Int get() = to - from + 1
    val isWholeChapter: Boolean get() = from == 1 && to == chapterVerses
}

data class PlanDay(val day: Int, val passages: List<Passage>)

/** Passages joined up for display, such as "Genesis 1–3" or "Psalms 119:1–88". */
data class ReadingGroup(val label: String, val bookId: Int, val chapter: Int, val verse: Int?)

/** Where the user stands in a plan they have joined. */
data class PlanProgress(val start: LocalDate, val done: Set<Int>) {
    /** The plan day that falls on [date]; can be past the end of the plan. */
    fun dayOn(date: LocalDate): Int = ChronoUnit.DAYS.between(start, date).toInt() + 1

    fun dateOf(day: Int): LocalDate = start.plusDays((day - 1).toLong())

    fun firstUnread(totalDays: Int): Int? = (1..totalDays).firstOrNull { it !in done }

    /** Unread days that were due before [date]. */
    fun daysBehind(date: LocalDate, totalDays: Int): Int =
        (1 until dayOn(date).coerceAtMost(totalDays + 1)).count { it !in done }
}

object PlanBuilder {

    fun build(plan: PlanDef, sizes: List<ChapterSize>): List<PlanDay> {
        val tracks = plan.tracks.map { books ->
            val chapters = books.flatMap { book -> sizes.filter { it.bookId == book } }
                .map { Passage(it.bookId, it.chapter, 1, it.verses, it.verses) }
            spread(splitUntil(chapters, plan.days), plan.days)
        }
        return List(plan.days) { index -> PlanDay(index + 1, tracks.flatMap { it[index] }) }
    }

    /**
     * A track needs at least one reading for every day. When there are fewer chapters than
     * days, the longest readings are halved until there are enough.
     */
    private fun splitUntil(chapters: List<Passage>, count: Int): List<Passage> {
        val units = chapters.toMutableList()
        while (units.size < count) {
            val index = units.indices.maxBy { units[it].verses }
            val unit = units[index]
            check(unit.verses >= 2) { "Not enough verses to fill $count days" }
            val middle = unit.from + (unit.verses - 1) / 2
            units[index] = unit.copy(to = middle)
            units.add(index + 1, unit.copy(from = middle + 1))
        }
        return units
    }

    /** Deals the readings out in order so that every day has about the same number of verses. */
    private fun spread(units: List<Passage>, days: Int): List<List<Passage>> {
        val total = units.sumOf { it.verses }.toDouble()
        val result = ArrayList<List<Passage>>(days)
        var next = 0
        var soFar = 0
        for (day in 1..days) {
            val target = total * day / days
            val first = next
            val mustLeave = days - day // one reading for each remaining day
            do {
                soFar += units[next].verses
                next++
            } while (next < units.size - mustLeave &&
                abs(soFar + units[next].verses - target) <= abs(soFar - target)
            )
            result.add(units.subList(first, next))
        }
        return result
    }

    /** Joins neighbouring passages into the labels shown to the reader. */
    fun groups(passages: List<Passage>, books: List<Book>): List<ReadingGroup> {
        // First join pieces of the same chapter that sit next to each other.
        val joined = mutableListOf<Passage>()
        for (passage in passages) {
            val last = joined.lastOrNull()
            if (last != null && last.bookId == passage.bookId && last.chapter == passage.chapter && last.to + 1 == passage.from) {
                joined[joined.lastIndex] = last.copy(to = passage.to)
            } else {
                joined.add(passage)
            }
        }

        val result = mutableListOf<ReadingGroup>()
        var index = 0
        while (index < joined.size) {
            val first = joined[index]
            val book = books.firstOrNull { it.id == first.bookId }
            val name = book?.name ?: "?"
            if (!first.isWholeChapter) {
                result.add(ReadingGroup("$name ${first.chapter}:${first.from}–${first.to}", first.bookId, first.chapter, first.from))
                index++
                continue
            }
            // A run of whole chapters from the same book.
            var end = index
            while (end + 1 < joined.size) {
                val following = joined[end + 1]
                val continues = following.isWholeChapter && following.bookId == first.bookId &&
                    following.chapter == joined[end].chapter + 1
                if (!continues) break
                end++
            }
            val lastChapter = joined[end].chapter
            val label = when {
                book?.chapters == 1 -> name
                lastChapter == first.chapter -> "$name ${first.chapter}"
                else -> "$name ${first.chapter}–$lastChapter"
            }
            result.add(ReadingGroup(label, first.bookId, first.chapter, null))
            index = end + 1
        }
        return result
    }
}
