package com.pcm.bibleapp.data

data class ParsedRef(val book: Book, val chapter: Int, val verse: Int?)

/**
 * Turns text such as "John 3:16", "1 cor 13", "Genesis 6-7", "Isaiah 52:13-53:12" or
 * "Joel 2:10, 31" into a place to open. Only the start of a range is used.
 */
object RefParser {
    private val pattern = Regex("""^\s*((?:[1-3]\s*)?[A-Za-z][A-Za-z ]*?)\.?\s*(\d+)(?:\s*[:.]\s*(\d+))?""")

    private val aliases = mapOf(
        "psalm" to "psalms",
        "songofsongs" to "songofsolomon",
        "canticles" to "songofsolomon",
        "revelations" to "revelation",
    )

    fun parse(text: String, books: List<Book>): ParsedRef? {
        val match = pattern.find(text) ?: return null
        val book = findBook(match.groupValues[1], books) ?: return null
        var chapter = match.groupValues[2].toInt()
        var verse = match.groupValues[3].toIntOrNull()
        // "Jude 5" means verse 5 of a one-chapter book.
        if (book.chapters == 1 && verse == null && chapter > 1) {
            verse = chapter
            chapter = 1
        }
        if (chapter !in 1..book.chapters) return null
        return ParsedRef(book, chapter, verse)
    }

    /**
     * Every verse named after the colon, so "John 14:16–17, 26" gives 16, 17 and 26. Empty when
     * the reference is to a whole chapter.
     */
    fun verses(text: String): List<Int> =
        text.substringAfter(':', "").replace('–', '-').split(',').flatMap { part ->
            val ends = part.split('-').map { it.trim().toIntOrNull() ?: return@flatMap emptyList() }
            (ends.first()..ends.last()).toList()
        }

    private fun findBook(raw: String, books: List<Book>): Book? {
        val typed = raw.lowercase().filter { it.isLetterOrDigit() }
        if (typed.isEmpty()) return null
        val wanted = aliases[typed] ?: typed
        fun key(book: Book) = book.name.lowercase().filter { it.isLetterOrDigit() }
        books.firstOrNull { key(it) == wanted }?.let { return it }
        books.firstOrNull { it.code.lowercase() == wanted }?.let { return it }
        // Abbreviations: "gen", "1 cor", "phil". Needs at least two letters to avoid wild guesses.
        if (wanted.count { it.isLetter() } < 2) return null
        return books.firstOrNull { key(it).startsWith(wanted) }
    }
}
